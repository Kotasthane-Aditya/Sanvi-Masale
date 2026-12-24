"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Logo } from "./Logo";
import { clearSession, getStoredUser, SESSION_EVENT, type SessionUser } from "@/lib/session";

const links = [["/", "Orders"], ["/stock", "Stock"]];

/** Top bar layout that only renders its pages for signed-in warehouse staff. */
export function WarehouseShell({ children }: { children: ReactNode }) {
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
    <div className="min-h-screen">
      <header className="flex flex-wrap items-center gap-3 bg-brand-dark px-4 py-2 text-white print:hidden">
        <Logo className="h-14" />
        <span className="text-sm font-bold uppercase tracking-widest text-sun">Warehouse</span>
        <nav className="ml-4 flex flex-1 gap-1">
          {links.map(([href, label]) => (
            <Link key={href} href={href} aria-current={pathname === href ? "page" : undefined}
              className={`rounded-lg px-4 py-2 text-sm font-semibold ${pathname === href ? "bg-sun text-brand-dark" : "hover:bg-white/10"}`}>
              {label}
            </Link>
          ))}
        </nav>
        <button onClick={() => clearSession()} className="rounded-lg border border-white/30 px-3 py-2 text-sm font-semibold">Sign out</button>
      </header>
      <main className="mx-auto max-w-6xl p-4 md:p-6">{children}</main>
    </div>
  );
}
