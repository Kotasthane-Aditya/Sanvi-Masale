import type { Metadata } from "next";
import type { ReactNode } from "react";
import "./globals.css";
import { AdminShell } from "@/components/AdminShell";
import { storeName } from "@/lib/brand";

export const metadata: Metadata = {
  title: `${storeName} Admin`,
  description: "Manage orders, products and stock.",
  icons: { icon: "/brand/icon.png" },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="min-h-screen antialiased">
        <AdminShell>{children}</AdminShell>
      </body>
    </html>
  );
}
