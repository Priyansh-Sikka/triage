import "./globals.css";
import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "Triage — Dashboard",
  description: "AI ingestion & action pipeline — real-time triage metrics.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="min-h-screen bg-bg font-sans text-white antialiased">{children}</body>
    </html>
  );
}
