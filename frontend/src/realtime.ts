import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { io } from "socket.io-client";
import { readAuth } from "./api";

export type ConnectionStatus = "connecting" | "live" | "reconnecting";

export function useQueueSocket(rooms: string[]) {
  const [status, setStatus] = useState<ConnectionStatus>("connecting");
  const [alert, setAlert] = useState<string | null>(null);
  const queryClient = useQueryClient();
  const key = rooms.join("|");

  useEffect(() => {
    const roomList = key ? key.split("|") : [];
    const auth = readAuth();
    const socket = io({
      path: "/socket.io",
      auth: auth?.accessToken ? { token: auth.accessToken } : {},
      reconnection: true,
      reconnectionAttempts: Infinity,
      reconnectionDelay: 500,
      reconnectionDelayMax: 5000,
      transports: ["websocket", "polling"],
    });
    const join = () => {
      setStatus("live");
      if (roomList.length) socket.emit("join", { rooms: roomList });
      void queryClient.invalidateQueries();
    };
    socket.on("connect", join);
    socket.on("disconnect", () => setStatus("reconnecting"));
    socket.on("queue-event", (event: { event?: string; message?: string; channel?: string }) => {
      if (event?.message && (event.event === "IN_APP_ALERT" || event.event === "NOTIFICATION_SENT")) {
        const label = event.channel === "EMAIL" ? "Email" : event.channel === "SMS" ? "SMS" : null;
        setAlert(label ? `${label}: ${event.message}` : event.message);
      }
      void queryClient.invalidateQueries({ queryKey: ["token"] });
      void queryClient.invalidateQueries({ queryKey: ["queue"] });
      void queryClient.invalidateQueries({ queryKey: ["display"] });
      void queryClient.invalidateQueries({ queryKey: ["counters"] });
    });
    socket.on("snapshot", () => {
      void queryClient.invalidateQueries();
    });
    return () => {
      socket.close();
    };
  }, [key, queryClient]);

  return { status, alert };
}
