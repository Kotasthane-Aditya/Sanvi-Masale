"use client";

import { useEffect, useRef, useState } from "react";

/** Previous-period context is grey; identity colours are used in this fixed order. */
export const BRAND = "#d71920";
export const MUTED = "#a8a29e";
export const CATEGORY_COLORS = ["#d71920", "#257de0", "#e0a100", "#008a5a", "#6a4ce2"];

export type Series = { name: string; color: string; values: number[] };

const LEFT = 58, RIGHT = 10, TOP = 10, BOTTOM = 26;

function useWidth() {
  const ref = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(0);
  useEffect(() => {
    if (!ref.current) return;
    const observer = new ResizeObserver(([entry]) => setWidth(entry.contentRect.width));
    observer.observe(ref.current);
    return () => observer.disconnect();
  }, []);
  return [ref, width] as const;
}

/** Round axis steps: 1, 2, 2.5 or 5 times a power of ten, never below 1. */
function ticks(max: number) {
  const rough = Math.max(max, 1) / 4;
  const power = 10 ** Math.floor(Math.log10(rough));
  const step = Math.max(1, [1, 2, 2.5, 5, 10].map((m) => m * power).find((s) => s >= rough)!);
  return Array.from({ length: Math.ceil(Math.max(max, 1) / step) + 1 }, (_, i) => i * step);
}

/** A column with a rounded top and a square foot on the baseline. */
function column(x: number, y: number, w: number, h: number, rounded = true) {
  const r = rounded ? Math.min(4, w / 2, h) : 0;
  return `M${x},${y + h}V${y + r}Q${x},${y} ${x + r},${y}H${x + w - r}Q${x + w},${y} ${x + w},${y + r}V${y + h}Z`;
}

export function Legend({ items }: { items: Array<{ name: string; color: string }> }) {
  return (
    <ul className="mb-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-stone-600">
      {items.map((item) => (
        <li key={item.name} className="flex items-center gap-1.5">
          <span className="h-2.5 w-2.5 rounded-sm" style={{ background: item.color }} />{item.name}
        </li>
      ))}
    </ul>
  );
}

/**
 * One time axis, one value axis. Columns for short series, lines for long ones, or stacked
 * columns. Hover, or focus and use the arrow keys, to read every series at one period.
 */
