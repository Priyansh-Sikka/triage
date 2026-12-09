"use client";

import {
  Bar,
  BarChart,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import type { Metrics } from "@/lib/types";

const tooltipStyle = {
  background: "#121419",
  border: "1px solid #21242c",
  borderRadius: 8,
  fontSize: 12,
  color: "#e7e8ea",
};

export function CategoryChart({ metrics }: { metrics: Metrics }) {
  const data = metrics.categories.map((c) => ({
    category: c.category.replace(/_/g, " ").toLowerCase(),
    count: c.count,
  }));

  return (
    <Card>
      <CardHeader title="Category breakdown" subtitle="AI-classified items" />
      <CardBody>
        <ResponsiveContainer width="100%" height={240}>
          <BarChart data={data} layout="vertical" margin={{ left: 8, right: 16 }}>
            <XAxis type="number" stroke="#8b8f9a" fontSize={11} allowDecimals={false} />
            <YAxis
              type="category"
              dataKey="category"
              stroke="#8b8f9a"
              fontSize={11}
              width={110}
              tickLine={false}
            />
            <Tooltip contentStyle={tooltipStyle} cursor={{ fill: "#ffffff08" }} />
            <Bar dataKey="count" fill="#6366f1" radius={[0, 4, 4, 0]} barSize={16} />
          </BarChart>
        </ResponsiveContainer>
      </CardBody>
    </Card>
  );
}

const OUTCOME_COLORS = ["#6366f1", "#10b981", "#ef4444"];

export function OutcomesChart({ metrics }: { metrics: Metrics }) {
  const analyzedOnly = Math.max(metrics.analyzed - metrics.actioned, 0);
  const data = [
    { name: "Analyzed", value: analyzedOnly },
    { name: "Actioned", value: metrics.actioned },
    { name: "Failed", value: metrics.failed },
  ].filter((d) => d.value > 0);

  return (
    <Card>
      <CardHeader
        title="Pipeline outcomes"
        subtitle={`${metrics.actionsSucceeded} actions sent · ${metrics.actionsFailed} failed`}
      />
      <CardBody>
        <ResponsiveContainer width="100%" height={240}>
          <PieChart>
            <Pie
              data={data}
              dataKey="value"
              nameKey="name"
              innerRadius={56}
              outerRadius={92}
              paddingAngle={2}
              stroke="none"
            >
              {data.map((_, i) => (
                <Cell key={i} fill={OUTCOME_COLORS[i % OUTCOME_COLORS.length]} />
              ))}
            </Pie>
            <Tooltip contentStyle={tooltipStyle} />
          </PieChart>
        </ResponsiveContainer>
        <div className="mt-2 flex flex-wrap justify-center gap-4 text-xs text-muted">
          {data.map((d, i) => (
            <span key={d.name} className="flex items-center gap-1.5">
              <span
                className="inline-block h-2 w-2 rounded-full"
                style={{ background: OUTCOME_COLORS[i % OUTCOME_COLORS.length] }}
              />
              {d.name} · {d.value}
            </span>
          ))}
        </div>
      </CardBody>
    </Card>
  );
}
