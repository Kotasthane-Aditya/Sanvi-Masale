"use client";

import { BRAND, Bars, Heatmap, TimeChart } from "../charts";
import { Card, DataTable, type Column } from "./shared";
import { compactMoney, count, rupees, share, type SalesReport } from "@/lib/analytics";
import { statusLabel } from "@/lib/store";

const DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

export function WhenWhere({ report }: { report: SalesReport }) {
  const { weekdayHour, cities, statuses, summary } = report;
  const by = (size: number, index: (c: (typeof weekdayHour)[number]) => number) => {
    const values = Array<number>(size).fill(0);
    weekdayHour.forEach((c) => (values[index(c)] += c.sales));
    return values;
  };
  const allOrders = statuses.reduce((sum, s) => sum + s.orders, 0);
  const citySales = cities.reduce((sum, c) => sum + c.sales, 0);
  const columns: Array<Column<(typeof cities)[number]>> = [
    { label: "City", left: true, value: (c) => c.city, render: (c) => <b>{c.city}</b> },
    { label: "Orders", value: (c) => c.orders },
    { label: "Customers", value: (c) => c.customers },
    { label: "Sales ₹", value: (c) => c.sales, render: (c) => rupees(c.sales) },
    { label: "Share %", value: (c) => Number(share(c.sales, citySales).toFixed(1)) },
    { label: "Average order ₹", value: (c) => Math.round(c.sales / c.orders), render: (c) => rupees(c.sales / c.orders) },
  ];

  return (
    <div className="space-y-4">
      <Card title="Busiest days and hours" hint="Number of orders, Indian time.">
        <Heatmap cells={weekdayHour} describe={(day, hour, orders, sales) => `${day} ${hour}: ${orders} order(s), ${rupees(sales)}`} />
      </Card>

      <div className="grid gap-4 xl:grid-cols-2">
        <Card title="Sales by day of week">
          <TimeChart title="Sales by day of week" labels={DAYS} series={[{ name: "Sales", color: BRAND, values: by(7, (c) => c.weekday - 1) }]} format={rupees} axisFormat={compactMoney} />
        </Card>
        <Card title="Sales by hour of day">
          <TimeChart title="Sales by hour of day" labels={Array.from({ length: 24 }, (_, h) => `${h % 12 || 12}${h < 12 ? "am" : "pm"}`)}
            series={[{ name: "Sales", color: BRAND, values: by(24, (c) => c.hour) }]} format={rupees} axisFormat={compactMoney} />
        </Card>
      </div>

      <div className="grid gap-4 xl:grid-cols-[1fr_1.4fr]">
        <Card title="Top cities by sales">
          <Bars rows={cities.slice(0, 10).map((c) => ({ label: c.city, value: c.sales, text: rupees(c.sales), detail: `${share(c.sales, citySales).toFixed(0)}%` }))} />
        </Card>
        <Card title="City detail">
          <DataTable rows={cities} columns={columns} keyOf={(c) => c.city} file={`cities-${report.from}-to-${report.to}`} initial={10} />
        </Card>
      </div>

      <Card title="Where orders stand" hint={`All ${count(allOrders)} orders placed in this period, including cancelled ones.`}>
        <div className="max-w-2xl">
          <Bars empty="No orders in this period." rows={Object.keys(statusLabel).flatMap((key) => {
            const row = statuses.find((s) => s.status === key);
            return row ? [{ label: statusLabel[key], value: row.orders, text: count(row.orders), detail: `${share(row.orders, allOrders).toFixed(1)}% · ${rupees(row.value)}` }] : [];
          })} />
        </div>
        {summary.cancelledOrders > 0 && <p className="mt-3 text-xs text-stone-500">Cancelled orders are left out of every sales figure.</p>}
      </Card>
    </div>
  );
}