export function TimeChart({ labels, series, format, axisFormat = format, partial = [], stacked = false, height = 260, title }: {
  labels: string[]; series: Series[]; format: (v: number) => string; axisFormat?: (v: number) => string;
  partial?: boolean[]; stacked?: boolean; height?: number; title: string;
}) {
  const [ref, width] = useWidth();
  const [active, setActive] = useState<number | null>(null);
  const n = labels.length;
  const plotW = Math.max(0, width - LEFT - RIGHT);
  const plotH = height - TOP - BOTTOM;
  const totals = labels.map((_, i) => series.reduce((sum, s) => sum + (s.values[i] ?? 0), 0));
  const axis = ticks(Math.max(...(stacked ? totals : series.flatMap((s) => s.values)), 0));
  const max = axis[axis.length - 1];
  const band = plotW / Math.max(n, 1);
  const lines = !stacked && n > 31;
  const x = (i: number) => LEFT + band * i + band / 2;
  const y = (v: number) => TOP + plotH - (v / max) * plotH;
  const every = Math.max(1, Math.ceil(n / Math.max(1, Math.floor(plotW / 80))));
  const barW = stacked ? Math.min(24, band * 0.7) : Math.max(1, Math.min(24, (band * 0.75) / series.length - 2));
  const groupW = stacked ? barW : series.length * barW + (series.length - 1) * 2;
  const shown = active !== null && active < n ? active : null;

  const point = (clientX: number, box: DOMRect) =>
    setActive(Math.min(n - 1, Math.max(0, Math.floor((clientX - box.left - LEFT) / band))));

  return (
    <div ref={ref} className="relative">
      {series.length > 1 && <Legend items={series} />}
      {width > 0 && (
        <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`${title}. Use left and right arrows to read values.`} tabIndex={0}
          className="block h-auto w-full select-none outline-none focus-visible:ring-2 focus-visible:ring-brand"
          onPointerMove={(e) => point(e.clientX, e.currentTarget.getBoundingClientRect())}
          onPointerLeave={() => setActive(null)} onBlur={() => setActive(null)}
          onKeyDown={(e) => {
            if (e.key === "ArrowRight") { e.preventDefault(); setActive(Math.min(n - 1, (shown ?? -1) + 1)); }
            if (e.key === "ArrowLeft") { e.preventDefault(); setActive(Math.max(0, (shown ?? n) - 1)); }
          }}>
          {axis.map((tick) => (
            <g key={tick}>
              <line x1={LEFT} x2={width - RIGHT} y1={y(tick)} y2={y(tick)} stroke={tick === 0 ? "#a8a29e" : "#eeecea"} />
              <text x={LEFT - 8} y={y(tick) + 4} textAnchor="end" className="fill-stone-500 text-[11px] tabular-nums">{axisFormat(tick)}</text>
            </g>
          ))}
          {labels.map((label, i) => i % every === 0 && (
            <text key={i} x={x(i)} y={height - 8} textAnchor="middle" className="fill-stone-500 text-[11px]">{label.replace("Week of ", "")}</text>
          ))}
          {shown !== null && <rect x={LEFT + band * shown} y={TOP} width={band} height={plotH} fill="#1c1917" opacity={0.05} />}

          {stacked && labels.map((_, i) => {
            let base = 0;
            const top = series.findLastIndex((s) => (s.values[i] ?? 0) > 0);
            return series.map((s, j) => {
              const value = s.values[i] ?? 0;
              if (value <= 0) return null;
              const h = (value / max) * plotH;
              const bottom = base;
              base += value;
              const gap = bottom > 0 && h > 2 ? 2 : 0;
              return <path key={`${s.name}-${i}`} d={column(x(i) - barW / 2, y(base), barW, h - gap, j === top)} fill={s.color} />;
            });
          })}

          {!stacked && !lines && series.map((s, j) => s.values.slice(0, n).map((value, i) => value > 0 && (
            <path key={`${s.name}-${i}`} fill={s.color} opacity={j === 0 && partial[i] ? 0.55 : 1}
              d={column(x(i) - groupW / 2 + j * (barW + 2), y(value), barW, plotH + TOP - y(value))} />
          )))}

          {lines && series.map((s, j) => {
            const path = s.values.slice(0, n).map((v, i) => `${i ? "L" : "M"}${x(i)},${y(v)}`).join("");
            return (
              <g key={s.name}>
                {j === 0 && <path d={`${path}L${x(Math.min(n, s.values.length) - 1)},${y(0)}L${x(0)},${y(0)}Z`} fill={s.color} opacity={0.08} />}
                <path d={path} fill="none" stroke={s.color} strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" />
              </g>
            );
          }).reverse()}

          {lines && shown !== null && series.map((s) => s.values[shown] !== undefined && (
            <circle key={s.name} cx={x(shown)} cy={y(s.values[shown])} r={4} fill={s.color} stroke="#fff" strokeWidth={2} />
          ))}
        </svg>
      )}
      {shown !== null && (
        <div className="pointer-events-none absolute top-8 z-10 min-w-40 rounded-lg border border-stone-200 bg-white px-3 py-2 text-xs shadow-lg"
          style={x(shown) > width / 2 ? { right: width - x(shown) + 12 } : { left: x(shown) + 12 }}>
          <p className="text-stone-500">{labels[shown]}{partial[shown] ? " (incomplete)" : ""}</p>
          {series.map((s) => s.values[shown] !== undefined && (
            <p key={s.name} className="mt-1 flex items-center gap-2">
              <span className="h-0.5 w-3" style={{ background: s.color }} />
              <b className="tabular-nums">{format(s.values[shown])}</b>
              {series.length > 1 && <span className="text-stone-500">{s.name}</span>}
            </p>
          ))}
          {stacked && <p className="mt-1 border-t border-stone-100 pt-1"><b>{format(totals[shown])}</b> <span className="text-stone-500">total</span></p>}
        </div>
      )}
    </div>
  );
}

