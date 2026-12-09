import type { ReactNode } from "react";
import { cn } from "@/lib/utils";

const tones: Record<string, string> = {
  neutral: "bg-white/5 text-muted border-border",
  green: "bg-emerald-500/10 text-emerald-400 border-emerald-500/20",
  amber: "bg-amber-500/10 text-amber-400 border-amber-500/20",
  red: "bg-red-500/10 text-red-400 border-red-500/20",
  indigo: "bg-indigo-500/10 text-indigo-300 border-indigo-500/20",
  sky: "bg-sky-500/10 text-sky-300 border-sky-500/20",
};

export function Badge({
  children,
  tone = "neutral",
  className,
}: {
  children: ReactNode;
  tone?: keyof typeof tones | string;
  className?: string;
}) {
  return (
    <span
      className={cn(
        "inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium",
        tones[tone] ?? tones.neutral,
        className,
      )}
    >
      {children}
    </span>
  );
}

/** P1 is red through to P4 neutral — the queue should be readable at a glance. */
export function priorityTone(label: string | null): string {
  switch (label) {
    case "P1":
      return "red";
    case "P2":
      return "amber";
    case "P3":
      return "indigo";
    default:
      return "neutral";
  }
}

export function slaTone(state: string): string {
  switch (state) {
    case "BREACHED":
      return "red";
    case "WARNED":
      return "amber";
    case "MET":
      return "green";
    default:
      return "neutral";
  }
}

export function statusTone(status: string): string {
  switch (status) {
    case "FAILED":
      return "red";
    case "ACTIONED":
      return "amber";
    case "RESOLVED":
      return "green";
    case "ANALYZED":
      return "indigo";
    default:
      return "neutral";
  }
}
