import { Link, useLocation } from "react-router-dom";
import type { ReactNode } from "react";
import { homeFor, readAuth } from "./api";

export function Logo({ className = "h-9 w-9" }: { className?: string }) {
  return (
    <svg className={className} viewBox="0 0 64 64" aria-hidden="true">
      <rect width="64" height="64" rx="18" fill="#0E7C7B" />
      <rect x="14" y="16" width="36" height="32" rx="7" fill="#F3F8F8" />
      <path d="M14 28.5h6.2a4.2 4.2 0 0 1 0 7H14M50 28.5h-6.2a4.2 4.2 0 0 0 0 7H50" fill="#0E7C7B" />
      <circle cx="25" cy="32" r="2.6" fill="#0E7C7B" opacity="0.45" />
      <circle cx="32" cy="32" r="2.6" fill="#0E7C7B" opacity="0.72" />
      <circle cx="39" cy="32" r="3.1" fill="#0E7C7B" />
    </svg>
  );
}

export function ProfileIcon({ className = "h-6 w-6" }: { className?: string }) {
  return (
    <svg className={className} viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <circle cx="12" cy="8" r="3.25" stroke="currentColor" strokeWidth="1.8" />
      <path d="M5.5 19.25c1.2-2.7 3.55-4 6.5-4s5.3 1.3 6.5 4" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
    </svg>
  );
}

function headerLinks(role: string, orgId: number | null): Array<{ to: string; label: string }> {
  if (role === "ADMIN") {
    return [
      { to: "/admin?tab=organization", label: "Organization" },
      { to: "/admin?tab=services", label: "Services" },
      { to: "/admin?tab=counters", label: "Counters" },
      { to: "/admin?tab=staff", label: "Staff" },
      { to: "/admin?tab=settings", label: "Rules" },
      { to: "/admin?tab=reports", label: "Reports" },
    ];
  }
  if (role === "STAFF") {
    return [
      { to: "/staff", label: "Console" },
      { to: `/display/${orgId ?? 1}`, label: "Board" },
    ];
  }
  return [
    { to: "/places/CLINIC", label: "Hospital" },
    { to: "/places/BANK", label: "Bank" },
    { to: "/places/OFFICE", label: "Office" },
  ];
}

function linkActive(to: string, pathname: string, search: string): boolean {
  const url = new URL(to, "http://local");
  if (url.pathname !== pathname) return false;
  const tab = url.searchParams.get("tab");
  if (!tab) return true;
  return (new URLSearchParams(search).get("tab") ?? "reports") === tab;
}

export function Shell({ children, wide = false }: { children: ReactNode; wide?: boolean }) {
  const location = useLocation();
  const profile = readAuth()?.profile;
  const home = profile ? homeFor(profile.role) : "/";
  const links = profile ? headerLinks(profile.role, profile.orgId) : [];

  return (
    <div className="min-h-screen bg-canvas text-ink">
      <a href="#content" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:bg-white focus:px-3 focus:py-2">
        Skip to content
      </a>
      <header className="sticky top-0 z-20 border-b border-[#d5e4e4] bg-white/80 backdrop-blur">
        <div className="grid w-full grid-cols-[1fr_auto] items-center gap-x-3 gap-y-2 px-4 py-3 sm:grid-cols-[auto_minmax(0,1fr)_auto] sm:px-6">
          <Link to={home} className="flex min-w-0 items-center gap-2 justify-self-start font-semibold" aria-label="QueueEase">
            <Logo className="h-9 w-9 shrink-0" />
            <span className="truncate">QueueEase</span>
          </Link>
          {links.length > 0 && (
            <nav aria-label="Features" className="col-span-2 flex flex-wrap justify-center gap-2 sm:col-span-1 sm:col-start-2 sm:row-start-1">
              {links.map((item) => {
                const active = linkActive(item.to, location.pathname, location.search);
                return (
                  <Link
                    key={item.to}
                    to={item.to}
                    aria-current={active ? "page" : undefined}
                    className={`inline-flex min-h-[44px] items-center rounded-full px-3 text-sm font-semibold ${active ? "bg-teal text-white" : "text-ink hover:bg-teal-light"}`}
                  >
                    {item.label}
                  </Link>
                );
              })}
            </nav>
          )}
          {profile && (
            <Link
              to="/profile"
              aria-label={`Profile, ${profile.name}`}
              className="col-start-2 row-start-1 grid h-11 w-11 place-items-center justify-self-end rounded-full text-teal hover:bg-teal-light sm:col-start-3"
            >
              <ProfileIcon />
            </Link>
          )}
        </div>
      </header>
      <main id="content" className={`mx-auto w-full min-w-0 px-4 py-6 sm:px-6 ${wide ? "max-w-6xl" : "max-w-3xl"}`}>
        {children}
      </main>
    </div>
  );
}

export function Card({ children, className = "" }: { children: ReactNode; className?: string }) {
  return <section className={`rounded-[20px] border border-[#d7e6e6] bg-white p-5 shadow-card ${className}`}>{children}</section>;
}

export function Button({
  children,
  tone = "primary",
  type = "button",
  disabled,
  onClick,
}: {
  children: ReactNode;
  tone?: "primary" | "secondary" | "danger" | "ghost";
  type?: "button" | "submit";
  disabled?: boolean;
  onClick?: () => void;
}) {
  const tones = {
    primary: "bg-teal text-white hover:bg-[#0b6a69]",
    secondary: "bg-teal-light text-ink hover:bg-[#c9e8e6]",
    danger: "bg-[#9b3b3b] text-white hover:bg-[#822f2f]",
    ghost: "bg-white text-ink border border-[#c9d8d8] hover:bg-canvas",
  };
  return (
    <button
      type={type}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex min-h-[44px] items-center justify-center rounded-2xl px-4 py-2 font-semibold disabled:opacity-50 ${tones[tone]}`}
    >
      {children}
    </button>
  );
}

export function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <label className="block text-sm font-medium">
      <span className="mb-1 block">{label}</span>
      {children}
    </label>
  );
}

export const inputClass = "min-h-[44px] w-full rounded-2xl border border-[#c9d8d8] bg-white px-3 text-ink";

export function Badge({ level }: { level: string }) {
  const tone = level === "EMERGENCY"
    ? "bg-[#fde8e8] text-[#7a2430]"
    : level === "SENIOR" || level === "PRIORITY"
      ? "bg-sand text-[#6b5420]"
      : level === "APPOINTMENT"
        ? "bg-mist text-[#1d3f73]"
        : "bg-teal-light text-[#0c4f4e]";
  const label = level === "SENIOR" || level === "PRIORITY" ? "Priority" : level === "EMERGENCY" ? "Emergency" : level === "APPOINTMENT" ? "Appointment" : "Standard";
  return <span className={`rounded-full px-2 py-1 text-xs font-semibold ${tone}`}>{label}</span>;
}

export function ErrorNote({ message }: { message: string | null }) {
  if (!message) return null;
  return <p role="alert" className="rounded-2xl bg-[#fde8e8] px-3 py-2 text-sm text-[#7a2430]">{message}</p>;
}

export function ReconnectBanner({ status }: { status: "connecting" | "live" | "reconnecting" }) {
  if (status === "live") return null;
  const text = status === "reconnecting" ? "Reconnecting…" : "Connecting…";
  return (
    <div role="status" className="mb-4 rounded-2xl bg-sand px-3 py-2 text-center text-sm font-medium text-[#6b5420]">
      {text} The queue will catch up automatically.
    </div>
  );
}
