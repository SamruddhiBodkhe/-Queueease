import { FormEvent, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, readAuth, writeAuth, type AuthResponse, type Organization, type ServiceItem, type TokenView } from "../api";
import { formatWait } from "../format";
import { useQueueSocket } from "../realtime";
import { Badge, Button, Card, ErrorNote, Field, ReconnectBanner, Shell, inputClass } from "../ui";

export function GetTokenPage() {
  const { orgId = "1", serviceId } = useParams();
  const navigate = useNavigate();
  const org = useQuery({
    queryKey: ["org", orgId],
    queryFn: () => api<Organization>(`/api/v1/public/organizations/${orgId}`),
  });
  const services = useQuery({
    queryKey: ["public-services", orgId],
    queryFn: () => api<ServiceItem[]>(`/api/v1/public/organizations/${orgId}/services`),
  });
  const signedIn = readAuth()?.profile;
  const [selected, setSelected] = useState<number | null>(serviceId ? Number(serviceId) : null);
  const [name, setName] = useState(signedIn && signedIn.role === "CUSTOMER" ? signedIn.name : "");
  const [phone, setPhone] = useState(signedIn && signedIn.role === "CUSTOMER" ? signedIn.phone ?? "" : "");
  const [email, setEmail] = useState(signedIn?.email ?? "");
  const [priority, setPriority] = useState(false);
  const [channel, setChannel] = useState<"SMS" | "EMAIL">("SMS");
  const [slot, setSlot] = useState("");
  const [error, setError] = useState<string | null>(null);

  const create = useMutation({
    mutationFn: async () => {
      const current = readAuth();
      if (!current || current.profile.role === "GUEST") {
        const guest = await api<AuthResponse>("/api/v1/auth/guest", {
          method: "POST",
          body: JSON.stringify({ name, phone, orgId: Number(orgId) }),
        });
        writeAuth(guest);
      }
      return api<TokenView>("/api/v1/tokens", {
        method: "POST",
        body: JSON.stringify({
          orgId: Number(orgId),
          serviceId: selected,
          customerName: name,
          customerPhone: phone,
          customerEmail: email || null,
          priorityLevel: priority ? "SENIOR" : "NORMAL",
          notifyChannel: channel,
        }),
      });
    },
    onSuccess: (token) => navigate(`/token/${token.id}`),
    onError: (err: Error) => setError(err.message),
  });

  const book = useMutation({
    mutationFn: async () => {
      if (!readAuth()) {
        const guest = await api<AuthResponse>("/api/v1/auth/guest", {
          method: "POST",
          body: JSON.stringify({ name, phone, orgId: Number(orgId) }),
        });
        writeAuth(guest);
      }
      return api("/api/v1/appointments", {
        method: "POST",
        body: JSON.stringify({
          orgId: Number(orgId),
          serviceId: selected,
          customerName: name,
          customerPhone: phone,
          customerEmail: email || null,
          slotStart: new Date(slot).toISOString(),
        }),
      });
    },
    onSuccess: () => setError(null),
    onError: (err: Error) => setError(err.message),
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!selected) {
      setError("Choose a service first.");
      return;
    }
    create.mutate();
  }

  return (
    <Shell>
      <p className="text-sm font-semibold uppercase tracking-wide text-teal">{org.data?.type ?? "Office"}</p>
      <h1 className="mt-1 break-words text-2xl font-semibold sm:text-3xl">{org.data?.name ?? "Get your token"}</h1>
      {org.data && (
        <p className="mt-2 text-muted">
          Open {org.data.openTime.slice(0, 5)}–{org.data.closeTime.slice(0, 5)} · {org.data.workingDays.replaceAll(",", ", ")}
          {org.data.queueOpen ? "" : " · Queue closed"}
        </p>
      )}
      <form className="mt-5 space-y-3" onSubmit={submit}>
        <div className="grid gap-3">
          {(services.data ?? []).map((service) => (
            <button
              type="button"
              key={service.id}
              onClick={() => setSelected(service.id)}
              className={`rounded-[20px] border p-4 text-left ${selected === service.id ? "border-teal bg-teal-light" : "border-[#d7e6e6] bg-white"}`}
            >
              <span className="flex items-center justify-between gap-3">
                <span>
                  <span className="block text-lg font-semibold">{service.name}</span>
                  <span className="text-sm text-muted">Prefix {service.codePrefix}</span>
                </span>
                <span className="text-right">
                  <span className="block text-lg font-semibold">{formatWait(service.estimatedWaitSeconds ?? 0)}</span>
                  <span className="text-xs text-muted">estimated wait</span>
                </span>
              </span>
            </button>
          ))}
        </div>
        <Card>
          <div className="space-y-3">
            <Field label="Your name">
              <input className={inputClass} value={name} onChange={(e) => setName(e.target.value)} autoComplete="name" required />
            </Field>
            <Field label="Phone">
              <input className={inputClass} value={phone} onChange={(e) => setPhone(e.target.value)} type="tel" autoComplete="tel" required />
            </Field>
            <label className="flex min-h-[44px] items-center gap-3 text-sm">
              <input type="checkbox" checked={priority} onChange={(e) => setPriority(e.target.checked)} />
              Priority service (senior or assisted visitor)
            </label>
            <Field label="Alert me by">
              <select className={inputClass} value={channel} onChange={(e) => setChannel(e.target.value as "SMS" | "EMAIL")}>
                <option value="SMS">SMS</option>
                <option value="EMAIL">Email</option>
              </select>
            </Field>
            {channel === "EMAIL" && (
              <Field label="Email">
                <input className={inputClass} type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
              </Field>
            )}
            <ErrorNote message={error} />
            <Button type="submit" disabled={create.isPending}>Get my token</Button>
          </div>
        </Card>
        <Card>
          <h2 className="text-lg font-semibold">Or book a slot</h2>
          <p className="mt-1 text-sm text-muted">The clinic sends the confirmation to this address, not to the clinic inbox.</p>
          <div className="mt-3 space-y-3">
            <Field label="Email for confirmation">
              <input className={inputClass} type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
            </Field>
            <Field label="Appointment time">
              <input className={inputClass} type="datetime-local" value={slot} onChange={(e) => setSlot(e.target.value)} />
            </Field>
            <Button
              tone="secondary"
              disabled={book.isPending || !slot || !selected || !email.trim()}
              onClick={() => book.mutate()}
            >
              {book.isSuccess ? "Confirmation sent" : "Book appointment"}
            </Button>
            {book.isSuccess && <p className="text-sm text-teal">Sent to {email.trim()} from the clinic.</p>}
          </div>
        </Card>
      </form>
    </Shell>
  );
}

