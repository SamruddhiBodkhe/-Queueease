import { Navigate, useNavigate } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { api, clearAuth, readAuth, type Profile } from "../api";
import { Button, Card, ProfileIcon, Shell } from "../ui";

function roleLabel(role: string): string {
  if (role === "ADMIN") return "Admin";
  if (role === "STAFF") return "Staff";
  if (role === "CUSTOMER") return "User";
  return "Guest";
}

export function ProfilePage() {
  const navigate = useNavigate();
  const session = readAuth()?.profile;
  const me = useQuery({
    queryKey: ["me", session?.id],
    queryFn: () => api<Profile>("/api/v1/auth/me"),
    enabled: Boolean(session),
  });
  if (!session) return <Navigate to="/" replace />;
  const profile = me.data ?? session;

  return (
    <Shell>
      <Card>
        <div className="flex items-center gap-4">
          <span className="grid h-16 w-16 shrink-0 place-items-center rounded-full bg-teal-light text-teal">
            <ProfileIcon className="h-8 w-8" />
          </span>
          <div className="min-w-0">
            <h1 className="break-words text-2xl font-semibold">{profile.name}</h1>
            <p className="text-sm font-semibold text-teal">{roleLabel(profile.role)}</p>
          </div>
        </div>
        <dl className="mt-6 space-y-4">
          <div>
            <dt className="text-sm text-muted">Email</dt>
            <dd className="break-words font-medium">{profile.email ?? "Not set"}</dd>
          </div>
          <div>
            <dt className="text-sm text-muted">Phone</dt>
            <dd className="break-words font-medium">{profile.phone ?? "Not set"}</dd>
          </div>
        </dl>
        <div className="mt-6">
          <Button
            tone="secondary"
            onClick={() => {
              clearAuth();
              navigate("/");
            }}
          >
            Sign out
          </Button>
        </div>
      </Card>
    </Shell>
  );
}
