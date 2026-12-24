"use client";

import { Bars } from "../charts";
import { Card, DataTable, Delta, type Column } from "./shared";
import { count, rupees, share, type PackRow, type ProductRow, type SalesReport } from "@/lib/analytics";

export function Products({ report }: { report: SalesReport }) {
  const { products, variants, packSizes, previous } = report;
  const total = products.reduce((sum, p) => sum + p.sales, 0);

  const categories = [...products.reduce((map, p) => {
    const row = map.get(p.category) ?? { name: p.category, sales: 0, units: 0, previousSales: 0 };
    row.sales += p.sales; row.units += p.units; row.previousSales += p.previousSales;
    return map.set(p.category, row);
  }, new Map<string, { name: string; sales: number; units: number; previousSales: number }>()).values()]
    .sort((a, b) => b.sales - a.sales);

  const moved = products.map((p) => ({ ...p, difference: p.sales - p.previousSales })).sort((a, b) => b.difference - a.difference);
  const gainers = moved.filter((p) => p.difference > 0).slice(0, 5);
  const fallers = moved.filter((p) => p.difference < 0).reverse().slice(0, 5);

  const columns: Array<Column<ProductRow>> = [
    { label: "Product", left: true, value: (p) => p.name, render: (p) => <b>{p.name}</b> },
    { label: "Category", left: true, value: (p) => p.category },
    { label: "Packs sold", value: (p) => p.units },
    { label: "Sales ₹", value: (p) => p.sales, render: (p) => rupees(p.sales) },
    { label: "Share %", value: (p) => Number(share(p.sales, total).toFixed(1)) },
    ...(previous ? [
      { label: "Before ₹", value: (p: ProductRow) => p.previousSales, render: (p: ProductRow) => rupees(p.previousSales) },
      { label: "Change", value: (p: ProductRow) => p.sales - p.previousSales, render: (p: ProductRow) => <Delta now={p.sales} before={p.previousSales} /> },
    ] : []),
  ];

  // Running out soonest first; packs with no recent sales have no estimate and go last.
  const stock = [...variants].sort((a, b) => (a.daysOfStockLeft ?? Infinity) - (b.daysOfStockLeft ?? Infinity));
  const stockColumns: Array<Column<PackRow>> = [
    { label: "Product", left: true, value: (v) => v.product },
    { label: "Pack", left: true, value: (v) => v.pack },
    { label: "Sold in period", value: (v) => v.units },
    { label: "Sales ₹", value: (v) => v.sales, render: (v) => rupees(v.sales) },
    { label: "In stock now", value: (v) => v.available },
    { label: "Sold in last 30 days", value: (v) => v.unitsLast30Days },
    {
      label: "Days of stock left", value: (v) => v.daysOfStockLeft,
      render: (v) => v.daysOfStockLeft === null ? "no recent sales"
        : v.daysOfStockLeft < 14 ? <span className="whitespace-nowrap rounded-full bg-sun px-2 py-0.5 text-xs font-bold">⚠ {v.daysOfStockLeft} · restock</span>
          : v.daysOfStockLeft,
    },
  ];

  const movers = (rows: typeof moved, empty: string) => rows.length === 0 ? <p className="py-4 text-sm text-stone-500">{empty}</p> : (
    <ul className="divide-y divide-stone-100 text-sm">
      {rows.map((p) => (
        <li key={p.productId} className="flex justify-between gap-3 py-2">
          <span>{p.name}</span>
          <span className="shrink-0 tabular-nums"><b>{p.difference > 0 ? "+" : "−"}{rupees(Math.abs(p.difference))}</b> <Delta now={p.sales} before={p.previousSales} /></span>
        </li>
      ))}
    </ul>
  );

  return (
    <div className="space-y-4">
      <div className="grid gap-4 xl:grid-cols-2">
        <Card title="Top 10 products by sales">
          <Bars rows={products.slice(0, 10).filter((p) => p.sales > 0).map((p) => ({ label: p.name, value: p.sales, text: rupees(p.sales), detail: `${count(p.units)} packs` }))} />
        </Card>
        <div className="space-y-4">
          <Card title="Categories">
            <Bars rows={categories.map((c) => ({ label: c.name, value: c.sales, text: rupees(c.sales), detail: `${share(c.sales, total).toFixed(0)}%` }))} />
          </Card>
          <Card title="Pack sizes">
            <Bars rows={packSizes.map((p) => ({ label: p.label, value: p.sales, text: rupees(p.sales), detail: `${count(p.count)} packs` }))} />
          </Card>
        </div>
      </div>

      {previous && (
        <div className="grid gap-4 xl:grid-cols-2">
          <Card title="Growing fastest" hint="Largest rise in sales against the comparison period.">{movers(gainers, "No product sold more than before.")}</Card>
          <Card title="Slowing down" hint="Largest fall in sales against the comparison period.">{movers(fallers, "No product sold less than before.")}</Card>
        </div>
      )}

      <Card title="All products" hint="Includes products that sold nothing. Click a heading to sort.">
        <DataTable rows={products} columns={columns} keyOf={(p) => p.productId} file={`products-${report.from}-to-${report.to}`} />
      </Card>

      <Card title="Stock outlook by pack" hint="Days left is today's stock at the selling rate of the last 30 days.">
        <DataTable rows={stock} columns={stockColumns} keyOf={(v) => v.variantId} file="stock-outlook" />
      </Card>
    </div>
  );
}
