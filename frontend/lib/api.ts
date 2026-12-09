import type {
  Agent,
  Incident,
  Metrics,
  SimulationResult,
  Ticket,
  TicketDetail,
} from "./types";

const BASE = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
const TENANT = process.env.NEXT_PUBLIC_TENANT_ID ?? "default";

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${BASE}/api/v1${path}`, {
    ...init,
    headers: {
      "X-Tenant-Id": TENANT,
      ...(init?.body ? { "Content-Type": "application/json" } : {}),
      ...init?.headers,
    },
    cache: "no-store",
  });
  if (!res.ok) {
    throw new Error(`API ${res.status} on ${path}`);
  }
  if (res.status === 204) {
    return undefined as T;
  }
  return (await res.json()) as T;
}

export const fetchMetrics = () => request<Metrics>("/metrics");

export const fetchQueue = (params: {
  limit?: number;
  channel?: string;
  priority?: string;
  status?: string;
} = {}) => {
  const query = new URLSearchParams();
  query.set("limit", String(params.limit ?? 50));
  if (params.channel) query.set("channel", params.channel);
  if (params.priority) query.set("priority", params.priority);
  if (params.status) query.set("status", params.status);
  return request<Ticket[]>(`/tickets?${query}`);
};

export const fetchRecent = (limit = 25) =>
  request<Ticket[]>(`/tickets/recent?limit=${limit}`);

export const fetchTicket = (id: string) => request<TicketDetail>(`/tickets/${id}`);

export const fetchIncidents = (limit = 25) =>
  request<Incident[]>(`/incidents?limit=${limit}`);

export const fetchIncident = (id: string) => request<Incident>(`/incidents/${id}`);

export const fetchAgents = () => request<Agent[]>("/agents");

export const respondToTicket = (id: string) =>
  request<TicketDetail>(`/tickets/${id}/respond`, { method: "POST" });

export const resolveTicket = (id: string) =>
  request<TicketDetail>(`/tickets/${id}/resolve`, { method: "POST" });

export const assignTicket = (id: string, agentId: string) =>
  request<TicketDetail>(`/tickets/${id}/assign?agentId=${agentId}`, { method: "POST" });

export const correctTicket = (
  id: string,
  body: { category?: string; priority?: number; reviewedBy?: string },
) =>
  request<TicketDetail>(`/tickets/${id}/correction`, {
    method: "POST",
    body: JSON.stringify(body),
  });

export const runSimulation = (scenario: "outage" | "mixed") =>
  request<SimulationResult>(`/simulator/run?scenario=${scenario}`, { method: "POST" });

export const seedAgents = () =>
  request<Agent[]>("/simulator/seed-agents", { method: "POST" });