export function LiveTokenPage() {
  const { tokenId = "" } = useParams();
  const queryClient = useQueryClient();
  const token = useQuery({
    queryKey: ["token", tokenId],
    queryFn: () => api<TokenView>(`/api/v1/tokens/${tokenId}`),
    refetchOnWindowFocus: true,
  });
  const rooms = token.data ? [`token:${token.data.id}`, `queue:${token.data.serviceId}`] : [];
  const live = useQueueSocket(rooms);
  const [error, setError] = useState<string | null>(null);

  async function act(path: string) {
    setError(null);
    try {
      await api(`/api/v1/tokens/${tokenId}/${path}`, { method: "POST" });
      await queryClient.invalidateQueries({ queryKey: ["token", tokenId] });
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not update the token");
    }
  }

  const data = token.data;
  const closeness = !data || data.peopleAhead <= 0 ? 100 : Math.max(8, Math.round(100 / (data.peopleAhead + 1)));

  return (
    <Shell>
      <ReconnectBanner status={live.status} />
      {live.alert && <p role="status" className="mb-4 rounded-2xl bg-mist px-3 py-2 text-sm">{live.alert}</p>}
      <ErrorNote message={error ?? (token.error instanceof Error ? token.error.message : null)} />
      {data && (
        <Card>
          <p className="text-sm text-muted">{data.serviceName}</p>
          <p className="mt-2 break-words text-5xl font-semibold tracking-tight sm:text-7xl">{data.displayCode}</p>
          <div className="mt-3 flex flex-wrap gap-2">
            <Badge level={data.priorityLevel} />
            <span className="rounded-full bg-canvas px-2 py-1 text-xs font-semibold">{data.status.replaceAll("_", " ")}</span>
          </div>
          <dl className="mt-6 grid grid-cols-2 gap-3 text-sm">
            <div className="rounded-2xl bg-canvas p-3">
              <dt className="text-muted">Now serving</dt>
              <dd className="text-2xl font-semibold">{data.nowServing[0] ?? "—"}</dd>
            </div>
            <div className="rounded-2xl bg-canvas p-3">
              <dt className="text-muted">People ahead</dt>
              <dd className="text-2xl font-semibold">{data.peopleAhead}</dd>
            </div>
          </dl>
          <p className="mt-4 text-sm text-muted">Estimated wait</p>
          <p className="text-2xl font-semibold">{formatWait(data.estimatedWaitSeconds)}</p>
          <div className="mt-2 h-3 overflow-hidden rounded-full bg-teal-light" aria-hidden="true">
            <div className="h-full rounded-full bg-teal" style={{ width: `${closeness}%` }} />
          </div>
          <p className="mt-4 text-sm text-muted">
            {data.notifyChannel === "EMAIL" ? "We will email you" : "We will text you"} when you are close and when you are called.
          </p>
          {data.steppedOut && <p className="mt-3 rounded-2xl bg-sand px-3 py-2 text-sm">You stepped out. Your place is held until the grace period ends.</p>}
          <div className="mt-5 grid gap-3">
            {data.status === "WAITING" && !data.steppedOut && (
              <Button tone="secondary" onClick={() => act("step-out")}>Step out, keep my place</Button>
            )}
            {data.steppedOut && <Button onClick={() => act("rejoin")}>Rejoin the queue</Button>}
            {(data.status === "WAITING" || data.status === "CALLED") && (
              <Button tone="danger" onClick={() => act("cancel")}>Cancel token</Button>
            )}
          </div>
        </Card>
      )}
    </Shell>
  );
}
