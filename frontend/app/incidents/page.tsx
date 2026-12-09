"use client";

import { useCallback, useEffect, useState } from "react";
import { AlertTriangle, Siren } from "lucide-react";
import { fetchIncident, fetchIncidents } from "@/lib/api";
import type { Incident } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { TicketTable } from "@/components/dashboard/ticket-table";
import { timeAgo, titleCase } from "@/lib/utils";

export default function IncidentsPage() {
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [selected, setSelected] = useState<Incident | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setIncidents(await fetchIncidents(25));
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Cannot reach the triage API");
    }
  }, []);

  useEffect(() => {
    load();
    const id = setInterval(load, 5000);
    return () => clearInterval(id);
  }, [load]);

  async function open(id: string) {
    try {
      setSelected(await fetchIncident(id));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load that incident");
    }
  }

  return (
    <main className="mx-auto max-w-7xl px-6 py-8">
      <header>
        <h1 className="text-2xl font-semibold tracking-tight">Incidents</h1>
        <p className="mt-1 text-sm text-muted">
          Bursts of related reports, grouped so on-call is paged once rather than once per message
        </p>
      </header>

      {error && (
        <div className="mt-6 flex items-center gap-2 rounded-lg border border-red-500/20 bg-red-500/10 px-4 py-3 text-sm text-red-300">
          <AlertTriangle className="h-4 w-4" />
          {error}
        </div>
      )}

      <section className="mt-6 grid gap-6 lg:grid-cols-[1fr_1.3fr]">
        <Card>
          <CardHeader title="All incidents" subtitle={`${incidents.length} recorded`} />
          <div className="divide-y divide-border">
            {incidents.length === 0 && (
              <p className="px-5 py-10 text-center text-sm text-muted">
                None yet. Run the outage simulation from the overview page.
              </p>
            )}
            {incidents.map((incident) => (
              <button
                key={incident.id}
                onClick={() => open(incident.id)}
                className={`block w-full px-5 py-4 text-left transition-colors hover:bg-white/[0.03] ${
                  selected?.id === incident.id ? "bg-white/[0.04]" : ""
                }`}
              >
                <div className="flex items-start justify-between gap-3">
                  <span className="line-clamp-2 text-sm text-white/90">{incident.title}</span>
                  <Badge tone={incident.status === "OPEN" ? "red" : "green"}>
                    {incident.status.toLowerCase()}
                  </Badge>
                </div>
                <div className="mt-2 flex flex-wrap items-center gap-3 text-xs text-muted">
                  <span className="inline-flex items-center gap-1">
                    <Siren className="h-3 w-3" />
                    {incident.ticketCount} reports
                  </span>
                  <span>{titleCase(incident.category)}</span>
                  <span>peak {incident.maxPriority}/10</span>
                  <span>{timeAgo(incident.lastSeenAt)}</span>
                  {incident.alerted && <Badge tone="amber">paged once</Badge>}
                </div>
              </button>
            ))}
          </div>
        </Card>

        <div>
          {selected ? (
            <div className="space-y-4">
              <Card>
                <CardHeader
                  title={selected.title}
                  subtitle={`Opened ${timeAgo(selected.openedAt)} · last report ${timeAgo(
                    selected.lastSeenAt,
                  )}`}
                />
                <CardBody className="text-sm text-muted">
                  <p>
                    {selected.ticketCount} related messages were folded into this incident. On-call
                    was paged{" "}
                    {selected.alerted ? "once, when it opened" : "not at all — below the threshold"}
                    , instead of once per message.
                  </p>
                </CardBody>
              </Card>
              <TicketTable
                items={selected.tickets}
                title="Messages in this incident"
                subtitle="Each would have been its own page without grouping"
              />
            </div>
          ) : (
            <Card>
              <CardBody>
                <p className="py-20 text-center text-sm text-muted">
                  Select an incident to see every message inside it.
                </p>
              </CardBody>
            </Card>
          )}
        </div>
      </section>
    </main>
  );
}
