"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { api } from "@/lib/session";

type HealthResponse = {
  status: string;
  application: string;
  version: string;
  environment: string;
  timestamp: string;
  database: { status: string; latencyMs: number; message: string };
  flyway: { status: string; appliedMigrations: number; currentVersion: string | null };
};

export default function HealthPage() {
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [checking, setChecking] = useState(true);

  const check = useCallback(() => {
    setChecking(true);
    api<HealthResponse>("/api/v1/health")
      .then(setHealth)
      .catch(() => setHealth(null))
      .finally(() => setChecking(false));
  }, []);
  useEffect(check, [check]);

  return (
      <main className="mx-auto w-full max-w-4xl flex-1 px-4 py-16 sm:px-6">
        <p className="text-xs font-semibold uppercase tracking-[0.2em] text-emerald-700">Platform status</p>
        <h1 className="mt-3 text-4xl font-serif">System health</h1>

        {checking ? (
          <p className="mt-8 text-sm text-stone-500">Checking…</p>
        ) : health ? (
          <div className="mt-8 space-y-6">
            <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-stone-300 bg-white p-6">
              <span className={`h-3 w-3 rounded-full ${health.status === "UP" ? "bg-emerald-500" : "bg-red-500"}`} />
              <span className="text-lg font-semibold">API {health.status}</span>
              <span className="text-sm text-stone-500">
                {health.application} v{health.version} · {health.environment}
              </span>
            </div>

            <div className="overflow-hidden rounded-2xl border border-stone-300 bg-white">
              <div className="divide-y divide-stone-100">
                <div className="flex flex-col gap-1 p-5 sm:flex-row sm:items-center sm:justify-between">
                  <p className="font-semibold">Database</p>
                  <p className="text-sm text-stone-600">
                    {health.database.status} · {health.database.latencyMs} ms · {health.database.message}
                  </p>
                </div>
                <div className="flex flex-col gap-1 p-5 sm:flex-row sm:items-center sm:justify-between">
                  <p className="font-semibold">Flyway</p>
                  <p className="text-sm text-stone-600">
                    {health.flyway.status} · {health.flyway.appliedMigrations} applied · current version{" "}
                    {health.flyway.currentVersion ?? "none"}
                  </p>
                </div>
                <div className="flex flex-col gap-1 p-5 sm:flex-row sm:items-center sm:justify-between">
                  <p className="font-semibold">Checked at</p>
                  <p className="text-sm text-stone-600">{new Date(health.timestamp).toLocaleString()}</p>
                </div>
              </div>
            </div>

            <div className="flex flex-wrap gap-3">
              <Link href="/" className="rounded-full border border-stone-300 bg-white px-5 py-3 text-sm font-semibold">
                Back to overview
              </Link>
              <button onClick={check} className="rounded-full bg-stone-900 px-5 py-3 text-sm font-semibold text-white">
                Refresh
              </button>
            </div>
          </div>
        ) : (
          <div className="mt-8 rounded-2xl border border-red-200 bg-red-50 p-6 text-red-800">
            <p className="text-lg font-semibold">The API is unreachable.</p>
            <p className="mt-2 text-sm">Please try again in a minute.</p>
          </div>
        )}
      </main>
  );
}
