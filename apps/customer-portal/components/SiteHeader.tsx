"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { Logo } from "./Logo";
import { CART_EVENT, cartApi } from "@/lib/cart";
import { getStoredUser, SESSION_EVENT, type SessionUser } from "@/lib/session";

export function SiteHeader() {
  const pathname = usePathname();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [count, setCount] = useState(0);

  useEffect(() => {
    const refresh = () => {
      const current = getStoredUser();
      setUser(current);
      if (current) cartApi.get().catch(() => setCount(0));
      else setCount(0);
    };
    const onCart = (event: Event) => setCount((event as CustomEvent<number>).detail);
    refresh();
    window.addEventListener(SESSION_EVENT, refresh);
    window.addEventListener(CART_EVENT, onCart);
    return () => {
      window.removeEventListener(SESSION_EVENT, refresh);
      window.removeEventListener(CART_EVENT, onCart);
    };
  }, []);

  const link = (href: string, label: string) => (
    <Link href={href} className={`whitespace-nowrap border-b-2 py-1 ${pathname === href ? "border-sun" : "border-transparent hover:border-sun/60"}`}>
      {label}
    </Link>
  );

  return (
    <header className="sticky top-0 z-30 bg-brand text-white shadow-md print:hidden">
      <div className="mx-auto flex w-full max-w-6xl flex-wrap items-center justify-between gap-x-4 gap-y-1 px-4 py-2 sm:px-6">
        <Link href="/" aria-label="Home"><Logo className="h-14 sm:h-16" /></Link>
        <nav className="order-3 flex w-full items-center justify-center gap-6 text-sm font-semibold sm:order-none sm:w-auto">
          {link("/", "Home")}
          {link("/catalog", "All Masale")}
          {link("/orders", "My Orders")}
          {link("/account", user ? user.firstName || "Account" : "Sign in")}
        </nav>
        <Link href="/cart" className="flex items-center gap-2 rounded-full bg-sun px-4 py-2 text-sm font-bold text-brand-dark">
          Cart
          <span data-testid="cart-count" className="flex h-6 min-w-6 items-center justify-center rounded-full bg-brand px-1 text-xs text-white">{count}</span>
        </Link>
      </div>
    </header>
  );
}
