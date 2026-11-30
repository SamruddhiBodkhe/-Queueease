import express from "express";
import { Job, Queue, Worker } from "bullmq";
import Redis from "ioredis";
import mysql from "mysql2/promise";
import { emailProvider, RedisInAppProvider, smsProvider } from "./providers";
import { renderTemplate, shouldRetry } from "./templates";

interface NotificationJob {
  tokenId?: number;
  orgId?: number;
  serviceId?: number;
  channel?: "SMS" | "EMAIL";
  type?: string;
  phone?: string | null;
  email?: string | null;
  displayCode?: string;
  serviceName?: string;
  counterName?: string | null;
  peopleAhead?: number | null;
}

const port = Number(process.env.PORT ?? 4001);
const redisUrl = process.env.REDIS_URL ?? "redis://127.0.0.1:6379";
const inboxKey = process.env.NOTIFICATION_INBOX ?? "notifications:inbox";

async function main(): Promise<void> {
  const connection = new Redis(redisUrl, { maxRetriesPerRequest: null });
  const workerConnection = new Redis(redisUrl, { maxRetriesPerRequest: null });
  const inbox = new Redis(redisUrl, { maxRetriesPerRequest: null });
  const publisher = new Redis(redisUrl);
  const queue = new Queue("notifications", { connection });
  const deadLetter = new Queue("notifications-dlq", { connection: new Redis(redisUrl, { maxRetriesPerRequest: null }) });
  const sms = smsProvider();
  const email = emailProvider();
  const inApp = new RedisInAppProvider(publisher);
  const db = mysql.createPool({
    host: process.env.DB_HOST ?? "127.0.0.1",
    port: Number(process.env.DB_PORT ?? 3306),
    user: process.env.DB_USER ?? "queue",
    password: process.env.DB_PASSWORD ?? "queue",
    database: process.env.DB_NAME ?? "smartqueue",
    connectionLimit: 4,
    ssl: process.env.DB_SSL === "true" ? { rejectUnauthorized: false } : undefined,
  });

  const worker = new Worker<NotificationJob>(
    "notifications",
    async (job) => deliver(job, { sms, email, inApp, db, deadLetter }),
    { connection: workerConnection, concurrency: 5 }
  );

  worker.on("failed", (job, error) => {
    if (job && !shouldRetry(job.attemptsMade, job.opts.attempts ?? 1)) {
      console.error(JSON.stringify({ dead: job.id, type: job.data.type, error: error.message }));
    }
  });

  const app = express();
  app.get("/health", async (_req, res) => {
    try {
      const pong = await connection.ping();
      res.json({ status: "ok", redis: pong });
    } catch {
      res.status(503).json({ status: "down" });
    }
  });
  app.listen(port, () => {
    console.log(JSON.stringify({ service: "notification-service", port, sms: process.env.TWILIO_ACCOUNT_SID ? "twilio" : "mock" }));
  });

  await ingest(inbox, queue);
}

async function ingest(redis: Redis, queue: Queue): Promise<void> {
  for (;;) {
    const result = await redis.blpop(inboxKey, 5);
    if (!result) continue;
    try {
      const data = JSON.parse(result[1]) as NotificationJob;
      await queue.add(data.type ?? "notify", data, {
        attempts: 5,
        backoff: { type: "exponential", delay: 2000 },
        removeOnComplete: 500,
        removeOnFail: 500,
      });
    } catch (error) {
      console.error("dropped notification payload", error);
    }
  }
}

async function deliver(
  job: Job<NotificationJob>,
  deps: {
    sms: { send(to: string, body: string): Promise<void> };
    email: { send(to: string, subject: string, body: string): Promise<void> };
    inApp: RedisInAppProvider;
    db: mysql.Pool;
    deadLetter: Queue;
  }
): Promise<void> {
  const data = job.data;
  const rendered = renderTemplate(data.type ?? "UPDATE", data);
  try {
    if (data.email) {
      await deps.email.send(data.email, rendered.subject, rendered.body);
      await deps.inApp.delivered(data.tokenId ?? 0, data.orgId ?? 0, data.serviceId ?? 0, "EMAIL", rendered.body);
      await log(deps.db, data, "EMAIL", "SENT", null);
      if (data.channel !== "EMAIL") {
        if (data.phone) {
          await deps.sms.send(data.phone, rendered.body);
          await log(deps.db, data, "SMS", "SENT", null);
        }
      }
      return;
    }
    if (data.phone) {
      await deps.sms.send(data.phone, rendered.body);
      await deps.inApp.delivered(data.tokenId ?? 0, data.orgId ?? 0, data.serviceId ?? 0, "SMS", rendered.body);
      await log(deps.db, data, "SMS", "SENT", null);
      return;
    }
    throw new Error("missing destination");
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    const maxAttempts = job.opts.attempts ?? 1;
    if (shouldRetry(job.attemptsMade, maxAttempts)) {
      throw error;
    }
    await deps.inApp.send(data.tokenId ?? 0, data.orgId ?? 0, data.serviceId ?? 0, rendered.body);
    await log(deps.db, data, "IN_APP", "FALLBACK", message);
    await deps.deadLetter.add("dead", { ...data, error: message });
  }
}

async function log(
  db: mysql.Pool,
  data: NotificationJob,
  channel: string,
  status: string,
  error: string | null
): Promise<void> {
  try {
    await db.execute(
      `INSERT INTO notification_log (token_id, channel, type, status, error, sent_at, payload)
       VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(6), ?)`,
      [data.tokenId ?? null, channel, data.type ?? "UPDATE", status, error, JSON.stringify(data)]
    );
  } catch (err) {
    console.error("notification log failed", err);
  }
}

void main().catch((error) => {
  console.error(error);
  process.exit(1);
});
