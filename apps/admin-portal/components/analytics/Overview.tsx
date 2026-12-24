"use client";

import { BRAND, CATEGORY_COLORS, MUTED, TimeChart, type Series } from "../charts";
import { Card, DataTable, Delta, Tile, type Column } from "./shared";
import { bucketLabel, change, compactMoney, count, rupees, share, type Point, type SalesReport } from "@/lib/analytics";

/** Plain-language observations worked out from the figures on this page. */
function highlights(report: SalesReport) {
  const { summary, previous, series, products, cities, weekdayHour, granularity } = report;
  if (summary.orders === 0) return ["No orders were placed in this period."];
  const notes: string[] = [];
  const moved = previous ? change(summary.sales, previous.sales) : null;
  if (moved !== null) {
    notes.push(`Sales are ${moved >= 0 ? "up" : "down"} ${Math.abs(moved).toFixed(1)}% on the comparison period (${rupees(summary.sales)} against ${rupees(previous!.sales)}).`);
  }
  if (series.length > 1) {
    const best = series.reduce((a, b) => (b.sales > a.sales ? b : a));
    notes.push(`Best ${granularity.toLowerCase()}: ${bucketLabel(best.start, granularity)} with ${rupees(best.sales)} from ${count(best.orders)} orders.`);
  }
  const top = products[0];
  if (top && top.sales > 0) {
    const total = products.reduce((sum, p) => sum + p.sales, 0);
    notes.push(`${top.name} is the top product: ${share(top.sales, total).toFixed(1)}% of product sales.`);
  }
  if (cities[0]) notes.push(`${cities[0].city} brings the most sales (${share(cities[0].sales, summary.sales).toFixed(0)}%).`);
  const days = [0, 0, 0, 0, 0, 0, 0];
  weekdayHour.forEach((c) => (days[c.weekday - 1] += c.orders));
  if (series.length >= 7 || granularity !== "DAY") {
    const names = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"];
    notes.push(`${names[days.indexOf(Math.max(...days))]} has the most orders of any weekday.`);
  }
  const silent = products.filter((p) => p.units === 0).length;
  if (silent) notes.push(`${silent} product(s) sold nothing in this period.`);
  return notes;
}

