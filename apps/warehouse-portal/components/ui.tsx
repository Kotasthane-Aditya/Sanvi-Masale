/* eslint-disable @next/next/no-img-element */
import { useCallback, useEffect, useState } from "react";
import { mediaUrl } from "@/lib/session";
import { statusLabel } from "@/lib/store";

export const panel = "rounded-2xl border border-stone-200 bg-white p-5";
export const button = "rounded-full bg-brand px-4 py-2 text-sm font-bold text-white disabled:opacity-40";
export const ghost = "rounded-full border border-stone-300 bg-white px-4 py-2 text-sm font-bold disabled:opacity-40";
export const input = "w-full rounded-lg border border-stone-300 bg-white px-3 py-2 text-sm";

/** Loads data on mount (and optionally every few seconds) and runs actions that change it. */
export function useData<T>(loader: () => Promise<T>, refreshMs = 0) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    try { setData(await loader()); }
    catch (caught) { setError((caught as Error).message); }
  }, [loader]);

  useEffect(() => {
    void load();
    if (!refreshMs) return;
    const timer = setInterval(() => void load(), refreshMs);
    return () => clearInterval(timer);
  }, [load, refreshMs]);

  async function act(action: () => Promise<unknown>) {
    setBusy(true);
    setError(null);
    try {
      await action();
      await load();
      return true;
    } catch (caught) {
      setError((caught as Error).message);
      await load();
      return false;
    } finally {
      setBusy(false);
    }
  }

  return { data, error, busy, act, reload: load };
}

export function ErrorNote({ error }: { error: string | null }) {
  return error ? <p role="alert" className="mb-4 rounded-lg bg-red-50 px-4 py-3 text-sm text-brand">{error}</p> : null;
}

const tones: Record<string, string> = {
  PLACED: "bg-sun text-stone-900", CONFIRMED: "bg-sky-100 text-sky-900", PICKING: "bg-sky-100 text-sky-900",
  PACKED: "bg-violet-100 text-violet-900", DISPATCHED: "bg-violet-100 text-violet-900",
  DELIVERED: "bg-emerald-100 text-emerald-900", CANCELLED: "bg-stone-200 text-stone-600",
};

export function StatusBadge({ status }: { status: string }) {
  return <span className={`whitespace-nowrap rounded-full px-3 py-1 text-xs font-bold ${tones[status] ?? "bg-stone-100"}`}>{statusLabel[status] ?? status}</span>;
}

export function Thumb({ url, className = "h-12 w-10" }: { url?: string | null; className?: string }) {
  const src = mediaUrl(url);
  return src
    ? <img src={src} alt="" className={`shrink-0 object-contain ${className}`} />
    : <span className={`shrink-0 rounded bg-stone-100 ${className}`} />;
}
