import { FormEvent, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { api, clearAuth, homeFor, readAuth, writeAuth, type AuthResponse } from "../api";
import { Button, Card, ErrorNote, Field, Shell, inputClass } from "../ui";

type Door = "ADMIN" | "STAFF" | "CUSTOMER";

const doors: Array<{ id: Door; label: string; email: string; password: string }> = [
  { id: "ADMIN", label: "Admin", email: "admin@greenview.example", password: "Admin@12345" },
  { id: "STAFF", label: "Staff", email: "staff1@greenview.example", password: "Staff@12345" },
  { id: "CUSTOMER", label: "User", email: "user@greenview.example", password: "User@12345" },
];

export function LoginPage() {
  const navigate = useNavigate();
  const existing = readAuth();
  const [door, setDoor] = useState<Door>("CUSTOMER");
  const [email, setEmail] = useState(doors[2].email);
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);

  if (existing) {
    return <Navigate to={homeFor(existing.profile.role)} replace />;
  }

  function choose(next: Door) {
    const match = doors.find((item) => item.id === next)!;
    setDoor(next);
    setEmail(match.email);
    setError(null);
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      const auth = await api<AuthResponse>("/api/v1/auth/login", {
        method: "POST",
        body: JSON.stringify({ email, password }),
      });
      if (auth.profile.role !== door) {
        clearAuth();
        const label = doors.find((item) => item.id === auth.profile.role)?.label ?? auth.profile.role;
        setError(`This account is a ${label.toLowerCase()} account. Choose ${label} below.`);
        return;
      }
      writeAuth(auth);
      navigate(homeFor(auth.profile.role));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Login failed");
    }
  }

  const hint = doors.find((item) => item.id === door)!;

  return (
    <Shell>
      <Card>
        <h1 className="text-2xl font-semibold">Sign in</h1>
        <p className="mt-1 text-sm text-muted">Use the email on your account, then choose how you are signing in.</p>
        <form className="mt-5 space-y-4" onSubmit={submit}>
          <Field label="Email or username">
            <input className={inputClass} type="text" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} required />
          </Field>
          <Field label="Password">
            <input className={inputClass} type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required />
          </Field>
          <div>
            <p className="mb-2 text-sm font-medium">Sign in as</p>
            <div className="grid grid-cols-3 gap-2">
              {doors.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  aria-pressed={door === item.id}
                  onClick={() => choose(item.id)}
                  className={`min-h-[44px] rounded-2xl px-2 text-sm font-semibold sm:text-base ${door === item.id ? "bg-teal text-white" : "bg-teal-light text-ink"}`}
                >
                  {item.label}
                </button>
              ))}
            </div>
          </div>
          <ErrorNote message={error} />
          <Button type="submit">Sign in</Button>
        </form>
        <p className="mt-4 text-sm text-muted">
          New here? <Link className="font-semibold text-teal" to="/register">Create a user account</Link>
        </p>
        <p className="mt-3 break-words text-sm text-muted">Demo {hint.label.toLowerCase()}: {hint.email} / {hint.password}</p>
      </Card>
    </Shell>
  );
}

export function RegisterPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({ name: "", email: "", phone: "", password: "" });
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      const auth = await api<AuthResponse>("/api/v1/auth/register", {
        method: "POST",
        body: JSON.stringify(form),
      });
      writeAuth(auth);
      navigate("/places");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not register");
    }
  }

  return (
    <Shell>
      <Card>
        <h1 className="text-2xl font-semibold">Create an account</h1>
        <form className="mt-5 space-y-4" onSubmit={submit}>
          <Field label="Name"><input className={inputClass} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required /></Field>
          <Field label="Email"><input className={inputClass} type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required /></Field>
          <Field label="Phone"><input className={inputClass} type="tel" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} /></Field>
          <Field label="Password"><input className={inputClass} type="password" minLength={8} value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} required /></Field>
          <ErrorNote message={error} />
          <Button type="submit">Create account</Button>
        </form>
        <p className="mt-4 text-sm"><Link className="font-semibold text-teal" to="/">Back to sign in</Link></p>
      </Card>
    </Shell>
  );
}
