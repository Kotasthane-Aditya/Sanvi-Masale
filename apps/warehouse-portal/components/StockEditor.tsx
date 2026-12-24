"use client";

import { useEffect, useRef, useState } from "react";
import { button, ghost, input, Thumb } from "./ui";
import { store, type StockRow } from "@/lib/store";

type Mode = "set" | "add" | "remove";

const MODES: Array<{ id: Mode; label: string; field: string; example: string }> = [
  { id: "set", label: "Set exact", field: "Packs in the warehouse", example: "e.g. Monthly stock count" },
  { id: "add", label: "Add", field: "Packs to add", example: "e.g. New batch received" },
  { id: "remove", label: "Remove", field: "Packs to remove", example: "e.g. Damaged packs" },
];
const QUICK = [5, 10, 25, 50, 100];
const whole = (text: string) => /^\d+$/.test(text);

/** Changes one pack size's stock: add to it, take from it, or set it to a counted number. */
export function StockEditor({ row, onSaved, onClose }: { row: StockRow; onSaved: (onHand: number) => void; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const [mode, setMode] = useState<Mode>("set");
  // null = not typed yet, so "set exact" keeps showing the live count.
  const [typed, setTyped] = useState<string | null>(null);
  const [alertAt, setAlertAt] = useState(String(row.reorderLevel));
  const [note, setNote] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const dialog = ref.current;
    dialog?.showModal();
    // Start in the quantity box, ready to type over the number.
    dialog?.querySelector<HTMLInputElement>("#stock-quantity")?.focus();
    return () => dialog?.close();
  }, []);

  const value = typed ?? (mode === "set" ? String(row.onHand) : "");
  const amount = whole(value) ? Number(value) : 0;
  const after = mode === "set" ? (whole(value) ? amount : row.onHand) : mode === "add" ? row.onHand + amount : row.onHand - amount;
  const alertChanged = whole(alertAt) && Number(alertAt) !== row.reorderLevel;
  const changed = after !== row.onHand || alertChanged;
  const problem = value !== "" && !whole(value) ? "Use a whole number."
    : mode === "set" && value === "" ? "Enter the number of packs."
      : after < 0 ? `There are only ${row.onHand} in the warehouse.`
        : after < row.reserved ? `${row.reserved} reserved for open orders, so the stock cannot go below ${row.reserved}.`
        : (mode === "add" && amount > 100000) || after > 1000000 ? "That number is too large."
          : !whole(alertAt) || Number(alertAt) > 100000 ? "The low-stock level must be a whole number up to 100000." : null;
  const step = (by: number) => setTyped(String(Math.max(0, amount + by)));
  const current = MODES.find((m) => m.id === mode)!;

  async function save() {
    setError(null);
    setSaving(true);
    let added = false;
    try {
      const id = row.variantId;
      const why = note.trim() || undefined;
      const adding = mode === "add" && amount > 0;
      // Adding is applied on top of whatever is there. Other changes start from a fresh reading.
      const rows = adding ? await store.receiveStock(id, amount, why) : await store.stock();
      added = adding;
      const fresh = rows.find((r) => r.variantId === id);
      if (!fresh) throw new Error("This pack size no longer exists.");
      const onHand = mode === "set" && typed !== null ? amount : mode === "remove" ? fresh.onHand - amount : fresh.onHand;
      if (onHand !== fresh.onHand || alertChanged) await store.countStock(id, onHand, Number(alertAt), why);
      onSaved(onHand);
    } catch (caught) {
      // Never add the same packs twice: what is left to save is only the warning level.
      if (added) { setMode("set"); setTyped(null); }
      setError(added ? `The packs were added, but the warning level was not saved. ${(caught as Error).message}` : (caught as Error).message);
      setSaving(false);
    }
  }

  return (
    // A browser can close a dialog despite a cancelled Esc, so one closed behind React's back is reopened.
    <dialog ref={ref} aria-label={`Edit stock of ${row.productName} ${row.variantTitle}`}
      onCancel={(e) => { e.preventDefault(); if (!saving) onClose(); }}
      onClose={() => { if (ref.current && !ref.current.open) ref.current.showModal(); }}
      className="m-auto max-h-[92vh] w-[calc(100%-1.5rem)] max-w-md overflow-y-auto rounded-3xl bg-cream p-0 text-stone-900 shadow-2xl backdrop:bg-stone-900/60">
      <form onSubmit={(e) => { e.preventDefault(); if (changed && !problem && !saving) void save(); }}>
        <header className="flex items-center gap-3 bg-brand-dark px-5 py-4 text-white">
          <span className="flex rounded-xl bg-white p-1"><Thumb url={row.imageUrl} /></span>
          <span className="min-w-0 flex-1">
            <b className="block text-lg leading-tight">{row.productName}</b>
            <span className="block truncate text-xs text-white/80">{row.variantTitle} · {row.sku}</span>
          </span>
          <button type="button" onClick={onClose} disabled={saving} aria-label="Close" className="rounded-full bg-white/15 px-3 py-1 text-lg leading-none">×</button>
        </header>

        <div className="space-y-4 p-5">
          <div role="group" aria-label="What to do" className="grid grid-cols-3 gap-1 rounded-full bg-stone-200 p-1">
            {MODES.map((m) => (
              <button key={m.id} type="button" aria-pressed={mode === m.id} onClick={() => { setMode(m.id); setTyped(null); }}
                className={`rounded-full py-2 text-sm font-bold ${mode === m.id ? "bg-brand text-white shadow" : "text-stone-600"}`}>{m.label}</button>
            ))}
          </div>

          <div>
            <label htmlFor="stock-quantity" className="text-sm font-bold">{current.field}</label>
            <div className="mt-1 flex items-center gap-2">
              <button type="button" onClick={() => step(-1)} aria-label="One less" className={`${ghost} !px-5 !py-3 !text-xl`}>−</button>
              <input id="stock-quantity" inputMode="numeric" autoComplete="off" value={value} placeholder="0"
                onChange={(e) => setTyped(e.target.value.trim())} onFocus={(e) => e.target.select()}
                className={`${input} !py-2 text-center !text-3xl font-extrabold`} />
              <button type="button" onClick={() => step(1)} aria-label="One more" className={`${ghost} !px-5 !py-3 !text-xl`}>+</button>
            </div>
            <div className="mt-2 flex flex-wrap justify-center gap-2">
              {QUICK.map((n) => (
                <button key={n} type="button" onClick={() => (mode === "set" ? step(n) : setTyped(String(n)))}
                  className="rounded-full border border-stone-300 bg-white px-3 py-1 text-xs font-bold hover:border-brand">
                  {mode === "set" ? `+${n}` : n}
                </button>
              ))}
            </div>
          </div>

          <p aria-live="polite" className="flex items-center justify-center gap-3 rounded-2xl bg-white p-3 text-sm">
            <span className="text-stone-500">In warehouse</span>
            <b className="text-xl">{row.onHand}</b><span aria-hidden>→</span><b className="text-xl text-brand">{after < 0 ? "?" : after}</b>
            <span className="text-stone-500">· {Math.max(0, after - row.reserved)} available</span>
          </p>

          <div className="grid grid-cols-2 gap-3">
            <label className="text-xs font-bold">Warn me when this many are left
              <input inputMode="numeric" value={alertAt} onChange={(e) => setAlertAt(e.target.value.trim())} className={`${input} mt-1`} />
            </label>
            <label className="text-xs font-bold">Note <span className="font-normal text-stone-500">(optional)</span>
              <input maxLength={255} value={note} onChange={(e) => setNote(e.target.value)} placeholder={current.example} className={`${input} mt-1`} />
            </label>
          </div>

          {(problem || error) && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-brand">{problem ?? error}</p>}

          <div className="flex justify-between gap-3">
            <button type="button" className={ghost} disabled={saving} onClick={onClose}>Cancel</button>
            <button className={`${button} !px-6`} disabled={saving || !changed || problem !== null}>{saving ? "Saving…" : "Save"}</button>
          </div>
        </div>
      </form>
    </dialog>
  );
}
