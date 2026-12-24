"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Logo } from "./Logo";
import { clearSession, getStoredUser, SESSION_EVENT, type SessionUser } from "@/lib/session";

const links = [["/", "Dashboard"], ["/analytics", "Sales analysis"], ["/orders", "Orders"], ["/products", "Products"], ["/stock", "Stock"], ["/customers", "Customers"]];

/** Sidebar layout that only renders its pages for a signed-in administrator. */
export function AdminShell({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const [user, setUser] = useState<SessionUser | null>(null);
  const open = pathname === "/login" || pathname === "/health";

  useEffect(() => {
    if (open) return;
    const check = () => {
      const current = getStoredUser();
      setUser(current);
      if (!current) router.replace("/login");
    };
    check();
    window.addEventListener(SESSION_EVENT, check);
    return () => window.removeEventListener(SESSION_EVENT, check);
  }, [open, pathname, router]);

  if (open) return <>{children}</>;
  if (!user) return <p className="p-8 text-sm text-stone-500">Loading…</p>;

  return (
    <div className="min-h-screen md:flex">
      <aside className="flex flex-wrap items-center gap-2 bg-brand-dark p-3 text-white md:w-56 md:flex-col md:items-stretch md:p-4 print:hidden">
        <Link href="/" className="mr-2 flex justify-center md:mb-4"><Logo className="h-12 md:h-20" /></Link>
        <nav className="flex flex-1 flex-wrap gap-1 md:flex-col">
          {links.map(([href, label]) => (
            <Link key={href} href={href} aria-current={pathname === href ? "page" : undefined}
              className={`rounded-lg px-3 py-2 text-sm font-semibold ${pathname === href ? "bg-sun text-brand-dark" : "hover:bg-white/10"}`}>
              {label}
            </Link>
          ))}
        </nav>
        <button onClick={() => clearSession()} className="rounded-lg border border-white/30 px-3 py-2 text-sm font-semibold">Sign out</button>
      </aside>
      <main className="min-w-0 flex-1 p-4 md:p-8">{children}</main>
    </div>
  );
}
