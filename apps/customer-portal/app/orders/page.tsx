"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { SignInPrompt } from "@/components/SignInPrompt";
import { checkoutApi, type Order } from "@/lib/checkout";
import { getStoredAccessToken, money } from "@/lib/session";

const steps = [["PLACED", "Placed"], ["CONFIRMED", "Confirmed"], ["PICKING", "Preparing"], ["PACKED", "Packed"], ["DISPATCHED", "On the way"], ["DELIVERED", "Delivered"]];

function Progress({ status }: { status: string }) {
  if (status === "CANCELLED") return <p className="mt-4 text-sm font-bold text-brand">This order was cancelled.</p>;
  const current = steps.findIndex(([key]) => key === status);
  return (
    <ol className="mt-4 grid grid-cols-6 gap-1 text-center text-[10px] sm:text-xs">
      {steps.map(([key, label], index) => (
        <li key={key} aria-current={index === current ? "step" : undefined}>
          <span className={`block h-2 rounded-full ${index <= current ? "bg-emerald-600" : "bg-stone-200"}`} />
          <span className={`mt-1 block ${index === current ? "font-bold" : "text-stone-500"}`}>{label}</span>
        </li>
      ))}
    </ol>
  );
}

export default function OrdersPage() {
  const [signedIn, setSignedIn] = useState<boolean | null>(null);
  const [orders, setOrders] = useState<Order[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = () => checkoutApi.orders().then(setOrders).catch((caught: Error) => setError(caught.message));

  useEffect(() => {
    const token = Boolean(getStoredAccessToken());
    setSignedIn(token);
    if (!token) return;
    void load();
    // Keeps the status current while the store and warehouse process the order.
    const timer = setInterval(() => { if (getStoredAccessToken()) void load(); }, 10000);
    return () => clearInterval(timer);
  }, []);

  async function cancel(orderNumber: string) {
    if (!window.confirm("Cancel this order?")) return;
    setError(null);
    try { await checkoutApi.cancel(orderNumber); }
    catch (caught) { setError((caught as Error).message); }
    await load();
  }

  return (
    <main className="mx-auto w-full max-w-4xl px-4 py-8 sm:px-6">
      <h1 className="text-3xl font-extrabold text-brand">My orders</h1>
      {signedIn === false && <SignInPrompt text="Sign in to see your orders." />}
      {error && <p role="alert" className="mt-4 rounded-lg bg-red-50 px-4 py-3 text-sm text-brand">{error}</p>}
      {signedIn && orders?.length === 0 && (
        <p className="mt-6 rounded-2xl border border-dashed border-stone-300 bg-white p-10 text-center">No orders yet. <Link href="/catalog" className="font-bold text-brand underline">Shop masale</Link></p>
      )}
      <div className="mt-6 space-y-4">
        {signedIn && orders?.map((order) => (
          <article key={order.orderNumber} className="rounded-2xl border border-amber-200 bg-white p-5">
            <div className="flex flex-wrap justify-between gap-2">
              <div>
                <h2 className="font-mono font-bold">{order.orderNumber}</h2>
                <p className="text-xs text-stone-500">{new Date(order.placedAt).toLocaleString("en-IN")}</p>
              </div>
              <div className="text-right">
                <p className="text-lg font-extrabold">{money(order.grandTotal)}</p>
                <p className="text-xs text-stone-500">Cash on delivery · {order.paymentStatus === "PAID" ? "Paid" : "Not paid yet"}</p>
              </div>
            </div>
            <Progress status={order.status} />
            <ul className="mt-4 divide-y divide-stone-100 border-t border-stone-100 text-sm">
              {order.items.map((item) => (
                <li key={item.variantId} className="flex justify-between gap-3 py-2"><span>{item.name} ({item.variantTitle}) × {item.quantity}</span><span>{money(item.lineTotal)}</span></li>
              ))}
            </ul>
            <p className="mt-1 text-xs text-stone-500">Delivery charge: {Number(order.shippingTotal) ? money(order.shippingTotal) : "Free"}</p>
            {order.courierName && <p className="mt-2 text-sm">Courier: <b>{order.courierName}</b>{order.trackingNumber && <> · Tracking no. <b>{order.trackingNumber}</b></>}</p>}
            {order.status === "PLACED" && <button onClick={() => void cancel(order.orderNumber)} className="mt-3 text-sm font-bold text-brand underline">Cancel order</button>}
          </article>
        ))}
      </div>
    </main>
  );
}
