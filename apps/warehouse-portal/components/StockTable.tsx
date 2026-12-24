"use client";

import { useState } from "react";
import { StockEditor } from "./StockEditor";
import { button, ErrorNote, ghost, input, panel, Thumb, useData } from "./ui";
import { store, type StockRow } from "@/lib/store";

function Row({ row, busy, act, onEdit }: { row: StockRow; busy: boolean; act: (a: () => Promise<unknown>) => Promise<boolean>; onEdit: () => void }) {
  const [quantity, setQuantity] = useState("");

  return (
    <tr className="border-t border-stone-100">
      <td className="px-4 py-2">
        <div className="flex items-center gap-3">
          <Thumb url={row.imageUrl} />
          <span><b>{row.productName}</b><span className="block text-xs text-stone-500">{row.variantTitle} · {row.sku}</span></span>
        </div>
      </td>
      <td className="px-4 py-2">{row.onHand}</td>
      <td className="px-4 py-2 font-bold">{row.available}{row.lowStock && <span className="ml-2 whitespace-nowrap rounded-full bg-sun px-2 py-0.5 text-xs">⚠ Low</span>}</td>
      <td className="px-4 py-2">
        <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); void act(() => store.receiveStock(row.variantId, Number(quantity))).then((ok) => ok && setQuantity("")); }}>
          <input type="number" min="1" required value={quantity} onChange={(e) => setQuantity(e.target.value)} placeholder="Qty" aria-label={`Quantity received for ${row.sku}`} className={`${input} !w-20`} />
          <button disabled={busy} className={button}>Add stock</button>
          <button type="button" disabled={busy} onClick={onEdit} aria-label={`Edit stock of ${row.sku}`} className={`${ghost} whitespace-nowrap`}>✎ Edit</button>
        </form>
      </td>
    </tr>
  );
}

export function StockTable() {
  const { data, error, busy, act, reload } = useData(store.stock, 15000);
  const [editing, setEditing] = useState("");
  const [notice, setNotice] = useState("");
  const edited = data?.find((r) => r.variantId === editing);
  const [search, setSearch] = useState("");
  const [lowOnly, setLowOnly] = useState(false);
  const term = search.toLowerCase();
  const shown = data?.filter((r) => (!lowOnly || r.lowStock) && `${r.productName} ${r.sku}`.toLowerCase().includes(term)) ?? [];

  return (
    <>
      <ErrorNote error={error} />
      {notice && <p role="status" className="mb-4 rounded-lg bg-emerald-100 px-4 py-3 text-sm font-bold text-emerald-900">✓ {notice}</p>}
      <div className="mb-4 flex flex-wrap items-center gap-4">
        <input aria-label="Search stock" placeholder="Search product or SKU…" value={search} onChange={(e) => setSearch(e.target.value)} className={`${input} max-w-sm`} />
        <label className="flex items-center gap-2 text-sm font-semibold"><input type="checkbox" checked={lowOnly} onChange={(e) => setLowOnly(e.target.checked)} />Low stock only</label>
      </div>
      <div className={`${panel} overflow-x-auto !p-0`}>
        <table className="w-full text-left text-sm">
          <thead className="bg-stone-50 text-xs uppercase text-stone-500">
            <tr>{["Product", "In warehouse", "Available", "Add or edit"].map((h) => <th key={h} className="px-4 py-3">{h}</th>)}</tr>
          </thead>
          <tbody>{shown.map((row) => <Row key={row.variantId} row={row} busy={busy} act={act} onEdit={() => { setNotice(""); setEditing(row.variantId); }} />)}</tbody>
        </table>
        {data && shown.length === 0 && <p className="p-8 text-center text-sm text-stone-500">Nothing to show.</p>}
      </div>
      {edited && (
        <StockEditor key={edited.variantId} row={edited} onClose={() => { setEditing(""); void reload(); }}
          onSaved={(onHand) => { setEditing(""); setNotice(`${edited.productName} ${edited.variantTitle} saved: ${onHand} in the warehouse.`); void reload(); }} />
      )}
    </>
  );
}
