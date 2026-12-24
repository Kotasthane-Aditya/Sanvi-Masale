"use client";

import { Bars, BRAND, CATEGORY_COLORS, TimeChart } from "../charts";
import { Card, DataTable, Tile, type Column } from "./shared";
import { bucketLabel, count, longDate, rupees, share, type SalesReport } from "@/lib/analytics";

export function Customers({ report }: { report: SalesReport }) {
  const { summary: s, previous: p, series, granularity, orderFrequency, topCustomers } = report;
  const perCustomer = (x: typeof s) => (x.customers ? x.sales / x.customers : 0);

  const columns: Array<Column<(typeof topCustomers)[number]>> = [
    { label: "Customer", left: true, value: (c) => c.name, render: (c) => <b>{c.name}</b> },
    { label: "Email", left: true, value: (c) => c.email },
    { label: "Orders", value: (c) => c.orders },
    { label: "Sales ₹", value: (c) => c.sales, render: (c) => rupees(c.sales) },
    { label: "Average order ₹", value: (c) => Math.round(c.sales / c.orders), render: (c) => rupees(c.sales / c.orders) },
    { label: "Last order", value: (c) => c.lastOrder, render: (c) => longDate(c.lastOrder) },
  ];

  return (
    <div className="space-y-4">
      <dl className="grid grid-cols-2 gap-3 lg:grid-cols-5">
        <Tile label="Customers who ordered" value={count(s.customers)} now={s.customers} before={p?.customers} />
        <Tile label="New customers" value={count(s.newCustomers)} now={s.newCustomers} before={p?.newCustomers} hint="first ever order" />
        <Tile label="Returning customers" value={count(s.returningCustomers)} now={s.returningCustomers} before={p?.returningCustomers} />
        <Tile label="Ordered more than once" value={`${share(s.repeatCustomers, s.customers).toFixed(0)}%`} hint={`${count(s.repeatCustomers)} customers in this period`} />
        <Tile label="Sales per customer" value={rupees(perCustomer(s))} now={perCustomer(s)} before={p ? perCustomer(p) : undefined} />
      </dl>

      <Card title="New and returning customers over time">
        <TimeChart title="New and returning customers" stacked labels={series.map((x) => bucketLabel(x.start, granularity))} partial={series.map((x) => x.partial)}
          series={[
            { name: "Returning", color: CATEGORY_COLORS[1], values: series.map((x) => x.customers - x.newCustomers) },
            { name: "New", color: BRAND, values: series.map((x) => x.newCustomers) },
          ]} format={count} />
      </Card>

      <Card title="How often customers ordered" hint="Customers grouped by their number of orders in this period.">
        <div className="max-w-2xl">
          <Bars rows={orderFrequency.map((f) => ({ label: f.label, value: f.count, text: `${count(f.count)} customers`, detail: rupees(f.sales) }))} />
        </div>
      </Card>

      <Card title="Best customers" hint="Top 20 by sales in this period.">
        <DataTable rows={topCustomers} columns={columns} keyOf={(c) => c.email} file={`top-customers-${report.from}-to-${report.to}`} initial={10} />
      </Card>
    </div>
  );
}
