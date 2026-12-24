"use client";

/* eslint-disable @next/next/no-img-element */
import { useState } from "react";
import { money } from "@/lib/session";

type Pack = { label: string; mrp: string; price: string };

/** The product card as the storefront draws it, filled in while the admin types. */
export function ShopPreview({ photo, name, marathiName, packs }: { photo: string | null; name: string; marathiName: string; packs: Pack[] }) {
  const [picked, setPicked] = useState<string | null>(null);
  const pack = packs.find((p) => p.label === picked) ?? packs[0];
  const price = Number(pack?.price || 0);
  const mrp = Number(pack?.mrp || 0);

  return (
    <article className="overflow-hidden rounded-2xl border border-amber-200 bg-white shadow-lg">
      <div className="flex aspect-square items-center justify-center bg-radial from-white via-cream to-amber-100 p-5">
        {photo ? <img key={photo} src={photo} alt="" className="pop h-full w-full object-contain drop-shadow-xl" />
          : <span className="text-sm text-stone-400">Your photo appears here</span>}
      </div>
      <div className="p-4">
        <p className="font-bold leading-snug">{name || "Product name"}</p>
        <p className="mb-3 min-h-5 text-sm text-stone-500">{marathiName}</p>
        <div className="flex min-h-7 flex-wrap gap-2">
          {packs.map((p) => (
            <button key={p.label} type="button" onClick={() => setPicked(p.label)}
              className={`rounded-full border px-3 py-1 text-xs font-semibold ${p.label === pack?.label ? "border-brand bg-brand text-white" : "border-stone-300"}`}>
              {p.label}
            </button>
          ))}
        </div>
        <div className="mt-3 flex min-h-7 flex-wrap items-baseline gap-2">
          <span className="text-xl font-bold">{price ? money(price) : "₹ —"}</span>
          {price > 0 && mrp > price && (
            <>
              <span className="text-sm text-stone-400 line-through">{money(mrp)}</span>
              <span className="text-xs font-bold text-emerald-700">{Math.round(((mrp - price) / mrp) * 100)}% off</span>
            </>
          )}
        </div>
        <span className="mt-3 block rounded-full bg-brand py-2.5 text-center text-sm font-bold text-white">Add to cart</span>
      </div>
    </article>
  );
}
