import { FormEvent, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { QRCodeSVG } from "qrcode.react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import {
  api,
  downloadReport,
  readAuth,
  type CounterView,
  type Organization,
  type OrgSettings,
  type PeakHour,
  type ServiceItem,
  type ServiceReport,
  type StaffUser,
  type SummaryReport,
} from "../api";
import { Button, Card, ErrorNote, Field, Shell, inputClass } from "../ui";

type Tab = "organization" | "services" | "counters" | "staff" | "settings" | "reports";

export function AdminPage() {
  const profile = readAuth()?.profile;
  const orgId = profile?.orgId ?? 1;
  const [params] = useSearchParams();
  const requested = params.get("tab");
  const tab: Tab = requested === "organization" || requested === "services" || requested === "counters" || requested === "staff" || requested === "settings" || requested === "reports"
    ? requested
    : "reports";
  if (!profile || profile.role !== "ADMIN") {
    return (
      <Shell wide>
        <Card>
          <h1 className="text-2xl font-semibold">Admin</h1>
          <p className="mt-2 text-muted">Sign in as a manager to set up the office and read reports.</p>
          <a className="mt-4 inline-flex font-semibold text-teal" href="/">Sign in</a>
        </Card>
      </Shell>
    );
  }
  return (
    <Shell wide>
      <h1 className="text-2xl font-semibold sm:text-3xl">Office setup</h1>
      <div className="mt-4">
        {tab === "organization" && <OrgTab orgId={orgId} />}
        {tab === "services" && <ServicesTab orgId={orgId} />}
        {tab === "counters" && <CountersTab orgId={orgId} />}
        {tab === "staff" && <StaffTab orgId={orgId} />}
        {tab === "settings" && <SettingsTab orgId={orgId} />}
        {tab === "reports" && <ReportsTab orgId={orgId} />}
      </div>
    </Shell>
  );
}

function OrgTab({ orgId }: { orgId: number }) {
  const queryClient = useQueryClient();
  const org = useQuery({ queryKey: ["org-admin", orgId], queryFn: () => api<Organization>(`/api/v1/organizations/${orgId}`) });
  const [error, setError] = useState<string | null>(null);
  const save = useMutation({
    mutationFn: (body: Organization) => api<Organization>(`/api/v1/organizations/${orgId}`, { method: "PUT", body: JSON.stringify({
      name: body.name, type: body.type, address: body.address, timezone: body.timezone,
      openTime: body.openTime, closeTime: body.closeTime, workingDays: body.workingDays, queueOpen: body.queueOpen,
    }) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["org-admin", orgId] }),
    onError: (err: Error) => setError(err.message),
  });
  if (!org.data) return <Card>Loading organization…</Card>;
  return (
    <Card>
      <form className="grid gap-3 md:grid-cols-2" onSubmit={(event) => { event.preventDefault(); save.mutate(org.data!); }}>
        <Field label="Name"><input className={inputClass} value={org.data.name} onChange={(e) => queryClient.setQueryData(["org-admin", orgId], { ...org.data, name: e.target.value })} /></Field>
        <Field label="Type">
          <select className={inputClass} value={org.data.type} onChange={(e) => queryClient.setQueryData(["org-admin", orgId], { ...org.data, type: e.target.value })}>
            <option>CLINIC</option><option>BANK</option><option>OFFICE</option>
          </select>
        </Field>
        <Field label="Opens"><input className={inputClass} type="time" value={org.data.openTime.slice(0, 5)} onChange={(e) => queryClient.setQueryData(["org-admin", orgId], { ...org.data, openTime: e.target.value })} /></Field>
        <Field label="Closes"><input className={inputClass} type="time" value={org.data.closeTime.slice(0, 5)} onChange={(e) => queryClient.setQueryData(["org-admin", orgId], { ...org.data, closeTime: e.target.value })} /></Field>
        <Field label="Working days"><input className={inputClass} value={org.data.workingDays} onChange={(e) => queryClient.setQueryData(["org-admin", orgId], { ...org.data, workingDays: e.target.value })} /></Field>
        <Field label="Timezone"><input className={inputClass} value={org.data.timezone} onChange={(e) => queryClient.setQueryData(["org-admin", orgId], { ...org.data, timezone: e.target.value })} /></Field>
        <label className="flex min-h-[44px] items-center gap-2 text-sm"><input type="checkbox" checked={org.data.queueOpen} onChange={(e) => queryClient.setQueryData(["org-admin", orgId], { ...org.data, queueOpen: e.target.checked })} /> Queue is open</label>
        <div className="md:col-span-2"><ErrorNote message={error} /><Button type="submit">Save organization</Button></div>
      </form>
    </Card>
  );
}

