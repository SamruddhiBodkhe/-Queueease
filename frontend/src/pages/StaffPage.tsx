import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, readAuth, type CounterView, type ServiceItem, type TokenView } from "../api";
import { formatWait } from "../format";
import { useQueueSocket } from "../realtime";
import { Badge, Button, Card, ErrorNote, ReconnectBanner, Shell } from "../ui";

export function StaffPage() {
  const profile = readAuth()?.profile;
  const orgId = profile?.orgId ?? 1;
  const queryClient = useQueryClient();
  const counters = useQuery({
    queryKey: ["counters", orgId],
    queryFn: () => api<CounterView[]>(`/api/v1/counters?orgId=${orgId}`),
  });
  const services = useQuery({
    queryKey: ["public-services", orgId],
    queryFn: () => api<ServiceItem[]>(`/api/v1/public/organizations/${orgId}/services`),
  });
  const [counterId, setCounterId] = useState<number | null>(null);
  const [transferService, setTransferService] = useState("");
  const [error, setError] = useState<string | null>(null);
  const selected = counters.data?.find((counter) => counter.id === (counterId ?? counters.data[0]?.id));
  const rooms = selected ? [`display:${orgId}`, ...selected.serviceIds.map((id) => `queue:${id}`)] : [`display:${orgId}`];
  const live = useQueueSocket(rooms);

  const action = useMutation({
    mutationFn: async (path: string) => api<TokenView | CounterView>(path, { method: "POST", body: path.includes("transfer") ? JSON.stringify({ serviceId: Number(transferService) }) : undefined }),
    onSuccess: async () => {
      setError(null);
      await queryClient.invalidateQueries({ queryKey: ["counters", orgId] });
    },
    onError: (err: Error) => setError(err.message),
  });

  if (!profile || (profile.role !== "STAFF" && profile.role !== "ADMIN")) {
    return (
      <Shell wide>
        <Card>
          <h1 className="text-2xl font-semibold">Staff console</h1>
          <p className="mt-2 text-muted">Sign in with a staff account to call the next token.</p>
          <a className="mt-4 inline-flex min-h-[44px] items-center font-semibold text-teal" href="/">Go to sign in</a>
        </Card>
      </Shell>
    );
  }

  return (
    <Shell wide>
      <ReconnectBanner status={live.status} />
      <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold sm:text-3xl">Staff console</h1>
          <p className="text-muted">Signed in as {profile.name}</p>
        </div>
        <label className="w-full text-sm font-medium sm:w-auto">
          Counter
          <select
            className="mt-1 block w-full min-h-[44px] max-w-full rounded-2xl border border-[#c9d8d8] bg-white px-3 sm:min-w-[280px]"
            value={selected?.id ?? ""}
            onChange={(event) => setCounterId(Number(event.target.value))}
          >
            {(counters.data ?? []).map((counter) => (
              <option key={counter.id} value={counter.id}>
                {counter.name} · {counter.staffName ?? "Unassigned"} · {counter.status}
              </option>
            ))}
          </select>
        </label>
      </div>
      <ErrorNote message={error} />
      {selected && (
        <div className="grid gap-4 md:grid-cols-[240px_minmax(0,1fr)] xl:grid-cols-[280px_minmax(0,1fr)]">
          <Card>
            <h2 className="text-sm font-semibold uppercase tracking-wide text-muted">This counter</h2>
            <dl className="mt-3 space-y-3">
              <div><dt className="text-sm text-muted">Operator</dt><dd className="text-xl font-semibold">{selected.staffName ?? "Unassigned"}</dd></div>
              <div><dt className="text-sm text-muted">Waiting</dt><dd className="text-3xl font-semibold">{selected.waiting}</dd></div>
              <div><dt className="text-sm text-muted">Avg service</dt><dd className="text-xl font-semibold">{formatWait(selected.avgServiceSeconds)}</dd></div>
              <div><dt className="text-sm text-muted">Avg wait</dt><dd className="text-xl font-semibold">{formatWait(selected.avgWaitSeconds)}</dd></div>
            </dl>
            <div className="mt-4">
              {selected.status === "ACTIVE" ? (
                <Button tone="secondary" onClick={() => action.mutate(`/api/v1/counters/${selected.id}/pause`)}>Pause counter</Button>
              ) : (
                <Button onClick={() => action.mutate(`/api/v1/counters/${selected.id}/resume`)}>Resume counter</Button>
              )}
            </div>
          </Card>
          <Card>
            <p className="text-sm text-muted">Now serving</p>
            {selected.current ? (
              <>
                <p className="mt-1 break-words text-5xl font-semibold sm:text-6xl">{selected.current.displayCode}</p>
                <p className="mt-1">{selected.current.customerName} · {selected.current.serviceName}</p>
                <div className="mt-2"><Badge level={selected.current.priorityLevel} /></div>
                <div className="mt-4 flex flex-wrap gap-2">
                  {selected.current.status === "CALLED" && <Button onClick={() => action.mutate(`/api/v1/tokens/${selected.current!.id}/serve`)}>Mark serving</Button>}
                  <Button onClick={() => action.mutate(`/api/v1/tokens/${selected.current!.id}/complete`)}>Complete</Button>
                  <Button tone="secondary" onClick={() => action.mutate(`/api/v1/tokens/${selected.current!.id}/recall`)}>Recall</Button>
                  <Button tone="ghost" onClick={() => action.mutate(`/api/v1/tokens/${selected.current!.id}/skip`)}>Skip</Button>
                  <Button tone="danger" onClick={() => action.mutate(`/api/v1/tokens/${selected.current!.id}/no-show`)}>No-show</Button>
                </div>
              </>
            ) : (
              <>
                <p className="mt-2 text-2xl font-semibold">Counter is clear</p>
                <div className="mt-4">
                  <Button disabled={selected.status !== "ACTIVE"} onClick={() => action.mutate(`/api/v1/counters/${selected.id}/call-next`)}>Call next</Button>
                </div>
              </>
            )}
            {selected.current && selected.status === "ACTIVE" && (
              <div className="mt-3">
                <Button tone="secondary" onClick={() => action.mutate(`/api/v1/counters/${selected.id}/call-next`)}>Call next</Button>
              </div>
            )}
            <div className="mt-4 flex flex-col gap-2 sm:flex-row sm:flex-wrap sm:items-end">
              <label className="w-full text-sm sm:w-auto">
                Transfer to
                <select className="mt-1 block w-full min-h-[44px] rounded-2xl border border-[#c9d8d8] px-3 sm:min-w-[180px]" value={transferService} onChange={(e) => setTransferService(e.target.value)}>
                  <option value="">Service</option>
                  {(services.data ?? []).map((service) => <option key={service.id} value={service.id}>{service.name}</option>)}
                </select>
              </label>
              <Button
                tone="ghost"
                disabled={!selected.current || !transferService}
                onClick={() => selected.current && action.mutate(`/api/v1/tokens/${selected.current.id}/transfer`)}
              >
                Transfer
              </Button>
            </div>
          </Card>
        </div>
      )}
      <Card className="mt-4">
        <h2 className="text-lg font-semibold">Up next</h2>
        <ul className="mt-3 divide-y divide-[#e4eeee]">
          {(selected?.upNext ?? []).map((token) => (
            <li key={token.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
              <div className="min-w-0">
                <p className="text-2xl font-semibold">{token.displayCode}</p>
                <p className="break-words text-sm text-muted">{token.customerName} · {token.serviceName}</p>
              </div>
              <Badge level={token.priorityLevel} />
            </li>
          ))}
          {selected && selected.upNext.length === 0 && <li className="py-3 text-muted">No one is waiting.</li>}
        </ul>
      </Card>
    </Shell>
  );
}

