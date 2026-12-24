"use client";

import { useState, type ReactNode } from "react";
import { ghost, input } from "../ui";

const QUICK_SIZES = [50, 100, 200, 250, 500, 1000];

/** Prices as typed. `stock` is only asked for a size that does not exist yet. */
export type PackValues = { mrp: string; price: string; stock?: string };
export type NewPackDraft = { grams: number; mrp: string; price: string; stock: string };

export const packError = (p: PackValues) =>
  Number(p.mrp) <= 0 || Number(p.price) <= 0 ? "Enter the MRP and selling price"
    : Number(p.price) > Number(p.mrp) ? "Selling price cannot be higher than MRP"
      : p.stock !== undefined && !/^\d+$/.test(p.stock) ? "Opening stock must be a whole number" : null;

export const toggleSize = (packs: NewPackDraft[], grams: number): NewPackDraft[] =>
  packs.some((p) => p.grams === grams)
    ? packs.filter((p) => p.grams !== grams)
    : [...packs, { grams, mrp: "", price: "", stock: "0" }].sort((a, b) => a.grams - b.grams);

/** Big tappable weights, plus a box for any other weight. `taken` sizes are not offered again. */
export function SizePicker({ selected, taken = [], onToggle }: { selected: number[]; taken?: number[]; onToggle: (grams: number) => void }) {
  const [custom, setCustom] = useState("");

  function addCustom() {
    const grams = Number(custom);
    if (Number.isInteger(grams) && grams > 0 && grams <= 99999 && !selected.includes(grams) && !taken.includes(grams)) onToggle(grams);
    setCustom("");
  }

  return (
    <div className="mt-2 flex flex-wrap items-center gap-2">
      {QUICK_SIZES.filter((grams) => !taken.includes(grams)).map((grams) => {
        const on = selected.includes(grams);
        return (
          <button key={grams} type="button" aria-pressed={on} onClick={() => onToggle(grams)}
            className={`rounded-2xl border-2 px-4 py-3 text-sm font-extrabold transition hover:-translate-y-0.5 ${on ? "border-brand bg-brand text-white" : "border-stone-200 bg-white"}`}>
            {on && "✓ "}{grams} g
          </button>
        );
      })}
      <span className="flex items-center gap-1">
        <input type="number" min={1} max={99999} value={custom} aria-label="Another size in grams" placeholder="Other g"
          onChange={(e) => setCustom(e.target.value)} onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); addCustom(); } }} className={`${input} !w-24`} />
        <button type="button" onClick={addCustom} disabled={!custom} className={`${ghost} !px-3`}>Add</button>
      </span>
    </div>
  );
}

export function PackCard({ title, grams, values, onChange, action }: {
  title: string; grams: number; values: PackValues; onChange: (key: keyof PackValues, value: string) => void; action?: ReactNode;
}) {
  const mrp = Number(values.mrp);
  const price = Number(values.price);
  const off = mrp > price && price > 0 ? Math.round(((mrp - price) / mrp) * 100) : 0;
  const fields = [["mrp", "MRP ₹"], ["price", "You sell at ₹"], ["stock", "Packs in stock"]] as const;
  const shown = fields.filter(([key]) => values[key] !== undefined);
  const problem = packError(values);

  return (
    <fieldset className="pop rounded-2xl border border-amber-200 bg-white p-4">
      <legend className="rounded-full bg-sun px-3 py-0.5 text-sm font-extrabold">{title}</legend>
      <div className={`grid gap-3 ${shown.length === 3 ? "grid-cols-3" : "grid-cols-2"}`}>
        {shown.map(([key, label]) => (
          <label key={key} className="text-xs font-bold">{label}
            <input type="number" min={0} step={key === "stock" ? 1 : "0.01"} value={values[key]} onChange={(e) => onChange(key, e.target.value)} className={`${input} mt-1`} />
          </label>
        ))}
      </div>
      <div className="mt-2 flex flex-wrap items-center justify-between gap-2 text-xs">
        <span className={problem && values.price !== "" ? "text-brand" : "text-stone-500"}>
          {problem ?? (grams > 0 ? `₹${((price / grams) * 100).toFixed(1)} per 100 g` : "")}
        </span>
        <span className="flex items-center gap-2">
          {off > 0 && <span className="rounded-full bg-emerald-100 px-2 py-0.5 font-bold text-emerald-800">{off}% off</span>}
          {action}
        </span>
      </div>
    </fieldset>
  );
}