function ServicesTab({ orgId }: { orgId: number }) {
  const queryClient = useQueryClient();
  const services = useQuery({ queryKey: ["services", orgId], queryFn: () => api<ServiceItem[]>(`/api/v1/services?orgId=${orgId}`) });
  const [form, setForm] = useState({ name: "", codePrefix: "D", avgServiceSeconds: 300, maxQueueSize: 100 });
  const [error, setError] = useState<string | null>(null);
  const [pendingId, setPendingId] = useState<number | null>(null);
  const origin = window.location.origin;
  const create = useMutation({
    mutationFn: () => api("/api/v1/services", { method: "POST", body: JSON.stringify({ ...form, orgId, active: true }) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["services", orgId] }),
    onError: (err: Error) => setError(err.message),
  });
  const remove = useMutation({
    mutationFn: (id: number) => api(`/api/v1/services/${id}`, { method: "DELETE" }),
    onSuccess: async () => {
      setPendingId(null);
      setError(null);
      await queryClient.invalidateQueries({ queryKey: ["services", orgId] });
    },
    onError: (err: Error) => setError(err.message),
  });
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      {(services.data ?? []).map((service) => (
        <Card key={service.id}>
          <h2 className="text-xl font-semibold">{service.name}</h2>
          <p className="text-sm text-muted">Prefix {service.codePrefix} · {service.avgServiceSeconds}s average · max {service.maxQueueSize}</p>
          <div className="mt-3 flex items-center gap-4">
            <QRCodeSVG value={`${origin}/org/${orgId}/service/${service.id}`} size={96} />
            <p className="text-sm text-muted">QR opens the token page for this service.</p>
          </div>
          <div className="mt-3 flex flex-wrap gap-2">
            {pendingId === service.id ? (
              <>
                <Button tone="danger" onClick={() => remove.mutate(service.id)}>Confirm delete</Button>
                <Button tone="ghost" onClick={() => setPendingId(null)}>Cancel</Button>
              </>
            ) : (
              <Button tone="danger" onClick={() => { setError(null); setPendingId(service.id); }}>Delete</Button>
            )}
          </div>
        </Card>
      ))}
      <Card>
        <h2 className="text-lg font-semibold">Add a service</h2>
        <form className="mt-3 space-y-3" onSubmit={(event: FormEvent) => { event.preventDefault(); create.mutate(); }}>
          <Field label="Name"><input className={inputClass} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required /></Field>
          <Field label="Prefix"><input className={inputClass} value={form.codePrefix} onChange={(e) => setForm({ ...form, codePrefix: e.target.value })} required /></Field>
          <ErrorNote message={error} />
          <Button type="submit">Add service</Button>
        </form>
      </Card>
    </div>
  );
}

