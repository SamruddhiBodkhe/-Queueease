import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { api, type DisplayBoard } from "../api";
import { formatClock, formatWait } from "../format";
import { useQueueSocket } from "../realtime";
import { Badge, Logo, ReconnectBanner } from "../ui";

export function DisplayPage() {
  const { orgId = "1" } = useParams();
  const [now, setNow] = useState(() => new Date());
  const board = useQuery({
    queryKey: ["display", orgId],
    queryFn: () => api<DisplayBoard>(`/api/v1/display/${orgId}`),
  });
  const live = useQueueSocket([`display:${orgId}`]);

  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  const data = board.data;

  return (
    <div className="min-h-screen bg-canvas px-4 py-4 text-ink sm:px-8 sm:py-6">
      <ReconnectBanner status={live.status} />
      <header className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between sm:gap-6">
        <div className="min-w-0">
          <p className="flex items-center gap-2 text-sm font-semibold uppercase tracking-[0.2em] text-teal">
            <Logo className="h-7 w-7" />
            Now serving
          </p>
          <h1 className="break-words text-3xl font-semibold sm:text-4xl">{data?.orgName ?? "Queue display"}</h1>
        </div>
        <div className="sm:text-right">
          <p className="text-4xl font-semibold tabular-nums sm:text-5xl">{formatClock(now)}</p>
          <p className="text-muted">Average wait {formatWait(data?.averageWaitSeconds ?? 0)}</p>
        </div>
      </header>
      <section className="mt-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {(data?.counters ?? []).map((counter) => {
          const paused = counter.status !== "ACTIVE";
          return (
            <article key={counter.id} className={`rounded-[24px] p-5 sm:p-6 ${paused ? "bg-sand" : "bg-white"} shadow-card`}>
              <p className="text-lg text-muted">{counter.name}</p>
              <p className="mt-3 break-words text-5xl font-semibold tracking-tight sm:text-7xl">{paused ? "Break" : counter.currentToken ?? "—"}</p>
              <p className="mt-2 text-lg sm:text-xl">{paused ? "Counter is paused" : counter.serviceName ?? "Waiting for the next call"}</p>
              {counter.priorityLevel && !paused && <div className="mt-3"><Badge level={counter.priorityLevel} /></div>}
            </article>
          );
        })}
      </section>
      <section className="mt-6 rounded-[24px] bg-white p-5 shadow-card">
        <h2 className="text-sm font-semibold uppercase tracking-wide text-muted">Next up</h2>
        <div className="mt-3 flex flex-wrap gap-3">
          {(data?.nextUp ?? []).map((token) => (
            <div key={`${token.serviceName}-${token.displayCode}`} className="flex items-center gap-3 rounded-2xl bg-canvas px-4 py-3">
              <span className="text-3xl font-semibold">{token.displayCode}</span>
              <span className="text-sm text-muted">{token.serviceName}</span>
              <Badge level={token.priorityLevel === "NORMAL" && token.type === "APPOINTMENT" ? "APPOINTMENT" : token.priorityLevel} />
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