/** Ranked horizontal bars in a single hue, with each value written beside its name. */
export function Bars({ rows, empty = "No sales in this period." }: {
  rows: Array<{ label: string; value: number; text: string; detail?: string }>; empty?: string;
}) {
  const max = Math.max(...rows.map((r) => r.value), 0);
  if (max === 0) return <p className="py-6 text-center text-sm text-stone-500">{empty}</p>;
  return (
    <ul className="space-y-3">
      {rows.map((row) => (
        <li key={row.label} title={`${row.label}: ${row.text}${row.detail ? `, ${row.detail}` : ""}`}>
          <div className="flex justify-between gap-3 text-sm">
            <span className="truncate">{row.label}</span>
            <span className="shrink-0 tabular-nums"><b>{row.text}</b>{row.detail && <span className="text-stone-500"> · {row.detail}</span>}</span>
          </div>
          <div className="mt-1 h-2"><div className="h-2 rounded-r bg-brand" style={{ width: `${(row.value / max) * 100}%` }} /></div>
        </li>
      ))}
    </ul>
  );
}

const HEAT = ["#fbe0e1", "#f3adb0", "#e76b70", "#d71920", "#8c0d12"];
const DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

/** Orders for every weekday and hour: one hue, darker means busier. */
export function Heatmap({ cells, describe }: {
  cells: Array<{ weekday: number; hour: number; orders: number; sales: number }>;
  describe: (day: string, hour: string, orders: number, sales: number) => string;
}) {
  const [note, setNote] = useState("Point at a square to see its orders.");
  const max = Math.max(...cells.map((c) => c.orders), 0);
  const find = (weekday: number, hour: number) => cells.find((c) => c.weekday === weekday && c.hour === hour);
  const hourName = (h: number) => `${h % 12 || 12} ${h < 12 ? "am" : "pm"}`;

  return (
    <div>
      <div className="overflow-x-auto">
        <div className="grid min-w-[36rem] gap-0.5 text-[11px] text-stone-500" style={{ gridTemplateColumns: "2.5rem repeat(24, 1fr)" }}>
          {DAYS.map((day, d) => [
            <span key={day} className="self-center">{day}</span>,
            ...Array.from({ length: 24 }, (_, hour) => {
              const cell = find(d + 1, hour);
              const orders = cell?.orders ?? 0;
              const text = describe(day, hourName(hour), orders, cell?.sales ?? 0);
              return (
                <button key={`${day}-${hour}`} type="button" aria-label={text} title={text}
                  onPointerEnter={() => setNote(text)} onFocus={() => setNote(text)}
                  className="h-6 rounded-[3px] outline-none hover:ring-2 hover:ring-stone-900 focus-visible:ring-2 focus-visible:ring-stone-900"
                  style={{ background: orders ? HEAT[Math.min(4, Math.ceil((orders / max) * 5) - 1)] : "#f5f5f4" }} />
              );
            }),
          ])}
          <span />
          {Array.from({ length: 24 }, (_, h) => <span key={h} className="whitespace-nowrap">{h % 3 === 0 ? hourName(h) : ""}</span>)}
        </div>
      </div>
      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 text-xs text-stone-600">
        <p aria-live="polite">{note}</p>
        <p className="flex items-center gap-1">Fewer {HEAT.map((c) => <span key={c} className="h-3 w-3 rounded-sm" style={{ background: c }} />)} More (up to {max})</p>
      </div>
    </div>
  );
}
