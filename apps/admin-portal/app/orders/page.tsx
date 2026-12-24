"use client";

import { Fragment, useState } from "react";
import { button, ErrorNote, ghost, panel, StatusBadge, useData } from "@/components/ui";
import { money } from "@/lib/session";
import { statusLabel, store, type StaffOrder } from "@/lib/store";

export default function OrdersPage() {
  const { data, error, busy, act } = useData(store.orders, 10000);
  const [filter, setFilter] = useState("ALL");
  const [open, setOpen] = useState<string | null>(null);
  const shown = data?.filter((o) => filter === "ALL" || o.order.status === filter) ?? [];

  const cancel = (row: StaffOrder) => {
    const reason = window.prompt(`Cancel order ${row.order.orderNumber}? Enter a reason:`, "Cancelled by store");
    if (reason !== null) void act(() => store.cancelOrder(row.order.orderNumber, reason));
  };

  return (
    <>
      <h1 className="mb-4 text-2xl font-extrabold text-brand">Orders</h1>
      <ErrorNote error={error} />
      {(data?.filter((o) => ["DELIVERED", "CANCELLED"].includes(o.order.status)).length ?? 0) >= 200 && <p className="mb-3 text-xs text-stone-500">Showing all open orders and the newest 200 finished ones. Totals for any period are in Sales analysis.</p>}
      <div className="mb-4 flex flex-wrap gap-2">
        {["ALL", ...Object.keys(statusLabel)].map((key) => (
          <button key={key} onClick={() => setFilter(key)} aria-pressed={filter === key}
            className={`rounded-full border px-3 py-1.5 text-xs font-bold ${filter === key ? "border-brand bg-brand text-white" : "border-stone-300 bg-white"}`}>
            {key === "ALL" ? "All" : statusLabel[key]} ({data?.filter((o) => key === "ALL" || o.order.status === key).length ?? 0})
          </button>
        ))}
      </div>
      <div className={`${panel} overflow-x-auto !p-0`}>
        <table className="w-full text-left text-sm">
          <thead className="bg-stone-50 text-xs uppercase text-stone-500">
            <tr>{["Order", "Customer", "Total", "Status", "Actions"].map((h) => <th key={h} className="px-4 py-3">{h}</th>)}</tr>
          </thead>
          <tbody>
            {shown.map((row) => {
              const { order } = row;
              const a = order.shippingAddress;
              return (
                <Fragment key={order.orderNumber}>
                  <tr className="border-t border-stone-100">
                    <td className="px-4 py-3">
                      <button onClick={() => setOpen(open === order.orderNumber ? null : order.orderNumber)} aria-expanded={open === order.orderNumber} className="font-mono font-bold text-brand underline">{order.orderNumber}</button>
                      <span className="block text-xs text-stone-500">{new Date(order.placedAt).toLocaleString("en-IN")}</span>
                    </td>
                    <td className="px-4 py-3">{row.customerName}<span className="block text-xs text-stone-500">{a.city} · {a.phone}</span></td>
                    <td className="px-4 py-3 font-bold">{money(order.grandTotal)}<span className="block text-xs font-normal text-stone-500">COD {order.paymentStatus === "PAID" ? "paid" : "unpaid"}</span></td>
                    <td className="px-4 py-3"><StatusBadge status={order.status} /></td>
                    <td className="px-4 py-3">
                      <div className="flex gap-2">
                        {order.status === "PLACED" && <button disabled={busy} className={button} onClick={() => void act(() => store.confirmOrder(order.orderNumber))}>Confirm</button>}
                        {["PLACED", "CONFIRMED", "PICKING", "PACKED"].includes(order.status) && <button disabled={busy} className={ghost} onClick={() => cancel(row)}>Cancel</button>}
                      </div>
                    </td>
                  </tr>
                  {open === order.orderNumber && (
                    <tr className="bg-cream">
                      <td colSpan={5} className="px-4 py-4">
                        <div className="grid gap-5 md:grid-cols-3">
                          <div>
                            <p className="font-bold">Items</p>
                            {order.items.map((i) => <p key={i.variantId}>{i.quantity} × {i.name} ({i.variantTitle}) · {money(i.lineTotal)}</p>)}
                          </div>
                          <div>
                            <p className="font-bold">Deliver to</p>
                            <p>{a.fullName}<br />{[a.line1, a.line2, a.city, a.state].filter(Boolean).join(", ")} {a.postalCode}<br />{a.phone} · {row.customerEmail}</p>
                            {order.courierName && <p className="mt-2">Courier: {order.courierName} {order.trackingNumber}</p>}
                          </div>
                          <div>
                            <p className="font-bold">History</p>
                            {order.statusHistory.map((h, i) => <p key={i}>{new Date(h.createdAt).toLocaleTimeString("en-IN")} · {h.reason}</p>)}
                          </div>
                        </div>
                      </td>
                    </tr>
                  )}
                </Fragment>
              );
            })}
          </tbody>
        </table>
        {data && shown.length === 0 && <p className="p-8 text-center text-sm text-stone-500">No orders here.</p>}
      </div>
    </>
  );
}
