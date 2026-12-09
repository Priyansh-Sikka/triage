import { AlertTriangle, Activity, Gauge, ShieldCheck, Siren, Target } from "lucide-react";
import type { ReactNode } from "react";
import { Card } from "@/components/ui/card";
import type { Metrics } from "@/lib/types";
import { pct } from "@/lib/utils";

function Stat({
  icon,
  label,
  value,
  hint,
  tone,
}: {
  icon: ReactNode;
  label: string;
  value: string;
  hint?: string;
  tone?: "danger" | "warn";
}) {
  const valueColour =
    tone === "danger" ? "text-red-400" : tone === "warn" ? "text-amber-400" : "text-white";
  return (
    <Card className="px-5 py-4">
      <div className="flex items-center justify-between">
        <span className="text-xs uppercase tracking-wider text-muted">{label}</span>
        <span className="text-muted">{icon}</span>
      </div>
      <div className={`mt-3 text-3xl font-semibold tabular-nums ${valueColour}`}>{value}</div>
      {hint && <div className="mt-1 text-xs text-muted">{hint}</div>}
    </Card>
  );
}

export function StatCards({ metrics }: { metrics: Metrics }) {
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
      <Stat
        icon={<Activity className="h-4 w-4" />}
        label="Tickets"
        value={metrics.totalTickets.toLocaleString()}
        hint={`${metrics.triaged.toLocaleString()} triaged`}
      />
      <Stat
        icon={<Siren className="h-4 w-4" />}
        label="Open incidents"
        value={metrics.openIncidents.toLocaleString()}
        tone={metrics.openIncidents > 0 ? "warn" : undefined}
        hint={`${metrics.totalIncidents.toLocaleString()} all time`}
      />
      <Stat
        icon={<AlertTriangle className="h-4 w-4" />}
        label="SLA breached"
        value={metrics.slaBreached.toLocaleString()}
        tone={metrics.slaBreached > 0 ? "danger" : undefined}
        hint={`${pct(metrics.slaBreachRate)} breach rate · ${metrics.slaWarned} warned`}
      />
      <Stat
        icon={<Target className="h-4 w-4" />}
        label="AI accuracy"
        value={pct(metrics.categoryAccuracy)}
        hint={
          metrics.reviewed === 0
            ? "no human reviews yet"
            : `category, over ${metrics.reviewed} review${metrics.reviewed === 1 ? "" : "s"}`
        }
      />
      <Stat
        icon={<Gauge className="h-4 w-4" />}
        label="Cache hit rate"
        value={pct(metrics.cacheHitRate)}
        hint={`${metrics.cacheHits.toLocaleString()} model calls avoided`}
      />
      <Stat
        icon={<ShieldCheck className="h-4 w-4" />}
        label="PII masked"
        value={metrics.piiMasked.toLocaleString()}
        hint="identifiers removed before the model saw them"
      />
    </div>
  );
}
