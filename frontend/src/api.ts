export interface Profile {
  id: number | null;
  orgId: number | null;
  name: string;
  email: string | null;
  phone: string | null;
  role: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string | null;
  tokenType: string;
  expiresInSeconds: number;
  profile: Profile;
}

export interface Organization {
  id: number;
  name: string;
  type: string;
  address: string | null;
  timezone: string;
  openTime: string;
  closeTime: string;
  workingDays: string;
  queueOpen: boolean;
}

export interface OrgSettings {
  orgId: number;
  alertBeforeN: number;
  maxMissedCalls: number;
  recallIntervalSeconds: number;
  gracePeriodSeconds: number;
  priorityRatio: number;
  resetTime: string;
}

export interface ServiceItem {
  id: number;
  orgId: number;
  name: string;
  codePrefix: string;
  avgServiceSeconds: number;
  maxQueueSize: number;
  active: boolean;
  estimatedWaitSeconds: number | null;
}

export interface TokenView {
  id: number;
  orgId: number;
  serviceId: number;
  serviceName: string;
  counterId: number | null;
  counterName: string | null;
  customerName: string;
  customerPhone: string | null;
  displayCode: string;
  tokenNumber: number;
  priorityLevel: string;
  type: string;
  status: string;
  missedCalls: number;
  peopleAhead: number;
  estimatedWaitSeconds: number;
  nowServing: string[];
  createdAt: string;
  calledAt: string | null;
  startedAt: string | null;
  completedAt: string | null;
  steppedOut: boolean;
  graceExpiresAt: string | null;
  notifyChannel: string;
}

export interface CounterView {
  id: number;
  orgId: number;
  name: string;
  status: string;
  staffUserId: number | null;
  staffName: string | null;
  serviceIds: number[];
  current: TokenView | null;
  upNext: TokenView[];
  waiting: number;
  avgServiceSeconds: number;
  avgWaitSeconds: number;
}

export interface DisplayBoard {
  orgId: number;
  orgName: string;
  timezone: string;
  queueOpen: boolean;
  averageWaitSeconds: number;
  serverTime: string;
  counters: Array<{
    id: number;
    name: string;
    status: string;
    currentToken: string | null;
    serviceName: string | null;
    priorityLevel: string | null;
  }>;
  nextUp: Array<{ displayCode: string; serviceName: string; priorityLevel: string; type: string }>;
}

export interface SummaryReport {
  from: string;
  to: string;
  total: number;
  completed: number;
  noShow: number;
  cancelled: number;
  waiting: number;
  noShowRate: number;
  cancellationRate: number;
  avgWaitSeconds: number | null;
  avgServiceSeconds: number | null;
}

export interface ServiceReport {
  serviceId: number;
  serviceName: string;
  completed: number;
  noShow: number;
  cancelled: number;
  avgWaitSeconds: number | null;
  avgServiceSeconds: number | null;
  total: number;
}

export interface PeakHour {
  hour: number;
  tokens: number;
}

export interface StaffUser {
  id: number;
  orgId: number;
  name: string;
  email: string;
  phone: string | null;
}

const KEY = "sq.auth";

export function readAuth(): AuthResponse | null {
  const raw = sessionStorage.getItem(KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as AuthResponse;
  } catch {
    return null;
  }
}

export function writeAuth(auth: AuthResponse): void {
  sessionStorage.setItem(KEY, JSON.stringify(auth));
  window.dispatchEvent(new Event("sq-auth"));
}

export function clearAuth(): void {
  sessionStorage.removeItem(KEY);
  window.dispatchEvent(new Event("sq-auth"));
}

export function homeFor(role: string): string {
  if (role === "ADMIN") return "/admin";
  if (role === "STAFF") return "/staff";
  return "/places";
}

export class ApiError extends Error {
  code: string;
  details: string[];

  constructor(message: string, code = "ERROR", details: string[] = []) {
    super(message);
    this.code = code;
    this.details = details;
  }
}

export async function api<T>(path: string, init: RequestInit = {}, retry = true): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  const auth = readAuth();
  if (auth?.accessToken) headers.set("Authorization", `Bearer ${auth.accessToken}`);
  const response = await fetch(path, { ...init, headers });
  if (response.status === 401 && retry && auth?.refreshToken) {
    const refreshed = await fetch("/api/v1/auth/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken: auth.refreshToken }),
    });
    if (refreshed.ok) {
      writeAuth((await refreshed.json()) as AuthResponse);
      return api<T>(path, init, false);
    }
    clearAuth();
  }
  if (!response.ok) {
    const text = await response.text();
    let body: { message?: string; code?: string; details?: string[] } | null = null;
    try {
      body = text ? JSON.parse(text) as { message?: string; code?: string; details?: string[] } : null;
    } catch {
      body = null;
    }
    const fallback = text && !text.trim().startsWith("<") ? text.trim() : `Request failed (${response.status})`;
    throw new ApiError(body?.message ?? fallback, body?.code ?? "ERROR", body?.details ?? []);
  }
  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}

export async function downloadReport(orgId: number, format: "csv" | "pdf"): Promise<void> {
  const auth = readAuth();
  const response = await fetch(`/api/v1/reports/export?format=${format}&orgId=${orgId}`, {
    headers: auth?.accessToken ? { Authorization: `Bearer ${auth.accessToken}` } : {},
  });
  if (!response.ok) {
    const body = await response.json().catch(() => null);
    throw new ApiError(body?.message ?? "Export failed", body?.code ?? "ERROR");
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = `queue-report.${format}`;
  link.click();
  URL.revokeObjectURL(url);
}
