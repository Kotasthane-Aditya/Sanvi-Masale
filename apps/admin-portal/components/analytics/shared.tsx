"use client";

import { useState, type ReactNode } from "react";
import { panel } from "../ui";
import { change, downloadCsv } from "@/lib/analytics";

export function Card({ title, hint, children, className = "" }: { title: string; hint?: string; children: ReactNode; className?: string }) {
  return (
    <section className={`${panel} min-w-0 ${className}`}>
      <h2 className="font-bold">{title}</h2>
      {hint && <p className="text-xs text-stone-500">{hint}</p>}
      <div className="mt-3">{children}</div>
    </section>
  );
}

/** Direction is shown by the arrow as well as the colour. */
export function Delta({ now, before, upIsGood = true }: { now: number; before: number | undefined; upIsGood?: boolean }) {
  if (before === undefined) return null;
  const percent = change(now, before);
  if (percent === null) return <span className="text-xs text-stone-500">{now === 0 ? "no change" : "nothing to compare"}</span>;
  if (Math.abs(percent) < 0.05) return <span className="text-xs text-stone-500">no change</span>;
  const up = percent > 0;
  return (
    <span className={`whitespace-nowrap text-xs font-bold ${up === upIsGood ? "text-emerald-700" : "text-brand"}`}>
      {up ? "▲" : "▼"} {Math.abs(percent) >= 1000 ? ">999" : Math.abs(percent).toFixed(1)}%
    </span>
  );
}

export function Tile({ label, value, now, before, upIsGood, hint }: {
  label: string; value: string; now?: number; before?: number; upIsGood?: boolean; hint?: string;
}) {
  return (
    <div className={`${panel} !p-4`}>
      <dt className="text-xs font-semibold text-stone-500">{label}</dt>
      <dd className="mt-1 text-2xl font-extrabold">{value}</dd>
      <dd className="text-xs text-stone-500">
        {now !== undefined && <Delta now={now} before={before} upIsGood={upIsGood} />} {hint}
      </dd>
    </div>
  );
}

export type Column<T> = {
  label: string;
  /** Used for sorting and for the CSV file. */
  value: (row: T) => string | number | null;
  render?: (row: T) => ReactNode;
  left?: boolean;
};

/** Sortable table with CSV download. Long tables show the first rows until expanded. */
export function DataTable<T>({ rows, columns, keyOf, file, initial = 12, footer }: {
  rows: T[]; columns: Array<Column<T>>; keyOf: (row: T) => string; file: string; initial?: number; footer?: ReactNode;
}) {
  const [sort, setSort] = useState<{ column: number; down: boolean } | null>(null);
  const [all, setAll] = useState(false);
  const sorted = sort === null ? rows : [...rows].sort((a, b) => {
    const x = columns[sort.column].value(a), y = columns[sort.column].value(b);
    // Blank values stay at the bottom in either direction.
    if (x === null || y === null) return x === y ? 0 : x === null ? 1 : -1;
    const order = typeof x === "number" && typeof y === "number" ? x - y : String(x).localeCompare(String(y));
    return sort.down ? -order : order;
  });
  const shown = all ? sorted : sorted.slice(0, initial);

  return (
    <div>
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead className="text-xs text-stone-500">
            <tr className="border-b border-stone-200">
              {columns.map((c, i) => (
                <th key={c.label} aria-sort={sort?.column === i ? (sort.down ? "descending" : "ascending") : "none"}
                  className={`px-2 py-2 ${c.left ? "text-left" : "text-right"}`}>
                  <button type="button" className="font-bold" onClick={() => setSort({ column: i, down: sort?.column === i ? !sort.down : !c.left })}>
                    {c.label}{sort?.column === i ? (sort.down ? " ↓" : " ↑") : ""}
                  </button>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {shown.map((row) => (
              <tr key={keyOf(row)} className="border-b border-stone-100">
                {columns.map((c) => (
                  <td key={c.label} className={`px-2 py-2 ${c.left ? "text-left" : "text-right tabular-nums"}`}>
                    {c.render ? c.render(row) : c.value(row)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
          {footer}
        </table>
      </div>
      {rows.length === 0 && <p className="py-4 text-center text-sm text-stone-500">Nothing to show for this period.</p>}
      <div className="mt-2 flex justify-between text-xs font-bold text-brand print:hidden">
        {rows.length > initial
          ? <button type="button" className="underline" onClick={() => setAll(!all)}>{all ? "Show fewer" : `Show all ${rows.length}`}</button>
          : <span />}
        {rows.length > 0 && (
          <button type="button" className="underline"
            onClick={() => downloadCsv(`${file}.csv`, columns.map((c) => c.label), sorted.map((row) => columns.map((c) => c.value(row))))}>
            Download CSV
          </button>
        )}
      </div>
    </div>
  );
}
