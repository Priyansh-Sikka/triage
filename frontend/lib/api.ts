import type { Metrics, RecentItem } from "./types";

const BASE = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
const TENANT = process.env.NEXT_PUBLIC_TENANT_ID ?? "default";

async function get<T>(path: string): Promise<T> {
  const res = await fetch(`${BASE}/api/v1${path}`, {
    headers: { "X-Tenant-Id": TENANT },
    cache: "no-store",
  });
  if (!res.ok) {
    throw new Error(`API ${res.status}: ${path}`);
  }
  return res.json() as Promise<T>;
}

export function fetchMetrics(): Promise<Metrics> {
  return get<Metrics>("/metrics");
}

export function fetchRecent(limit = 25): Promise<RecentItem[]> {
  return get<RecentItem[]>(`/ingestions?limit=${limit}`);
}
