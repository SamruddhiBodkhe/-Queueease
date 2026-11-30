import cors from "cors";
import express from "express";
import { createServer } from "http";
import Redis from "ioredis";
import jwt from "jsonwebtoken";
import { Server } from "socket.io";
import { createAdapter } from "@socket.io/redis-adapter";
import { isPublicRoom, isTokenRoom, roomsForEvent } from "./rooms";

const port = Number(process.env.PORT ?? 4000);
const redisUrl = process.env.REDIS_URL ?? "redis://127.0.0.1:6379";
const coreApi = (
  process.env.CORE_API_URL
    ?? (process.env.CORE_API_HOST && process.env.CORE_API_PORT
      ? `http://${process.env.CORE_API_HOST}:${process.env.CORE_API_PORT}`
      : "http://127.0.0.1:8080")
).replace(/\/$/, "");
const jwtSecret = process.env.JWT_SECRET ?? "dev-only-change-this-secret-key-32b!";
const corsOrigins = (process.env.CORS_ORIGINS ?? "http://localhost:*,http://127.0.0.1:*,http://localhost:8088")
  .split(",")
  .map((value) => value.trim())
  .filter(Boolean);

function originAllowed(origin: string | undefined): boolean {
  if (!origin) return true;
  return corsOrigins.some((allowed) => {
    if (!allowed.includes("*")) return allowed === origin;
    const pattern = new RegExp(`^${allowed.replace(/[.+?^${}()|[\]\\]/g, "\\$&").replace(/\\\*/g, ".*")}$`);
    return pattern.test(origin);
  });
}

async function main(): Promise<void> {
  const pub = new Redis(redisUrl, { maxRetriesPerRequest: null });
  const sub = pub.duplicate();
  const events = pub.duplicate();

  const app = express();
  app.use(cors({ origin: (origin, callback) => callback(null, originAllowed(origin)), credentials: true }));
  app.get("/health", async (_req, res) => {
    try {
      const pong = await pub.ping();
      res.json({ status: "ok", redis: pong });
    } catch {
      res.status(503).json({ status: "down" });
    }
  });

  const httpServer = createServer(app);
  const io = new Server(httpServer, {
    cors: { origin: (origin, callback) => callback(null, originAllowed(origin)), credentials: true },
    pingInterval: 10_000,
    pingTimeout: 20_000,
    maxHttpBufferSize: 100_000,
  });
  io.adapter(createAdapter(pub, sub));

  const connections = new Map<string, number>();

  io.use((socket, next) => {
    const ip = socket.handshake.address ?? "unknown";
    const current = connections.get(ip) ?? 0;
    if (current >= 40) {
      next(new Error("rate limited"));
      return;
    }
    connections.set(ip, current + 1);
    const token = socket.handshake.auth?.token as string | undefined;
    if (!token) {
      socket.data.public = true;
      next();
      return;
    }
    try {
      socket.data.principal = jwt.verify(token, jwtSecret);
      socket.data.token = token;
      next();
    } catch {
      next(new Error("unauthorized"));
    }
  });

  io.on("connection", (socket) => {
    socket.on("disconnect", () => {
      const ip = socket.handshake.address ?? "unknown";
      connections.set(ip, Math.max(0, (connections.get(ip) ?? 1) - 1));
    });

    socket.use((packet, next) => {
      const now = Date.now();
      const hits = (socket.data.hits as number[] | undefined) ?? [];
      const recent = hits.filter((stamp) => now - stamp < 10_000);
      if (recent.length >= 30) {
        next(new Error("rate limited"));
        return;
      }
      recent.push(now);
      socket.data.hits = recent;
      next();
    });

    socket.on("join", async (payload: { rooms?: string[] }, ack?: (value: unknown) => void) => {
      const rooms = Array.isArray(payload?.rooms) ? payload.rooms.slice(0, 8) : [];
      for (const room of rooms) {
        if (!(await canJoin(socket.data.token as string | undefined, room))) {
          continue;
        }
        await socket.join(room);
        const snapshot = await fetchSnapshot(room, socket.data.token as string | undefined);
        socket.emit("snapshot", { room, snapshot, asOf: new Date().toISOString() });
      }
      ack?.({ ok: true });
    });
  });

  await events.subscribe("queue.events");
  events.on("message", (_channel, message) => {
    try {
      const event = JSON.parse(message) as {
        orgId?: number;
        serviceId?: number;
        tokenId?: number;
      };
      for (const room of roomsForEvent(event)) {
        io.local.to(room).emit("queue-event", event);
      }
    } catch (error) {
      console.error("ignored queue event", error);
    }
  });

  httpServer.listen(port, () => {
    console.log(JSON.stringify({ service: "realtime-gateway", port }));
  });
}

async function canJoin(token: string | undefined, room: string): Promise<boolean> {
  if (isPublicRoom(room)) return true;
  if (!isTokenRoom(room) || !token) return false;
  const id = room.slice("token:".length);
  try {
    const response = await fetch(`${coreApi}/api/v1/tokens/${id}`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    return response.ok;
  } catch {
    return false;
  }
}

async function fetchSnapshot(room: string, token?: string): Promise<unknown> {
  let url: string | null = null;
  const headers: Record<string, string> = {};
  if (room.startsWith("display:")) url = `${coreApi}/api/v1/display/${room.slice("display:".length)}`;
  else if (room.startsWith("queue:")) url = `${coreApi}/api/v1/services/${room.slice("queue:".length)}/queue`;
  else if (room.startsWith("token:")) {
    url = `${coreApi}/api/v1/tokens/${room.slice("token:".length)}`;
    if (token) headers.Authorization = `Bearer ${token}`;
  }
  if (!url) return null;
  try {
    const response = await fetch(url, { headers });
    if (!response.ok) return null;
    return await response.json();
  } catch (error) {
    console.error("snapshot fetch failed", error);
    return null;
  }
}

void main().catch((error) => {
  console.error(error);
  process.exit(1);
});
