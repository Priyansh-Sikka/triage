"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { cn } from "@/lib/utils";

const LINKS = [
  { href: "/", label: "Overview" },
  { href: "/queue", label: "Queue" },
  { href: "/incidents", label: "Incidents" },
];

export function Nav() {
  const pathname = usePathname();
  return (
    <nav className="border-b border-border bg-panel/50">
      <div className="mx-auto flex max-w-7xl items-center gap-1 px-6">
        <Link href="/" className="mr-6 py-4 text-sm font-semibold tracking-tight text-white">
          Triage
        </Link>
        {LINKS.map((link) => {
          const active = link.href === "/" ? pathname === "/" : pathname.startsWith(link.href);
          return (
            <Link
              key={link.href}
              href={link.href}
              className={cn(
                "border-b-2 px-3 py-4 text-sm transition-colors",
                active
                  ? "border-indigo-400 text-white"
                  : "border-transparent text-muted hover:text-white",
              )}
            >
              {link.label}
            </Link>
          );
        })}
      </div>
    </nav>
  );
}
