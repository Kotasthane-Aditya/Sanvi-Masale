"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { ProductArt } from "@/components/ProductArt";
import { SignInPrompt } from "@/components/SignInPrompt";
import { cartApi, type Cart } from "@/lib/cart";
import { getStoredAccessToken, money } from "@/lib/session";
import { useLiveCart } from "@/lib/use-live-cart";

export default function CartPage() {
  const [signedIn, setSignedIn] = useState<boolean | null>(null);
  const [cart, setCart] = useState<Cart | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const repriced = useLiveCart(setCart, cart, busy || !signedIn);

  async function run(operation: () => Promise<Cart>) {
    setBusy(true);
    setError(null);
    try { setCart(await operation()); }
    catch (caught) { setError((caught as Error).message); }
    finally { setBusy(false); }
  }

  useEffect(() => {
    const token = Boolean(getStoredAccessToken());
    setSignedIn(token);
    if (token) void run(cartApi.get);
  }, []);

  return (
    <main className="mx-auto w-full max-w-5xl px-4 py-8 sm:px-6">
      <h1 className="text-3xl font-extrabold text-brand">Your cart</h1>
      {signedIn === false && <SignInPrompt text="Sign in to see your cart." />}
      {error && <p role="alert" className="mt-4 rounded-lg bg-red-50 px-4 py-3 text-sm text-brand">{error}</p>}
      {repriced && <p role="status" className="mt-4 rounded-lg bg-amber-100 px-4 py-3 text-sm font-semibold">Prices have been updated. Your cart now shows today&apos;s prices.</p>}
      {signedIn && cart && (cart.items.length === 0 ? (
        <div className="mt-6 rounded-2xl border border-dashed border-stone-300 bg-white p-10 text-center">
          <p className="font-semibold">Your cart is empty.</p>
          <Link href="/catalog" className="mt-4 inline-block rounded-full bg-brand px-6 py-2.5 text-sm font-bold text-white">Shop masale</Link>
        </div>
      ) : (
        <div className="mt-6 grid gap-6 lg:grid-cols-[1.6fr_1fr]">
          <ul className="space-y-3">
            {cart.items.map((item) => (
              <li key={item.itemId} className="flex gap-4 rounded-2xl border border-amber-200 bg-white p-3">
                <ProductArt url={item.imageUrl} alt="" className="h-24 w-20 shrink-0 rounded-xl !p-2" />
                <div className="flex-1">
                  <p className="font-bold">{item.productName}</p>
                  <p className="text-sm text-stone-500">{item.variantTitle} · {money(item.unitPrice)}</p>
                  {!item.available && <p className="text-xs font-bold text-brand">Not available in this quantity.</p>}
                  <div className="mt-2 flex items-center gap-3">
                    <button aria-label="Decrease quantity" disabled={busy || item.quantity <= 1} onClick={() => void run(() => cartApi.update(item.itemId, item.quantity - 1))} className="h-8 w-8 rounded-full border border-stone-300 font-bold disabled:opacity-30">−</button>
                    <span className="w-6 text-center font-bold">{item.quantity}</span>
                    <button aria-label="Increase quantity" disabled={busy} onClick={() => void run(() => cartApi.update(item.itemId, item.quantity + 1))} className="h-8 w-8 rounded-full border border-stone-300 font-bold">+</button>
                    <button disabled={busy} onClick={() => void run(() => cartApi.remove(item.itemId))} className="ml-2 text-xs text-stone-500 underline">Remove</button>
                  </div>
                </div>
                <p className="font-bold">{money(item.lineTotal)}</p>
              </li>
            ))}
          </ul>
          <aside className="h-fit rounded-2xl border border-amber-200 bg-white p-5">
            <p className="flex justify-between text-lg font-bold"><span>Subtotal ({cart.itemCount} items)</span><span>{money(cart.subtotal)}</span></p>
            <p className="mt-1 text-xs text-stone-500">Delivery charge is added at checkout.</p>
            <Link href="/checkout" className="mt-5 block rounded-full bg-brand py-3 text-center font-bold text-white">Proceed to checkout</Link>
          </aside>
        </div>
      ))}
    </main>
  );
}