export function Overview({ report }: { report: SalesReport }) {
  const { summary: s, previous: p, series, previousSeries, granularity } = report;
  const labels = series.map((point) => bucketLabel(point.start, granularity));
  const partial = series.map((point) => point.partial);
  const against = (pick: (point: Point) => number): Series[] => [
    { name: "This period", color: BRAND, values: series.map(pick) },
    ...(p ? [{ name: "Comparison", color: MUTED, values: series.map((_, i) => (previousSeries[i] ? pick(previousSeries[i]) : 0)) }] : []),
  ];

  // Five categories keep their own colour; any further ones are folded into "Other".
  const totals = new Map<string, number>();
  series.forEach((point) => Object.entries(point.categories).forEach(([name, value]) => totals.set(name, (totals.get(name) ?? 0) + value)));
  const names = [...totals.keys()].sort();
  const named = names.length > 5 ? names.slice(0, 5) : names;
  const categorySeries: Series[] = named.map((name, i) => ({ name, color: CATEGORY_COLORS[i], values: series.map((point) => point.categories[name] ?? 0) }));
  if (names.length > 5) {
    categorySeries.push({ name: "Other", color: MUTED, values: series.map((point) => names.slice(5).reduce((sum, n) => sum + (point.categories[n] ?? 0), 0)) });
  }

  const aov = (point: Point) => (point.orders ? point.sales / point.orders : 0);
  type Row = Point & { growth: number | null };
  const rows: Row[] = series.map((point, i) => ({ ...point, growth: i === 0 || point.partial ? null : change(point.sales, series[i - 1].sales) }));
  const columns: Array<Column<Row>> = [
    { label: "Period", left: true, value: (r) => r.start, render: (r) => <>{bucketLabel(r.start, granularity)}{r.partial && <span className="text-xs text-stone-500"> (incomplete)</span>}</> },
    { label: "Sales ₹", value: (r) => r.sales, render: (r) => rupees(r.sales) },
    { label: "Change %", value: (r) => (r.growth === null ? null : Number(r.growth.toFixed(1))), render: (r) => (r.growth === null ? "—" : `${r.growth >= 0 ? "▲" : "▼"} ${Math.abs(r.growth).toFixed(1)}`) },
    { label: "Orders", value: (r) => r.orders },
    { label: "Packs", value: (r) => r.units },
    { label: "Avg order ₹", value: (r) => Math.round(aov(r)), render: (r) => rupees(aov(r)) },
    { label: "Customers", value: (r) => r.customers },
    { label: "New", value: (r) => r.newCustomers },
    { label: "Cancelled", value: (r) => r.cancelledOrders },
    { label: "Collected ₹", value: (r) => r.collected, render: (r) => rupees(r.collected) },
  ];

  const cancelRate = share(s.cancelledOrders, s.orders + s.cancelledOrders);
  const money: Array<[string, number, number | undefined, string]> = [
    ["Sales (all orders not cancelled)", s.sales, p?.sales, ""],
    ["of which delivery charges", s.deliveryFees, p?.deliveryFees, ""],
    ["of which GST included in prices", s.gst, p?.gst, ""],
    ["Discount given below MRP", s.discount, p?.discount, ""],
    ["Cash collected", s.collected, p?.collected, ""],
    ["Still to collect", s.pending, p?.pending, ""],
    ["Value of cancelled orders", s.cancelledValue, p?.cancelledValue, "bad"],
  ];

  return (
    <div className="space-y-4">
      <Card title="Highlights">
        <ul className="grid gap-x-6 gap-y-1 text-sm md:grid-cols-2">{highlights(report).map((note) => <li key={note}>• {note}</li>)}</ul>
      </Card>

      <dl className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Tile label="Sales" value={rupees(s.sales)} now={s.sales} before={p?.sales} />
        <Tile label="Orders" value={count(s.orders)} now={s.orders} before={p?.orders} />
        <Tile label="Average order value" value={rupees(s.averageOrderValue)} now={s.averageOrderValue} before={p?.averageOrderValue} />
        <Tile label="Packs sold" value={count(s.units)} now={s.units} before={p?.units} hint={s.orders ? `${(s.units / s.orders).toFixed(1)} per order` : ""} />
        <Tile label="Customers" value={count(s.customers)} now={s.customers} before={p?.customers} />
        <Tile label="Cancelled orders" value={count(s.cancelledOrders)} now={s.cancelledOrders} before={p?.cancelledOrders} upIsGood={false} hint={`${cancelRate.toFixed(1)}% rate`} />
        <Tile label="Cash collected" value={rupees(s.collected)} now={s.collected} before={p?.collected} />
        <Tile label="Average time to deliver" value={s.hoursToDeliver === null ? "—" : s.hoursToDeliver < 48 ? `${s.hoursToDeliver.toFixed(1)} h` : `${(s.hoursToDeliver / 24).toFixed(1)} days`} />
      </dl>

      <Card title="Sales over time" hint={partial.some(Boolean) ? "Faded or end points may be incomplete periods." : undefined}>
        <TimeChart title="Sales over time" labels={labels} partial={partial} series={against((x) => x.sales)} format={rupees} axisFormat={compactMoney} height={300} />
      </Card>

      <div className="grid gap-4 xl:grid-cols-2">
        <Card title="Orders over time">
          <TimeChart title="Orders over time" labels={labels} partial={partial} series={against((x) => x.orders)} format={count} />
        </Card>
        <Card title="Average order value over time">
          <TimeChart title="Average order value over time" labels={labels} partial={partial} series={against(aov)} format={rupees} axisFormat={compactMoney} />
        </Card>
      </div>

      <Card title="Product sales by category" hint="Excludes delivery charges.">
        <TimeChart title="Sales by category over time" labels={labels} partial={partial} series={categorySeries} stacked format={rupees} axisFormat={compactMoney} />
      </Card>

      <Card title="Money breakdown">
        <table className="w-full max-w-2xl text-sm">
          <tbody>
            {money.map(([label, value, before, tone]) => (
              <tr key={label} className="border-b border-stone-100">
                <th scope="row" className="py-2 text-left font-normal">{label}</th>
                <td className="py-2 text-right font-bold tabular-nums">{rupees(value)}</td>
                <td className="w-24 py-2 text-right"><Delta now={value} before={before} upIsGood={tone !== "bad"} /></td>
              </tr>
            ))}
          </tbody>
        </table>
      </Card>

      <Card title="Period by period" hint="Every figure behind the charts. Change is against the period above it.">
        <DataTable rows={rows} columns={columns} keyOf={(r) => r.start} file={`sales-by-${granularity.toLowerCase()}-${report.from}-to-${report.to}`} initial={15} />
      </Card>
    </div>
  );
}
