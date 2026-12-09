import { Activity, CheckCircle2, Database, Gauge } from "lucide-react";
import type { ReactNode } from "react";
import { Card } from "@/components/ui/card";
import type { Metrics } from "@/lib/types";
import { pct } from "@/lib/utils";

function Stat({
  icon,
  label,
  value,
  hint,
}: {
  icon: ReactNode;
  label: string;
  value: string;
  hint?: string;
}) {
  return (
    <Card className="px-5 py-4">
      <div className="flex items-center justify-between">
        <span className="text-xs uppercase tracking-wider text-muted">{label}</span>
        <span className="text-muted">{icon}</span>
      </div>
      <div className="mt-3 text-3xl font-semibold tabular-nums text-white">{value}</div>
      {hint && <div className="mt-1 text-xs text-muted">{hint}</div>}
    </Card>
  );
}

export function StatCards({ metrics }: { metrics: Metrics }) {
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <Stat
        icon={<Activity className="h-4 w-4" />}
        label="Ingested"
        value={metrics.totalIngested.toLocaleString()}
        hint={`${metrics.actioned.toLocaleString()} triggered actions`}
      />
      <Stat
        icon={<CheckCircle2 className="h-4 w-4" />}
        label="Analysis success"
        value={pct(metrics.analysisSuccessRate)}
        hint={`${metrics.failed.toLocaleString()} failed`}
      />
      <Stat
        icon={<Database className="h-4 w-4" />}
        label="Cache hit rate"
        value={pct(metrics.cacheHitRate)}
        hint={`${metrics.cacheHits.toLocaleString()} cached analyses`}
      />
      <Stat
        icon={<Gauge className="h-4 w-4" />}
        label="Avg urgency"
        value={metrics.averageUrgency.toFixed(1)}
        hint="across all analyses"
      />
    </div>
  );
}