function CountersTab({ orgId }: { orgId: number }) {
  const queryClient = useQueryClient();
  const counters = useQuery({ queryKey: ["counters", orgId], queryFn: () => api<CounterView[]>(`/api/v1/counters?orgId=${orgId}`) });
  const services = useQuery({ queryKey: ["services", orgId], queryFn: () => api<ServiceItem[]>(`/api/v1/services?orgId=${orgId}`) });
  const [name, setName] = useState("Counter 4");
  const [serviceId, setServiceId] = useState<number | "">("");
  const [error, setError] = useState<string | null>(null);
  const [pendingId, setPendingId] = useState<number | null>(null);
  const create = useMutation({
    mutationFn: () => api("/api/v1/counters", { method: "POST", body: JSON.stringify({ orgId, name, status: "ACTIVE", serviceIds: serviceId ? [serviceId] : [] }) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["counters", orgId] }),
    onError: (err: Error) => setError(err.message),
  });
  const remove = useMutation({
    mutationFn: (id: number) => api(`/api/v1/counters/${id}`, { method: "DELETE" }),
    onSuccess: async () => {
      setPendingId(null);
      setError(null);
      await queryClient.invalidateQueries({ queryKey: ["counters", orgId] });
    },
    onError: (err: Error) => setError(err.message),
  });
  return (
    <Card>
      <ul className="divide-y divide-[#e4eeee]">
        {(counters.data ?? []).map((counter) => (
          <li key={counter.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
            <span>
              <span className="font-semibold">{counter.name}</span>
              <span className="ml-2 text-sm text-muted">{counter.status} · {counter.staffName ?? "Unassigned"}</span>
            </span>
            {pendingId === counter.id ? (
              <span className="flex gap-2">
                <Button tone="danger" onClick={() => remove.mutate(counter.id)}>Confirm delete</Button>
                <Button tone="ghost" onClick={() => setPendingId(null)}>Cancel</Button>
              </span>
            ) : (
              <Button tone="danger" onClick={() => { setError(null); setPendingId(counter.id); }}>Delete</Button>
            )}
          </li>
        ))}
      </ul>
      <form className="mt-4 grid gap-3 md:grid-cols-3" onSubmit={(event) => { event.preventDefault(); create.mutate(); }}>
        <input className={inputClass} value={name} onChange={(e) => setName(e.target.value)} aria-label="Counter name" />
        <select className={inputClass} value={serviceId} onChange={(e) => setServiceId(Number(e.target.value))} aria-label="Service">
          <option value="">Service</option>
          {(services.data ?? []).map((service) => <option key={service.id} value={service.id}>{service.name}</option>)}
        </select>
        <Button type="submit">Add counter</Button>
      </form>
      <ErrorNote message={error} />
    </Card>
  );
}

function StaffTab({ orgId }: { orgId: number }) {
  const queryClient = useQueryClient();
  const staff = useQuery({ queryKey: ["staff", orgId], queryFn: () => api<StaffUser[]>(`/api/v1/staff?orgId=${orgId}`) });
  const [form, setForm] = useState({ name: "", email: "", phone: "", password: "" });
  const [error, setError] = useState<string | null>(null);
  const [pendingId, setPendingId] = useState<number | null>(null);
  const create = useMutation({
    mutationFn: () => api("/api/v1/staff", { method: "POST", body: JSON.stringify({ ...form, orgId }) }),
    onSuccess: () => {
      setForm({ name: "", email: "", phone: "", password: "" });
      queryClient.invalidateQueries({ queryKey: ["staff", orgId] });
    },
    onError: (err: Error) => setError(err.message),
  });
  const remove = useMutation({
    mutationFn: (id: number) => api(`/api/v1/staff/${id}`, { method: "DELETE" }),
    onSuccess: async () => {
      setPendingId(null);
      setError(null);
      await queryClient.invalidateQueries({ queryKey: ["staff", orgId] });
      await queryClient.invalidateQueries({ queryKey: ["counters", orgId] });
    },
    onError: (err: Error) => setError(err.message),
  });
  return (
    <Card>
      <ul className="divide-y divide-[#e4eeee]">
        {(staff.data ?? []).map((person) => (
          <li key={person.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
            <span><span className="font-semibold">{person.name}</span> <span className="text-muted">{person.email}</span></span>
            {pendingId === person.id ? (
              <span className="flex gap-2">
                <Button tone="danger" onClick={() => remove.mutate(person.id)}>Confirm delete</Button>
                <Button tone="ghost" onClick={() => setPendingId(null)}>Cancel</Button>
              </span>
            ) : (
              <Button tone="danger" onClick={() => { setError(null); setPendingId(person.id); }}>Delete</Button>
            )}
          </li>
        ))}
      </ul>
      <form className="mt-4 grid gap-3 md:grid-cols-2" onSubmit={(event) => { event.preventDefault(); create.mutate(); }}>
        <input className={inputClass} placeholder="Name" aria-label="Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required />
        <input className={inputClass} placeholder="Email" aria-label="Email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required />
        <input className={inputClass} placeholder="Phone" aria-label="Phone" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
        <input className={inputClass} placeholder="Password" aria-label="Password" type="password" minLength={8} value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} required />
        <Button type="submit">Add staff</Button>
      </form>
      <ErrorNote message={error} />
    </Card>
  );
}

function SettingsTab({ orgId }: { orgId: number }) {
  const settings = useQuery({ queryKey: ["settings", orgId], queryFn: () => api<OrgSettings>(`/api/v1/organizations/${orgId}/settings`) });
  const [draft, setDraft] = useState<OrgSettings | null>(null);
  const [error, setError] = useState<string | null>(null);
  const current = draft ?? settings.data;
  const save = useMutation({
    mutationFn: (body: OrgSettings) => api(`/api/v1/organizations/${orgId}/settings`, { method: "PUT", body: JSON.stringify(body) }),
    onError: (err: Error) => setError(err.message),
  });
  if (!current) return <Card>Loading rules…</Card>;
  const fields: Array<[keyof OrgSettings, string]> = [
    ["alertBeforeN", "Alert when this many people are ahead"],
    ["maxMissedCalls", "Recalls before a no-show"],
    ["recallIntervalSeconds", "Seconds between recalls"],
    ["gracePeriodSeconds", "Grace period to rejoin (seconds)"],
    ["priorityRatio", "Normal tokens per priority token"],
  ];
  return (
    <Card>
      <form className="grid gap-3 md:grid-cols-2" onSubmit={(event) => { event.preventDefault(); save.mutate(current); }}>
        {fields.map(([key, label]) => (
          <Field key={key} label={label}>
            <input className={inputClass} type="number" value={Number(current[key])} onChange={(e) => setDraft({ ...current, [key]: Number(e.target.value) })} />
          </Field>
        ))}
        <Field label="Daily number reset">
          <input className={inputClass} type="time" value={String(current.resetTime).slice(0, 5)} onChange={(e) => setDraft({ ...current, resetTime: e.target.value })} />
        </Field>
        <div className="md:col-span-2"><ErrorNote message={error} /><Button type="submit">Save rules</Button></div>
      </form>
    </Card>
  );
}

function ReportsTab({ orgId }: { orgId: number }) {
  const summary = useQuery({ queryKey: ["summary", orgId], queryFn: () => api<SummaryReport>(`/api/v1/reports/summary?orgId=${orgId}`) });
  const byService = useQuery({ queryKey: ["by-service", orgId], queryFn: () => api<ServiceReport[]>(`/api/v1/reports/by-service?orgId=${orgId}`) });
  const peaks = useQuery({ queryKey: ["peaks", orgId], queryFn: () => api<PeakHour[]>(`/api/v1/reports/peak-hours?orgId=${orgId}`) });
  const [error, setError] = useState<string | null>(null);
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Stat label="Tokens" value={summary.data?.total ?? 0} />
        <Stat label="Completed" value={summary.data?.completed ?? 0} />
        <Stat label="No-show" value={`${summary.data?.noShowRate ?? 0}%`} />
        <Stat label="Cancelled" value={`${summary.data?.cancellationRate ?? 0}%`} />
      </div>
      <Card>
        <h2 className="text-lg font-semibold">Completed by service</h2>
        <div className="mt-3 h-64 w-full min-w-0">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={byService.data ?? []}>
              <CartesianGrid stroke="#e4eeee" vertical={false} />
              <XAxis dataKey="serviceName" tick={{ fontSize: 12 }} interval={0} tickFormatter={(value: string) => value.length > 14 ? `${value.slice(0, 14)}…` : value} />
              <YAxis allowDecimals={false} />
              <Tooltip />
              <Bar dataKey="completed" fill="#0E7C7B" radius={8} />
            </BarChart>
          </ResponsiveContainer>
        </div>
      </Card>
      <Card>
        <h2 className="text-lg font-semibold">Peak hours</h2>
        <div className="mt-3 h-64 w-full min-w-0">
          <ResponsiveContainer width="100%" height="100%">
            <LineChart data={(peaks.data ?? []).filter((hour) => hour.tokens > 0)}>
              <CartesianGrid stroke="#e4eeee" vertical={false} />
              <XAxis dataKey="hour" />
              <YAxis allowDecimals={false} />
              <Tooltip />
              <Line type="monotone" dataKey="tokens" stroke="#0E7C7B" strokeWidth={3} dot={false} />
            </LineChart>
          </ResponsiveContainer>
        </div>
      </Card>
      <div className="flex flex-wrap gap-2">
        <Button onClick={() => downloadReport(orgId, "csv").catch((err: Error) => setError(err.message))}>Export CSV</Button>
        <Button tone="secondary" onClick={() => downloadReport(orgId, "pdf").catch((err: Error) => setError(err.message))}>Export PDF</Button>
      </div>
      <ErrorNote message={error} />
    </div>
  );
}

function Stat({ label, value }: { label: string; value: string | number }) {
  return <Card><p className="text-sm text-muted">{label}</p><p className="text-3xl font-semibold">{value}</p></Card>;
}
