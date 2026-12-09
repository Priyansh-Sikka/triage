export type CategorySlice = { category: string; count: number };
export type ChannelSlice = { channel: string; count: number };

export type Metrics = {
  totalTickets: number;
  triaged: number;
  alerted: number;
  failed: number;
  triageSuccessRate: number;
  cacheHits: number;
  cacheHitRate: number;
  averagePriority: number;
  openIncidents: number;
  totalIncidents: number;
  slaBreached: number;
  slaWarned: number;
  slaMet: number;
  slaBreachRate: number;
  reviewed: number;
  /** null until a human has reviewed something — unmeasured is not 100%. */
  categoryAccuracy: number | null;
  priorityAccuracy: number | null;
  alertsSent: number;
  piiMasked: number;
  categories: CategorySlice[];
  channels: ChannelSlice[];
};

export type TicketStatus = "RECEIVED" | "ANALYZED" | "ACTIONED" | "RESOLVED" | "FAILED";
export type SlaState = "PENDING" | "WARNED" | "BREACHED" | "MET";
export type Channel = "EMAIL" | "WHATSAPP" | "CHAT_HANDOFF" | "VOICE" | "API" | "SIMULATOR";

export type Ticket = {
  id: string;
  channel: Channel;
  status: TicketStatus;
  slaState: SlaState;
  priority: number | null;
  priorityLabel: "P1" | "P2" | "P3" | "P4" | null;
  category: string | null;
  summary: string | null;
  subject: string | null;
  customerId: string | null;
  customerPlan: string;
  incidentId: string | null;
  assignee: string | null;
  createdAt: string;
  dueAt: string | null;
  firstResponseAt: string | null;
  needsReview: boolean;
  reviewed: boolean;
  piiMasked: number;
};

export type TicketEvent = {
  type: string;
  actor: string;
  detail: string | null;
  at: string;
};

export type TicketDetail = {
  ticket: Ticket;
  content: string;
  priorityReason: string | null;
  aiUrgencyScore: number | null;
  aiReason: string | null;
  model: string | null;
  fromCache: boolean | null;
  latencyMs: number | null;
  humanCategory: string | null;
  humanPriority: number | null;
  reviewedAt: string | null;
  reviewedBy: string | null;
  history: TicketEvent[];
};

export type Incident = {
  id: string;
  title: string;
  category: string;
  status: "OPEN" | "RESOLVED";
  ticketCount: number;
  maxPriority: number;
  alerted: boolean;
  openedAt: string;
  lastSeenAt: string;
  resolvedAt: string | null;
  tickets: Ticket[];
};

export type Agent = {
  id: string;
  name: string;
  email: string;
  team: string;
  role: string;
  active: boolean;
};

export type SimulationResult = {
  scenario: string;
  sent: number;
  ticketsCreated: number;
  incidentsOpened: number;
  alertsFired: number;
};

export const CATEGORIES = [
  "SALES_LEAD",
  "SUPPORT_REQUEST",
  "BUG_REPORT",
  "BILLING",
  "FEEDBACK",
  "SPAM",
  "OTHER",
] as const;
