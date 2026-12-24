import type { Metadata } from "next";
import type { ReactNode } from "react";
import "./globals.css";
import { WarehouseShell } from "@/components/WarehouseShell";
import { asset, storeName } from "@/lib/brand";

export const metadata: Metadata = {
  title: `${storeName} Warehouse`,
  description: "Pick, pack and dispatch orders.",
  icons: { icon: asset("/brand/icon.png") },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="min-h-screen antialiased">
        <WarehouseShell>{children}</WarehouseShell>
      </body>
    </html>
  );
}
