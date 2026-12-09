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
import { CHANNEL_LABEL, titleCase } from "@/lib/utils";

const tooltipStyle = {
  background: "#121419",
  border: "1px solid #21242c",
  borderRadius: 8,
  fontSize: 12,
  color: "#e7e8ea",
};

export function CategoryChart({ metrics }: { metrics: Metrics }) {
  const data = metrics.categories.map((c) => ({
    category: titleCase(c.category),
    count: c.count,
  }));

  return (
    <Card>
      <CardHeader title="Category breakdown" subtitle="As classified by the model" />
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

const CHANNEL_COLOURS = ["#6366f1", "#10b981", "#f59e0b", "#ef4444", "#38bdf8", "#a78bfa"];

export function ChannelChart({ metrics }: { metrics: Metrics }) {
  const data = metrics.channels.map((c) => ({
    name: CHANNEL_LABEL[c.channel] ?? titleCase(c.channel),
    value: c.count,
  }));

  return (
    <Card>
      <CardHeader
        title="Where tickets came from"
        subtitle="One queue, however the customer got in touch"
      />
      <CardBody>
        {data.length === 0 ? (
          <p className="py-16 text-center text-sm text-muted">No tickets yet.</p>
        ) : (
          <>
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
                    <Cell key={i} fill={CHANNEL_COLOURS[i % CHANNEL_COLOURS.length]} />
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
                    style={{ background: CHANNEL_COLOURS[i % CHANNEL_COLOURS.length] }}
                  />
                  {d.name} · {d.value}
                </span>
              ))}
            </div>
          </>
        )}
      </CardBody>
    </Card>
  );
}
