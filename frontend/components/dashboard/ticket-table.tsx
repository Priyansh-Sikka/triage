"use client";

import Link from "next/link";
import { Badge, priorityTone, slaTone } from "@/components/ui/badge";
import { Card, CardHeader } from "@/components/ui/card";
import type { Ticket } from "@/lib/types";
import { CHANNEL_LABEL, countdown, timeAgo, titleCase } from "@/lib/utils";

export function TicketTable({
  items,
  title,
  subtitle,
  action,
}: {
  items: Ticket[];
  title: string;
  subtitle?: string;
  action?: React.ReactNode;
}) {
  return (
    <Card>
      <CardHeader title={title} subtitle={subtitle} action={action} />
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-border text-left text-xs uppercase tracking-wider text-muted">
              <th className="px-5 py-3 font-medium">Priority</th>
              <th className="px-5 py-3 font-medium">Channel</th>
              <th className="px-5 py-3 font-medium">Summary</th>
              <th className="px-5 py-3 font-medium">Assignee</th>
              <th className="px-5 py-3 font-medium">Due in</th>
              <th className="px-5 py-3 font-medium">When</th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && (
              <tr>
                <td colSpan={6} className="px-5 py-10 text-center text-muted">
                  Nothing here yet — run the simulator or POST to{" "}
                  <code className="text-white">/api/v1/ingest</code>.
                </td>
              </tr>
            )}
            {items.map((item) => {
              const due = countdown(item.dueAt);
              const settled = item.firstResponseAt !== null || item.status === "RESOLVED";
              return (
                <tr
                  key={item.id}
                  className="border-b border-border/60 transition-colors last:border-0 hover:bg-white/[0.02]"
                >
                  <td className="px-5 py-3">
                    <Link href={`/tickets/${item.id}`} className="inline-flex items-center gap-2">
                      <Badge tone={priorityTone(item.priorityLabel)}>
                        {item.priorityLabel ?? "—"}
                      </Badge>
                      <span className="tabular-nums text-muted">{item.priority ?? "—"}/10</span>
                    </Link>
                  </td>
                  <td className="px-5 py-3 text-muted">
                    {CHANNEL_LABEL[item.channel] ?? item.channel}
                  </td>
                  <td className="max-w-md px-5 py-3">
                    <Link href={`/tickets/${item.id}`} className="hover:underline">
                      <span className="line-clamp-2 text-white/90">
                        {item.summary ?? item.subject ?? "—"}
                      </span>
                    </Link>
                    <div className="mt-1 flex flex-wrap items-center gap-2">
                      <span className="text-xs text-muted">{titleCase(item.category)}</span>
                      {item.incidentId && (
                        <Link href={`/incidents`}>
                          <Badge tone="sky">incident</Badge>
                        </Link>
                      )}
                      {item.needsReview && <Badge tone="amber">needs review</Badge>}
                      {item.piiMasked > 0 && (
                        <span className="text-xs text-muted">{item.piiMasked} masked</span>
                      )}
                    </div>
                  </td>
                  <td className="px-5 py-3 text-xs text-muted">{item.assignee ?? "unassigned"}</td>
                  <td className="px-5 py-3">
                    {settled ? (
                      <Badge tone={slaTone(item.slaState)}>{item.slaState.toLowerCase()}</Badge>
                    ) : (
                      <span
                        className={`tabular-nums ${due.overdue ? "font-medium text-red-400" : "text-muted"}`}
                      >
                        {due.label}
                      </span>
                    )}
                  </td>
                  <td className="px-5 py-3 text-xs text-muted">{timeAgo(item.createdAt)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
