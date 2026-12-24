"use client";

import Link from "next/link";
import { ErrorNote, panel, Thumb, useData } from "@/components/ui";
import { money } from "@/lib/session";
import { statusLabel, store } from "@/lib/store";

/** Single-series horizontal bars: one hue, each value written beside its bar. */
function Bars({ rows, empty }: { rows: Array<{ label: string; value: number; detail?: string }>; empty: string }) {
  const max = Math.max(1, ...rows.map((r) => r.value));
  if (rows.every((r) => r.value === 0)) return <p className="mt-3 text-sm text-stone-500">{empty}</p>;
  return (
    <ul className="mt-4 space-y-3">
      {rows.map((row) => (
        <li key={row.label} title={`${row.label}: ${row.value}${row.detail ? ` · ${row.detail}` : ""}`}>
          <div className="flex justify-between gap-3 text-sm">
            <span>{row.label}</span>
            <span><b>{row.value}</b>{row.detail && <span className="text-stone-500"> · {row.detail}</span>}</span>
          </div>
          <div className="mt-1 h-2"><div className="h-2 rounded-r bg-brand" style={{ width: `${(row.value / max) * 100}%` }} /></div>
        </li>
      ))}
    </ul>
  );
}

export default function DashboardPage() {
  const { data, error } = useData(store.dashboard, 10000);

  const tiles = data ? [
    ["Order value", money(data.orderValue), "All orders except cancelled"],
    ["Cash collected", money(data.collected), "Delivered and paid"],
    ["Orders", String(data.totalOrders), `${data.ordersByStatus.PLACED ?? 0} waiting for you`],
    ["Customers", String(data.customers), "Registered accounts"],
    ["Products", String(data.activeProducts), "Visible in the shop"],
  ] : [];

  return (
    <>
      <div className="mb-5 flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-2xl font-extrabold text-brand">Dashboard</h1>
        <Link href="/analytics" className="rounded-full bg-brand px-4 py-2 text-sm font-bold text-white">Detailed sales analysis →</Link>
      </div>
      <ErrorNote error={error} />
      {data && (
        <>
          {(data.ordersByStatus.PLACED ?? 0) > 0 && (
            <Link href="/orders" className="mb-4 block rounded-xl bg-sun px-4 py-3 text-sm font-bold">
              {data.ordersByStatus.PLACED} new order(s) need confirmation →
            </Link>
          )}
          <dl className="grid grid-cols-2 gap-3 lg:grid-cols-5">
            {tiles.map(([label, value, hint]) => (
              <div key={label} className={panel}>
                <dt className="text-xs font-semibold uppercase tracking-wide text-stone-500">{label}</dt>
                <dd className="mt-1 text-2xl font-extrabold">{value}</dd>
                <dd className="text-xs text-stone-500">{hint}</dd>
              </div>
            ))}
          </dl>
          <div className="mt-5 grid gap-5 xl:grid-cols-2">
            <section className={panel}>
              <h2 className="font-bold">Orders by stage</h2>
              <Bars empty="No orders yet." rows={Object.keys(statusLabel).map((key) => ({ label: statusLabel[key], value: data.ordersByStatus[key] ?? 0 }))} />
            </section>
            <section className={panel}>
              <h2 className="font-bold">Top products (packs sold)</h2>
              <Bars empty="No sales yet." rows={data.topProducts.map((p) => ({ label: p.name, value: p.quantity, detail: money(p.sales) }))} />
            </section>
          </div>
          <section className={`mt-5 ${panel}`}>
            <h2 className="font-bold">Low stock</h2>
            {data.lowStock.length === 0 ? <p className="mt-3 text-sm text-stone-500">All pack sizes are above their reorder level.</p> : (
              <ul className="mt-3 grid gap-2 sm:grid-cols-2 xl:grid-cols-3">
                {data.lowStock.map((row) => (
                  <li key={row.variantId} className="flex items-center gap-3 rounded-xl border border-stone-200 p-2 text-sm">
                    <Thumb url={row.imageUrl} />
                    <span><b>{row.productName}</b><br />{row.variantTitle} · ⚠ {row.available === 0 ? "Out of stock" : `${row.available} left`}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </>
  );
}
