"use client";

import { useCallback, useEffect, useState } from "react";
import { AlertTriangle } from "lucide-react";
import { fetchMetrics, fetchRecent } from "@/lib/api";
import type { Metrics, RecentItem } from "@/lib/types";
import { StatCards } from "@/components/dashboard/stat-cards";
import { CategoryChart, OutcomesChart } from "@/components/dashboard/charts";
import { RecentTable } from "@/components/dashboard/recent-table";

const REFRESH_MS = 5000;

export default function DashboardPage() {
  const [metrics, setMetrics] = useState<Metrics | null>(null);
  const [recent, setRecent] = useState<RecentItem[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [updatedAt, setUpdatedAt] = useState<Date | null>(null);

  const load = useCallback(async () => {
    try {
      const [m, r] = await Promise.all([fetchMetrics(), fetchRecent(25)]);
      setMetrics(m);
      setRecent(r);
      setError(null);
      setUpdatedAt(new Date());
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to reach the pipeline API");
    }
  }, []);

  useEffect(() => {
    load();
    const id = setInterval(load, REFRESH_MS);
    return () => clearInterval(id);
  }, [load]);

  return (
    <main className="mx-auto max-w-7xl px-6 py-10">
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Triage</h1>
          <p className="mt-1 text-sm text-muted">
            AI ingestion &amp; action pipeline — live metrics
          </p>
        </div>
        <div className="flex items-center gap-2 text-xs text-muted">
          <span className="relative flex h-2 w-2">
            <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-75" />
            <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-400" />
          </span>
          {updatedAt ? `updated ${updatedAt.toLocaleTimeString()}` : "connecting…"}
        </div>
      </header>

      {error && (
        <div className="mt-6 flex items-center gap-2 rounded-lg border border-red-500/20 bg-red-500/10 px-4 py-3 text-sm text-red-300">
          <AlertTriangle className="h-4 w-4" />
          {error}
        </div>
      )}

      <section className="mt-8 space-y-6">
        {metrics ? (
          <>
            <StatCards metrics={metrics} />
            <div className="grid gap-6 lg:grid-cols-2">
              <CategoryChart metrics={metrics} />
              <OutcomesChart metrics={metrics} />
            </div>
            <RecentTable items={recent} />
          </>
        ) : (
          !error && <p className="text-sm text-muted">Loading metrics…</p>
        )}
      </section>
    </main>
  );
}
