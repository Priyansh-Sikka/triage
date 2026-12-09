"use client";

import { useCallback, useEffect, useState } from "react";
import { AlertTriangle } from "lucide-react";
import { fetchQueue } from "@/lib/api";
import type { Ticket } from "@/lib/types";
import { TicketTable } from "@/components/dashboard/ticket-table";
import { cn } from "@/lib/utils";

const REFRESH_MS = 3000;

const CHANNELS = ["EMAIL", "WHATSAPP", "CHAT_HANDOFF", "VOICE", "API", "SIMULATOR"];
const PRIORITIES = ["P1", "P2", "P3", "P4"];
const STATUSES = ["RECEIVED", "ANALYZED", "ACTIONED", "RESOLVED", "FAILED"];

function Filter({
  label,
  options,
  value,
  onChange,
}: {
  label: string;
  options: string[];
  value: string | null;
  onChange: (next: string | null) => void;
}) {
  return (
    <div className="flex items-center gap-1.5">
      <span className="text-xs uppercase tracking-wider text-muted">{label}</span>
      <div className="flex flex-wrap gap-1">
        <button
          onClick={() => onChange(null)}
          className={cn(
            "rounded-md border px-2 py-1 text-xs transition-colors",
            value === null
              ? "border-indigo-500/40 bg-indigo-500/10 text-indigo-200"
              : "border-border text-muted hover:text-white",
          )}
        >
          all
        </button>
        {options.map((option) => (
          <button
            key={option}
            onClick={() => onChange(option === value ? null : option)}
            className={cn(
              "rounded-md border px-2 py-1 text-xs transition-colors",
              value === option
                ? "border-indigo-500/40 bg-indigo-500/10 text-indigo-200"
                : "border-border text-muted hover:text-white",
            )}
          >
            {option.replace(/_/g, " ").toLowerCase()}
          </button>
        ))}
      </div>
    </div>
  );
}

export default function QueuePage() {
  const [tickets, setTickets] = useState<Ticket[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [channel, setChannel] = useState<string | null>(null);
  const [priority, setPriority] = useState<string | null>(null);
  const [status, setStatus] = useState<string | null>(null);
  const [tick, setTick] = useState(0);

  const load = useCallback(async () => {
    try {
      setTickets(
        await fetchQueue({
          limit: 100,
          channel: channel ?? undefined,
          priority: priority ?? undefined,
          status: status ?? undefined,
        }),
      );
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Cannot reach the triage API");
    }
  }, [channel, priority, status]);

  useEffect(() => {
    load();
    const id = setInterval(() => {
      load();
      // Re-render so the countdowns tick even between fetches.
      setTick((t) => t + 1);
    }, REFRESH_MS);
    return () => clearInterval(id);
  }, [load]);

  const breached = tickets.filter((t) => t.slaState === "BREACHED").length;

  return (
    <main className="mx-auto max-w-7xl px-6 py-8">
      <header>
        <h1 className="text-2xl font-semibold tracking-tight">Queue</h1>
        <p className="mt-1 text-sm text-muted">
          Highest priority first, with the time left to respond
          {breached > 0 && (
            <span className="ml-2 text-red-400">· {breached} past deadline</span>
          )}
        </p>
      </header>

      <div className="mt-6 flex flex-wrap gap-x-8 gap-y-3 rounded-xl border border-border bg-panel px-5 py-4">
        <Filter label="Channel" options={CHANNELS} value={channel} onChange={setChannel} />
        <Filter label="Priority" options={PRIORITIES} value={priority} onChange={setPriority} />
        <Filter label="Status" options={STATUSES} value={status} onChange={setStatus} />
      </div>

      {error && (
        <div className="mt-6 flex items-center gap-2 rounded-lg border border-red-500/20 bg-red-500/10 px-4 py-3 text-sm text-red-300">
          <AlertTriangle className="h-4 w-4" />
          {error}
        </div>
      )}

      <section className="mt-6" key={tick}>
        <TicketTable
          items={tickets}
          title={`${tickets.length} ticket${tickets.length === 1 ? "" : "s"}`}
          subtitle="Deadlines count down live; red means the SLA is already missed"
        />
      </section>
    </main>
  );
}
