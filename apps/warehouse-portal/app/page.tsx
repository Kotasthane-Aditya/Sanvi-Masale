"use client";

import { useCallback, useState } from "react";
import Link from "next/link";
import { button, ErrorNote, input, panel, StatusBadge, Thumb, useData } from "@/components/ui";
import { money } from "@/lib/session";
import { store, type StaffOrder, type WarehouseAction } from "@/lib/store";

const queues = [["CONFIRMED", "To pick"], ["PICKING", "Picking"], ["PACKED", "Packed"], ["DISPATCHED", "Dispatched"], ["DELIVERED", "Delivered"]];

type Move = (action: WarehouseAction, body?: { courierName: string; trackingNumber: string }) => void;

function OrderCard({ row, images, busy, move }: { row: StaffOrder; images: Map<string, string | null>; busy: boolean; move: Move }) {
  const { order } = row;
  const a = order.shippingAddress;
  const [picked, setPicked] = useState<string[]>([]);
  const [courier, setCourier] = useState("");
  const [tracking, setTracking] = useState("");
  const allPicked = order.items.every((i) => picked.includes(i.variantId));

  return (
    <article className={panel}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="font-mono font-bold">{order.orderNumber}</h2>
          <p className="text-xs text-stone-500">{new Date(order.placedAt).toLocaleString("en-IN")} · {a.fullName}, {a.city} {a.postalCode}</p>
        </div>
        <div className="flex items-center gap-3">
          <Link href={`/slip?order=${order.orderNumber}`} className="text-sm font-bold text-brand underline">Packing slip</Link>
          <StatusBadge status={order.status} />
        </div>
      </div>

      <ul className="mt-3 divide-y divide-stone-100">
        {order.items.map((item) => (
          <li key={item.variantId}>
            <label className="flex items-center gap-3 py-2">
              {order.status === "PICKING" && (
                <input type="checkbox" className="h-6 w-6 accent-[#d71920]" checked={picked.includes(item.variantId)}
                  onChange={(e) => setPicked(e.target.checked ? [...picked, item.variantId] : picked.filter((id) => id !== item.variantId))} />
              )}
              <Thumb url={images.get(item.variantId)} className="h-16 w-12" />
              <span className="flex-1">
                <b>{item.name}</b>
                <span className="block text-xs text-stone-500">{item.variantTitle} · {item.sku}</span>
              </span>
              <span className="text-2xl font-extrabold">× {item.quantity}</span>
            </label>
          </li>
        ))}
      </ul>

      <div className="mt-3 flex flex-wrap items-center gap-3 border-t border-stone-100 pt-3">
        <span className="mr-auto text-sm">Cash on delivery: <b>{money(order.grandTotal)}</b>{order.paymentStatus === "PAID" && " (collected)"}</span>
        {order.status === "CONFIRMED" && <button disabled={busy} className={button} onClick={() => move("start-picking")}>Start picking</button>}
        {order.status === "PICKING" && <button disabled={busy || !allPicked} className={button} onClick={() => move("pack")}>{allPicked ? "Mark as packed" : "Tick every item to pack"}</button>}
        {order.status === "PACKED" && (
          <form className="flex flex-wrap gap-2" onSubmit={(e) => { e.preventDefault(); move("dispatch", { courierName: courier, trackingNumber: tracking }); }}>
            <input required maxLength={80} aria-label="Courier or delivery person" placeholder="Courier / delivery person" value={courier} onChange={(e) => setCourier(e.target.value)} className={`${input} !w-52`} />
            <input maxLength={80} aria-label="Tracking number (optional)" placeholder="Tracking no. (optional)" value={tracking} onChange={(e) => setTracking(e.target.value)} className={`${input} !w-48`} />
            <button disabled={busy} className={button}>Dispatch</button>
          </form>
        )}
        {order.status === "DISPATCHED" && <button disabled={busy} className={button} onClick={() => move("deliver")}>Delivered, cash collected</button>}
        {order.courierName && <span className="w-full text-xs text-stone-500">Sent with {order.courierName} {order.trackingNumber}</span>}
      </div>
    </article>
  );
}

export default function QueuePage() {
  const loader = useCallback(async () => {
    const [orders, stock] = await Promise.all([store.orders(), store.stock()]);
    return { orders, images: new Map(stock.map((s) => [s.variantId, s.imageUrl])) };
  }, []);
  const { data, error, busy, act } = useData(loader, 8000);
  const [queue, setQueue] = useState("CONFIRMED");
  const shown = data?.orders.filter((o) => o.order.status === queue) ?? [];

  return (
    <>
      <ErrorNote error={error} />
      {(data?.orders.filter((o) => o.order.status === "DELIVERED").length ?? 0) >= 200 && <p className="mb-2 text-xs text-stone-500">Showing all open orders and the newest 200 delivered ones.</p>}
      <div className="mb-4 grid grid-cols-2 gap-2 sm:grid-cols-5">
        {queues.map(([key, label]) => (
          <button key={key} onClick={() => setQueue(key)} aria-pressed={queue === key}
            className={`rounded-2xl border p-3 text-left ${queue === key ? "border-brand bg-brand text-white" : "border-stone-200 bg-white"}`}>
            <span className="block text-2xl font-extrabold">{data?.orders.filter((o) => o.order.status === key).length ?? 0}</span>
            <span className="text-xs font-bold uppercase">{label}</span>
          </button>
        ))}
      </div>
      <div className="space-y-4">
        {shown.map((row) => (
          <OrderCard key={row.order.orderNumber} row={row} images={data!.images} busy={busy}
            move={(action, body) => void act(() => store.move(row.order.orderNumber, action, body))} />
        ))}
      </div>
      {data && shown.length === 0 && (
        <p className={`${panel} text-center text-sm text-stone-500`}>
          Nothing in this queue.{queue === "CONFIRMED" && " New orders appear here once the admin confirms them."}
        </p>
      )}
    </>
  );
}
