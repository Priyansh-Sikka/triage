import { Card, CardHeader } from "@/components/ui/card";
import { Badge, urgencyTone } from "@/components/ui/badge";
import type { IngestionStatus, RecentItem } from "@/lib/types";
import { timeAgo } from "@/lib/utils";

const statusTone: Record<IngestionStatus, string> = {
  RECEIVED: "neutral",
  ANALYZED: "indigo",
  ACTIONED: "green",
  FAILED: "red",
};

export function RecentTable({ items }: { items: RecentItem[] }) {
  return (
    <Card>
      <CardHeader title="Live feed" subtitle="Most recent items through the pipeline" />
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-border text-left text-xs uppercase tracking-wider text-muted">
              <th className="px-5 py-3 font-medium">Urgency</th>
              <th className="px-5 py-3 font-medium">Category</th>
              <th className="px-5 py-3 font-medium">Summary</th>
              <th className="px-5 py-3 font-medium">Status</th>
              <th className="px-5 py-3 font-medium">When</th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && (
              <tr>
                <td colSpan={5} className="px-5 py-10 text-center text-muted">
                  No items yet — POST to <code className="text-white">/api/v1/ingest</code>.
                </td>
              </tr>
            )}
            {items.map((item) => (
              <tr key={item.id} className="border-b border-border/60 last:border-0">
                <td className="px-5 py-3">
                  {item.urgencyScore != null ? (
                    <Badge tone={urgencyTone(item.urgencyScore)}>{item.urgencyScore}/10</Badge>
                  ) : (
                    <span className="text-muted">—</span>
                  )}
                </td>
                <td className="px-5 py-3 text-muted">
                  {item.category ? item.category.replace(/_/g, " ").toLowerCase() : "—"}
                </td>
                <td className="max-w-md px-5 py-3 text-white/90">
                  <span className="line-clamp-1">{item.summary ?? "—"}</span>
                </td>
                <td className="px-5 py-3">
                  <Badge tone={statusTone[item.status]}>{item.status.toLowerCase()}</Badge>
                  {item.fromCache && (
                    <Badge tone="neutral" className="ml-1.5">
                      cached
                    </Badge>
                  )}
                </td>
                <td className="whitespace-nowrap px-5 py-3 text-muted">{timeAgo(item.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
