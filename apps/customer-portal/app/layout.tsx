import type { Metadata } from "next";
import type { ReactNode } from "react";
import "./globals.css";
import { SiteHeader } from "@/components/SiteHeader";
import { SiteFooter } from "@/components/SiteFooter";
import { storeName } from "@/lib/brand";

export const metadata: Metadata = {
  title: `${storeName} | अस्सल महाराष्ट्रीयन मसाले`,
  description: "Authentic Maharashtrian masale and spice powders, direct from the maker.",
  icons: { icon: "/brand/icon.png" },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="flex min-h-screen flex-col antialiased">
        <SiteHeader />
        <div className="flex-1">{children}</div>
        <SiteFooter />
      </body>
    </html>
  );
}
