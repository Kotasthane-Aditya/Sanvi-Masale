"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { cartApi } from "@/lib/cart";
import { packs, type Product } from "@/lib/catalog";
import { getStoredAccessToken, money } from "@/lib/session";

/** Pack size picker, price and add-to-cart, shared by the product card and product page. */
export function BuyBox({ product, large = false }: { product: Product; large?: boolean }) {
  const router = useRouter();
  const sizes = packs(product);
  const [variantId, setVariantId] = useState(sizes[0]?.id);
  const [quantity, setQuantity] = useState(1);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; ok: boolean } | null>(null);
  const variant = sizes.find((v) => v.id === variantId) ?? sizes[0];
  if (!variant) return null;
  const { mrp, sellingPrice, discountPercent } = variant.price;

  async function add() {
    if (!getStoredAccessToken()) { router.push("/account"); return; }
    setBusy(true);
    setMessage(null);
    try {
      await cartApi.add(variant.id, quantity);
      setMessage({ text: "Added to cart", ok: true });
    } catch (caught) {
      setMessage({ text: (caught as Error).message, ok: false });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <div className="flex flex-wrap gap-2" role="group" aria-label="Pack size">
        {sizes.map((size) => (
          <button key={size.id} onClick={() => { setVariantId(size.id); setMessage(null); }} aria-pressed={size.id === variant.id}
            className={`rounded-full border px-3 py-1 text-xs font-semibold ${size.id === variant.id ? "border-brand bg-brand text-white" : "border-stone-300 bg-white"}`}>
            {size.title}
          </button>
        ))}
      </div>
      <div className="mt-3 flex flex-wrap items-baseline gap-2">
        <span className={`font-bold ${large ? "text-4xl" : "text-xl"}`}>{money(sellingPrice)}</span>
        {Number(mrp) > Number(sellingPrice) && (
          <>
            <span className="text-sm text-stone-400 line-through">{money(mrp)}</span>
            <span className="text-xs font-bold text-emerald-700">{Math.round(Number(discountPercent))}% off</span>
          </>
        )}
      </div>
      {large && <p className="text-xs text-stone-500">Inclusive of all taxes</p>}
      <div className="mt-3 flex gap-2">
        {large && (
          <select aria-label="Quantity" value={quantity} onChange={(e) => setQuantity(Number(e.target.value))} className="rounded-full border border-stone-300 bg-white px-3">
            {[1, 2, 3, 4, 5, 6, 8, 10].map((n) => <option key={n}>{n}</option>)}
          </select>
        )}
        <button disabled={busy || !variant.inStock} onClick={() => void add()}
          className="flex-1 rounded-full bg-brand px-4 py-2.5 text-sm font-bold text-white transition hover:bg-brand-dark disabled:bg-stone-300">
          {!variant.inStock ? "Out of stock" : busy ? "Adding…" : "Add to cart"}
        </button>
      </div>
      <p aria-live="polite" className={`mt-2 min-h-4 text-xs ${message?.ok ? "text-emerald-700" : "text-brand"}`}>
        {message?.text} {message?.ok && <Link href="/cart" className="font-bold underline">View cart</Link>}
      </p>
    </div>
  );
}
