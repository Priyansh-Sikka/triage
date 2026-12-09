import "./globals.css";
import type { Metadata } from "next";
import type { ReactNode } from "react";
import { Nav } from "@/components/ui/nav";

export const metadata: Metadata = {
  title: "Triage — multi-channel support triage",
  description:
    "Scores inbound customer messages by business impact, groups bursts into incidents, and escalates missed deadlines.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="min-h-screen bg-bg font-sans text-white antialiased">
        <Nav />
        {children}
      </body>
    </html>
  );
}
