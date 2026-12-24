"use client";

import { ErrorNote, panel, useData } from "@/components/ui";
import { money } from "@/lib/session";
import { store } from "@/lib/store";

export default function CustomersPage() {
  const { data, error } = useData(store.customers);
  return (
    <>
      <h1 className="mb-4 text-2xl font-extrabold text-brand">Customers</h1>
      <ErrorNote error={error} />
      <div className={`${panel} overflow-x-auto !p-0`}>
        <table className="w-full text-left text-sm">
          <thead className="bg-stone-50 text-xs uppercase text-stone-500">
            <tr>{["Name", "Email", "Orders", "Order value"].map((h) => <th key={h} className="px-4 py-3">{h}</th>)}</tr>
          </thead>
          <tbody>
            {data?.map((c) => (
              <tr key={c.email} className="border-t border-stone-100">
                <td className="px-4 py-3 font-bold">{c.name}</td>
                <td className="px-4 py-3">{c.email}</td>
                <td className="px-4 py-3">{c.orders}</td>
                <td className="px-4 py-3">{money(c.orderValue)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {data?.length === 0 && <p className="p-8 text-center text-sm text-stone-500">No customers yet.</p>}
      </div>
    </>
  );
}
