"use client";

import { useState } from "react";
import { Play } from "lucide-react";
import { runSimulation, seedAgents } from "@/lib/api";

/**
 * Replays sample traffic. Honest framing matters here: the messages are
 * fixtures, but everything downstream of them is the real pipeline.
 */
export function SimulatorButton({ onDone }: { onDone: () => void }) {
  const [busy, setBusy] = useState<string | null>(null);
  const [result, setResult] = useState<string | null>(null);

  async function run(scenario: "outage" | "mixed") {
    setBusy(scenario);
    setResult(null);
    try {
      await seedAgents();
      const res = await runSimulation(scenario);
      setResult(
        `${res.ticketsCreated} tickets · ${res.incidentsOpened} incident${
          res.incidentsOpened === 1 ? "" : "s"
        } · ${res.alertsFired} alert${res.alertsFired === 1 ? "" : "s"}`,
      );
      onDone();
    } catch (e) {
      setResult(e instanceof Error ? e.message : "Simulation failed");
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="flex items-center gap-3">
      {result && <span className="text-xs text-muted">{result}</span>}
      <button
        onClick={() => run("outage")}
        disabled={busy !== null}
        className="inline-flex items-center gap-1.5 rounded-lg border border-border bg-white/5 px-3 py-1.5 text-xs font-medium text-white transition-colors hover:bg-white/10 disabled:opacity-50"
      >
        <Play className="h-3 w-3" />
        {busy === "outage" ? "Running…" : "Simulate outage"}
      </button>
      <button
        onClick={() => run("mixed")}
        disabled={busy !== null}
        className="rounded-lg border border-border px-3 py-1.5 text-xs text-muted transition-colors hover:text-white disabled:opacity-50"
      >
        {busy === "mixed" ? "Running…" : "Ordinary day"}
      </button>
    </div>
  );
}
