import { Link, Navigate, useParams } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { api, homeFor, readAuth, type Organization, type ServiceItem } from "../api";
import { Card, Shell } from "../ui";

const kinds = [
  { type: "CLINIC", title: "Hospital", detail: "Clinics and outpatient counters" },
  { type: "BANK", title: "Bank", detail: "Teller and account desks" },
  { type: "OFFICE", title: "Office", detail: "Government and civic counters" },
] as const;

export function PlacesPage() {
  const profile = readAuth()?.profile;
  if (!profile) return <Navigate to="/" replace />;
  if (profile.role !== "CUSTOMER" && profile.role !== "GUEST") {
    return <Navigate to={homeFor(profile.role)} replace />;
  }

  return (
    <Shell>
      <h1 className="text-2xl font-semibold sm:text-3xl">Where do you need a token?</h1>
      <p className="mt-2 text-muted">Choose a hospital, bank, or office. The next page shows that place.</p>
      <div className="mt-5 grid gap-3 sm:grid-cols-3">
        {kinds.map((kind) => (
          <Link key={kind.type} to={`/places/${kind.type}`} className="rounded-[20px] border border-[#d7e6e6] bg-white p-5 shadow-card">
            <span className="block text-lg font-semibold">{kind.title}</span>
            <span className="text-sm text-muted">{kind.detail}</span>
          </Link>
        ))}
      </div>
    </Shell>
  );
}

export function PlacePage() {
  const { type = "" } = useParams();
  const kind = kinds.find((item) => item.type === type);
  const profile = readAuth()?.profile;
  const places = useQuery({
    queryKey: ["public-orgs"],
    queryFn: () => api<Organization[]>("/api/v1/public/organizations"),
  });
  const matches = (places.data ?? []).filter((org) => org.type === type);

  if (!profile) return <Navigate to="/" replace />;
  if (!kind) return <Navigate to="/places" replace />;

  return (
    <Shell>
      <p className="text-sm"><Link className="font-semibold text-teal" to="/places">All places</Link></p>
      <h1 className="mt-2 text-3xl font-semibold">{kind.title}</h1>
      <p className="mt-2 text-muted">{kind.detail}</p>
      {places.isError && <p className="mt-4 text-sm text-[#7a2430]">The list of places could not be loaded.</p>}
      <div className="mt-5 grid gap-4">
        {matches.map((org) => <PlaceCard key={org.id} org={org} />)}
        {!places.isLoading && matches.length === 0 && <p className="text-muted">No {kind.title.toLowerCase()} is open for tokens yet.</p>}
      </div>
    </Shell>
  );
}

function PlaceCard({ org }: { org: Organization }) {
  const services = useQuery({
    queryKey: ["public-services", org.id],
    queryFn: () => api<ServiceItem[]>(`/api/v1/public/organizations/${org.id}/services`),
  });
  return (
    <Card>
      <h2 className="text-xl font-semibold">{org.name}</h2>
      {org.address && <p className="mt-1 text-sm text-muted">{org.address}</p>}
      <p className="mt-2 text-sm text-muted">
        Open {org.openTime.slice(0, 5)}–{org.closeTime.slice(0, 5)} · {org.workingDays.replaceAll(",", ", ")}
        {org.queueOpen ? "" : " · Queue closed"}
      </p>
      <ul className="mt-3 space-y-2">
        {(services.data ?? []).map((service) => (
          <li key={service.id} className="flex items-center justify-between gap-3 rounded-2xl bg-canvas px-3 py-2">
            <span className="font-medium">{service.name}</span>
            <span className="text-sm text-muted">Prefix {service.codePrefix}</span>
          </li>
        ))}
      </ul>
      <Link to={`/org/${org.id}`} className="mt-4 inline-flex min-h-[44px] items-center font-semibold text-teal">
        Get a token here
      </Link>
    </Card>
  );
}
