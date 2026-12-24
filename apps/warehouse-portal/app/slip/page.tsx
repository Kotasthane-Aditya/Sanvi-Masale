"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense } from "react";
import { button, ErrorNote, panel, useData } from "@/components/ui";
import { storeName } from "@/lib/brand";
import { money } from "@/lib/session";
import { store } from "@/lib/store";

export default function PackingSlipPage() {
  return (
    <Suspense>
      <PackingSlip />
    </Suspense>
  );
}

function PackingSlip() {
  const orderNumber = useSearchParams().get("order");
  const { data, error } = useData(store.orders);
  const row = data?.find((o) => o.order.orderNumber === orderNumber);

  if (!row) return <><ErrorNote error={error} /><p className="text-sm text-stone-500">{data ? "Order not found." : "Loading…"}</p></>;
  const { order } = row;
  const a = order.shippingAddress;

  return (
    <>
      <div className="mb-4 flex justify-between print:hidden">
        <Link href="/" className="text-sm font-bold text-brand underline">← Back to orders</Link>
        <button onClick={() => window.print()} className={button}>Print</button>
      </div>
      <article className={`${panel} mx-auto max-w-xl print:border-0 print:p-0`}>
        <h1 className="text-xl font-extrabold">{storeName} · Packing slip</h1>
        <p className="font-mono text-sm">{order.orderNumber} · {new Date(order.placedAt).toLocaleDateString("en-IN")}</p>
        <p className="mt-4 text-sm"><b>Ship to</b><br />{a.fullName}<br />{[a.line1, a.line2, a.city, a.state].filter(Boolean).join(", ")} {a.postalCode}<br />Phone: {a.phone}</p>
        <table className="mt-4 w-full text-left text-sm">
          <thead><tr className="border-b border-stone-300"><th className="py-2">Item</th><th>Pack</th><th className="text-right">Qty</th><th className="text-right">Amount</th></tr></thead>
          <tbody>
            {order.items.map((i) => (
              <tr key={i.variantId} className="border-b border-stone-100">
                <td className="py-2">{i.name}</td><td>{i.variantTitle}</td><td className="text-right">{i.quantity}</td><td className="text-right">{money(i.lineTotal)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <p className="mt-4 text-right text-lg font-extrabold">Collect on delivery: {order.paymentStatus === "PAID" ? "Paid" : money(order.grandTotal)}</p>
      </article>
    </>
  );
}
