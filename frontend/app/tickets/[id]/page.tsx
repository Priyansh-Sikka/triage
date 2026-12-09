"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { ArrowLeft, Check, ShieldCheck } from "lucide-react";
import {
  assignTicket,
  correctTicket,
  fetchAgents,
  fetchTicket,
  resolveTicket,
  respondToTicket,
} from "@/lib/api";
import { CATEGORIES, type Agent, type TicketDetail } from "@/lib/types";
import { Badge, priorityTone, slaTone, statusTone } from "@/components/ui/badge";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { CHANNEL_LABEL, countdown, timeAgo, titleCase } from "@/lib/utils";

export default function TicketPage() {
  const params = useParams<{ id: string }>();
  const id = params.id;

  const [detail, setDetail] = useState<TicketDetail | null>(null);
  const [agents, setAgents] = useState<Agent[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [category, setCategory] = useState<string>("");
  const [priority, setPriority] = useState<string>("");

  const load = useCallback(async () => {
    try {
      const [d, a] = await Promise.all([fetchTicket(id), fetchAgents()]);
      setDetail(d);
      setAgents(a);
      setCategory(d.humanCategory ?? d.ticket.category ?? "");
      setPriority(String(d.humanPriority ?? d.ticket.priority ?? ""));
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load this ticket");
    }
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  async function act(fn: () => Promise<TicketDetail>) {
    setBusy(true);
    try {
      setDetail(await fn());
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : "That did not work");
    } finally {
      setBusy(false);
    }
  }

  if (error && !detail) {
    return (
      <main className="mx-auto max-w-5xl px-6 py-8">
        <p className="text-sm text-red-300">{error}</p>
      </main>
    );
  }
  if (!detail) {
    return (
      <main className="mx-auto max-w-5xl px-6 py-8">
        <p className="text-sm text-muted">Loading…</p>
      </main>
    );
  }

  const t = detail.ticket;
  const due = countdown(t.dueAt);
  const settled = t.firstResponseAt !== null || t.status === "RESOLVED";
  const aiWasRight =
    detail.humanCategory !== null && detail.humanCategory === t.category;

  return (
    <main className="mx-auto max-w-5xl px-6 py-8">
      <Link href="/queue" className="inline-flex items-center gap-1.5 text-sm text-muted hover:text-white">
        <ArrowLeft className="h-3.5 w-3.5" />
        Back to queue
      </Link>

      <header className="mt-4 flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">
            {t.subject ?? titleCase(t.category)}
          </h1>
          <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-muted">
            <Badge tone={priorityTone(t.priorityLabel)}>
              {t.priorityLabel ?? "—"} · {t.priority ?? "—"}/10
            </Badge>
            <Badge tone={statusTone(t.status)}>{t.status.toLowerCase()}</Badge>
            <Badge tone={slaTone(t.slaState)}>{t.slaState.toLowerCase()}</Badge>
            <span>{CHANNEL_LABEL[t.channel] ?? t.channel}</span>
            <span>·</span>
            <span>{t.customerId ?? "unknown customer"}</span>
            <span>·</span>
            <span>{t.customerPlan.toLowerCase()} plan</span>
            <span>·</span>
            <span>{timeAgo(t.createdAt)}</span>
          </div>
        </div>
        <div className="text-right">
          <div className="text-xs uppercase tracking-wider text-muted">First response</div>
          <div
            className={`text-lg font-semibold tabular-nums ${
              settled ? "text-emerald-400" : due.overdue ? "text-red-400" : "text-white"
            }`}
          >
            {settled ? t.slaState.toLowerCase() : due.label}
          </div>
        </div>
      </header>

      {error && (
        <p className="mt-4 rounded-lg border border-red-500/20 bg-red-500/10 px-4 py-2 text-sm text-red-300">
          {error}
        </p>
      )}

      <div className="mt-6 grid gap-6 lg:grid-cols-[1.4fr_1fr]">
        <div className="space-y-6">
          <Card>
            <CardHeader
              title="The message"
              subtitle={
                t.piiMasked > 0
                  ? `${t.piiMasked} personal identifier${t.piiMasked === 1 ? "" : "s"} masked before storage`
                  : "no personal data detected"
              }
              action={t.piiMasked > 0 ? <ShieldCheck className="h-4 w-4 text-emerald-400" /> : undefined}
            />
            <CardBody>
              <p className="whitespace-pre-wrap text-sm leading-relaxed text-white/90">
                {detail.content}
              </p>
            </CardBody>
          </Card>

          <Card>
            <CardHeader
              title="Why this priority"
              subtitle="The model proposes; the business rules decide"
            />
            <CardBody className="space-y-3 text-sm">
              <div>
                <div className="text-xs uppercase tracking-wider text-muted">Rules applied</div>
                <p className="mt-1 text-white/90">{detail.priorityReason ?? "—"}</p>
              </div>
              <div>
                <div className="text-xs uppercase tracking-wider text-muted">
                  Model&apos;s reasoning ({detail.aiUrgencyScore ?? "—"}/10)
                </div>
                <p className="mt-1 text-white/80">{detail.aiReason || "—"}</p>
              </div>
              <div>
                <div className="text-xs uppercase tracking-wider text-muted">Summary</div>
                <p className="mt-1 text-white/80">{t.summary ?? "—"}</p>
              </div>
              <p className="pt-1 text-xs text-muted">
                {detail.model ?? "unknown model"}
                {detail.fromCache ? " · served from cache" : null}
                {detail.latencyMs ? ` · ${detail.latencyMs}ms` : null}
              </p>
            </CardBody>
          </Card>

          <Card>
            <CardHeader title="History" subtitle="Everything that happened to this ticket" />
            <CardBody>
              <ol className="space-y-3">
                {detail.history.map((event, i) => (
                  <li key={i} className="flex gap-3 text-sm">
                    <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-indigo-400" />
                    <div>
                      <span className="text-white/90">{titleCase(event.type)}</span>
                      <span className="ml-2 text-xs text-muted">
                        {event.actor} · {timeAgo(event.at)}
                      </span>
                      {event.detail && (
                        <p className="mt-0.5 text-xs text-muted">{event.detail}</p>
                      )}
                    </div>
                  </li>
                ))}
              </ol>
            </CardBody>
          </Card>
        </div>

        <div className="space-y-6">
          <Card>
            <CardHeader title="Actions" />
            <CardBody className="space-y-3">
              <button
                onClick={() => act(() => respondToTicket(id))}
                disabled={busy || settled}
                className="w-full rounded-lg bg-indigo-500 px-3 py-2 text-sm font-medium text-white transition-colors hover:bg-indigo-400 disabled:opacity-40"
              >
                Mark responded (stops the clock)
              </button>
              <button
                onClick={() => act(() => resolveTicket(id))}
                disabled={busy || t.status === "RESOLVED"}
                className="w-full rounded-lg border border-border px-3 py-2 text-sm text-white transition-colors hover:bg-white/5 disabled:opacity-40"
              >
                Resolve
              </button>
              <div>
                <label className="text-xs uppercase tracking-wider text-muted">Assignee</label>
                <select
                  value=""
                  onChange={(e) => e.target.value && act(() => assignTicket(id, e.target.value))}
                  disabled={busy}
                  className="mt-1 w-full rounded-lg border border-border bg-bg px-3 py-2 text-sm text-white"
                >
                  <option value="">{t.assignee ?? "unassigned"}</option>
                  {agents.map((agent) => (
                    <option key={agent.id} value={agent.id}>
                      {agent.name} — {agent.team}
                    </option>
                  ))}
                </select>
              </div>
            </CardBody>
          </Card>

          <Card>
            <CardHeader
              title="Correct the AI"
              subtitle="The only source of ground truth for the accuracy figure"
            />
            <CardBody className="space-y-3">
              <div>
                <label className="text-xs uppercase tracking-wider text-muted">Category</label>
                <select
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-border bg-bg px-3 py-2 text-sm text-white"
                >
                  {CATEGORIES.map((c) => (
                    <option key={c} value={c}>
                      {titleCase(c)}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="text-xs uppercase tracking-wider text-muted">
                  Priority (1–10)
                </label>
                <input
                  type="number"
                  min={1}
                  max={10}
                  value={priority}
                  onChange={(e) => setPriority(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-border bg-bg px-3 py-2 text-sm text-white"
                />
              </div>
              <button
                onClick={() =>
                  act(() =>
                    correctTicket(id, {
                      category: category || undefined,
                      priority: priority ? Number(priority) : undefined,
                      reviewedBy: "agent",
                    }),
                  )
                }
                disabled={busy}
                className="w-full rounded-lg border border-border px-3 py-2 text-sm text-white transition-colors hover:bg-white/5 disabled:opacity-40"
              >
                Save correction
              </button>
              {detail.reviewedAt && (
                <p className="flex items-center gap-1.5 text-xs text-muted">
                  <Check className="h-3 w-3 text-emerald-400" />
                  Reviewed by {detail.reviewedBy} · the AI was{" "}
                  {aiWasRight ? "right" : "wrong"} about the category
                </p>
              )}
            </CardBody>
          </Card>

          {t.incidentId && (
            <Card>
              <CardHeader title="Part of an incident" />
              <CardBody>
                <Link href="/incidents" className="text-sm text-indigo-300 hover:underline">
                  This message was grouped with others — see the incident →
                </Link>
              </CardBody>
            </Card>
          )}
        </div>
      </div>
    </main>
  );
}
