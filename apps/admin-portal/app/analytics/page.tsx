"use client";

import { useEffect, useState } from "react";
import { Customers } from "@/components/analytics/Customers";
import { Overview } from "@/components/analytics/Overview";
import { Products } from "@/components/analytics/Products";
import { WhenWhere } from "@/components/analytics/WhenWhere";
import { ErrorNote, ghost, input, panel } from "@/components/ui";
import {
  addDays, count, daysBetween, fetchReport, longDate, presets, resolve, today,
  type CompareMode, type Granularity, type Preset, type SalesReport,
} from "@/lib/analytics";

const groups: Array<[Granularity, string]> = [["DAY", "Day"], ["WEEK", "Week"], ["MONTH", "Month"], ["QUARTER", "Quarter"], ["YEAR", "Year"]];
const tabs = [["overview", "Overview"], ["products", "Products"], ["customers", "Customers"], ["when", "When & where"]] as const;

export default function AnalyticsPage() {
  const [preset, setPreset] = useState<Preset>("last12");
  const [custom, setCustom] = useState(() => ({ from: addDays(today(), -29), to: today() }));
  const [chosen, setChosen] = useState<Granularity | null>(null);
  const [compare, setCompare] = useState<CompareMode>("PREVIOUS");
  const [tab, setTab] = useState<(typeof tabs)[number][0]>("overview");
  const [report, setReport] = useState<SalesReport | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [version, setVersion] = useState(0);

  const customValid = custom.from !== "" && custom.to !== "" && custom.from <= custom.to;
  const range = resolve(preset, customValid ? custom : { from: today(), to: today() });
  const granularity = chosen ?? range.granularity;
  // Daily points over several years would be unreadable and too many to draw.
  const tooFine = (g: Granularity) => g === "DAY" && !!range.from && daysBetween(range.from, range.to) > 1100;

  useEffect(() => {
    if (preset === "custom" && !customValid) return;
    // A slow reply for an earlier choice must not overwrite a newer one.
    let current = true;
    setLoading(true);
    fetchReport(resolve(preset, custom), granularity, compare)
      .then((data) => { if (current) { setReport(data); setError(null); } })
      .catch((caught: Error) => { if (current) setError(caught.message); })
      .finally(() => { if (current) setLoading(false); });
    return () => { current = false; };
  }, [preset, custom, customValid, granularity, compare, version]);

  return (
    <>
      <h1 className="text-2xl font-extrabold text-brand">Sales analysis</h1>

      <div className={`${panel} mt-3 flex flex-wrap items-end gap-3 !p-4 print:hidden`}>
        <label className="flex flex-col text-xs font-semibold">Period
          <select value={preset} onChange={(e) => { setPreset(e.target.value as Preset); setChosen(null); }} className={`${input} !w-56`}>
            {presets.map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </select>
        </label>
        {preset === "custom" && (
          <>
            <label className="flex flex-col text-xs font-semibold">From
              <input type="date" max={custom.to || today()} value={custom.from} onChange={(e) => { setCustom({ ...custom, from: e.target.value }); setChosen(null); }} className={`${input} !w-40`} />
            </label>
            <label className="flex flex-col text-xs font-semibold">To
              <input type="date" min={custom.from} max={today()} value={custom.to} onChange={(e) => { setCustom({ ...custom, to: e.target.value }); setChosen(null); }} className={`${input} !w-40`} />
            </label>
          </>
        )}
        <div className="text-xs font-semibold" role="group" aria-label="Group by">Group by
          <div className="flex overflow-hidden rounded-lg border border-stone-300">
            {groups.map(([key, label]) => (
              <button key={key} type="button" disabled={tooFine(key)} aria-pressed={granularity === key} onClick={() => setChosen(key)}
                className={`px-3 py-2 text-sm disabled:opacity-30 ${granularity === key ? "bg-brand text-white" : "bg-white"}`}>
                {label}
              </button>
            ))}
          </div>
        </div>
        <label className="flex flex-col text-xs font-semibold">Compare with
          <select value={compare} disabled={preset === "all"} onChange={(e) => setCompare(e.target.value as CompareMode)} className={`${input} !w-52`}>
            <option value="PREVIOUS">Period just before</option>
            <option value="LAST_YEAR">Same dates last year</option>
            <option value="NONE">No comparison</option>
          </select>
        </label>
        <div className="ml-auto flex gap-2">
          <button type="button" onClick={() => setVersion(version + 1)} className={ghost}>Refresh</button>
          <button type="button" onClick={() => window.print()} className={ghost}>Print</button>
        </div>
      </div>

      <p className="my-3 text-sm text-stone-600" aria-live="polite">
        {report && <><b>{longDate(report.from)} – {longDate(report.to)}</b>{report.compareFrom && report.compareTo ? <> compared with {longDate(report.compareFrom)} – {longDate(report.compareTo)}</> : null}</>}
        {loading && <span className="text-stone-400"> · Updating…</span>}
      </p>
      <ErrorNote error={error} />
      {preset === "custom" && !customValid && <ErrorNote error="Choose a start date on or before the end date." />}
      {report?.compareFrom && report.firstOrderDate && report.compareFrom < report.firstOrderDate && (
        <p className="mb-4 rounded-xl border border-stone-300 bg-white px-4 py-2 text-sm">
          ⚠ Your first order was on {longDate(report.firstOrderDate)}, so the comparison period is only partly covered and the changes look larger than they are.
        </p>
      )}
      {report && report.sampleOrders > 0 && (
        <p role="note" className="mb-4 rounded-xl bg-sun px-4 py-2 text-sm font-bold">
          Demo data: includes {count(report.sampleOrders)} SAMPLE orders. This history is invented and is not real sales.
        </p>
      )}

      <div className="mb-4 flex flex-wrap gap-1 border-b border-stone-200 print:hidden" role="tablist">
        {tabs.map(([key, label]) => (
          <button key={key} type="button" role="tab" aria-selected={tab === key} onClick={() => setTab(key)}
            className={`-mb-px border-b-4 px-4 py-2 text-sm font-bold ${tab === key ? "border-brand text-brand" : "border-transparent text-stone-500"}`}>
            {label}
          </button>
        ))}
      </div>

      {report && (
        <div className={loading ? "opacity-60" : ""}>
          {tab === "overview" && <Overview report={report} />}
          {tab === "products" && <Products report={report} />}
          {tab === "customers" && <Customers report={report} />}
          {tab === "when" && <WhenWhere report={report} />}
        </div>
      )}
    </>
  );
}
