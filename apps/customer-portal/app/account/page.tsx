"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { clearSession, getStoredUser, login, register, type SessionUser } from "@/lib/session";

const field = "mt-1 w-full rounded-lg border border-stone-300 px-3 py-2";

export default function AccountPage() {
  const router = useRouter();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [creating, setCreating] = useState(false);
  const [form, setForm] = useState({ email: "", password: "", firstName: "", lastName: "" });
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => { setUser(getStoredUser()); }, []);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      if (creating) await register({ ...form, lastName: form.lastName || undefined });
      else await login(form.email, form.password);
      router.push("/catalog");
    } catch (caught) {
      setError((caught as Error).message);
      setBusy(false);
    }
  }

  const input = (key: keyof typeof form, label: string, type = "text", required = true) => (
    <label className="block text-sm font-semibold">{label}
      <input type={type} required={required} value={form[key]} onChange={(e) => setForm({ ...form, [key]: e.target.value })} className={field} />
    </label>
  );

  return (
    <main className="mx-auto w-full max-w-md px-4 py-10">
      <h1 className="text-3xl font-extrabold text-brand">{user ? "My account" : creating ? "Create account" : "Sign in"}</h1>
      {user ? (
        <div className="mt-6 rounded-2xl border border-amber-200 bg-white p-6">
          <p className="text-lg font-bold">{[user.firstName, user.lastName].filter(Boolean).join(" ")}</p>
          <p className="text-sm text-stone-500">{user.email}</p>
          <div className="mt-5 flex flex-wrap gap-3">
            <Link href="/orders" className="rounded-full bg-brand px-5 py-2 text-sm font-bold text-white">My orders</Link>
            <button onClick={() => { clearSession(); setUser(null); }} className="rounded-full border border-stone-300 px-5 py-2 text-sm font-bold">Sign out</button>
          </div>
        </div>
      ) : (
        <form onSubmit={submit} className="mt-6 space-y-4 rounded-2xl border border-amber-200 bg-white p-6">
          {creating && <div className="grid grid-cols-2 gap-3">{input("firstName", "First name")}{input("lastName", "Last name", "text", false)}</div>}
          {input("email", "Email", "email")}
          {input("password", "Password", "password")}
          {creating && <p className="text-xs text-stone-500">8 or more characters with an uppercase letter, a lowercase letter and a number.</p>}
          {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-brand">{error}</p>}
          <button disabled={busy} className="w-full rounded-full bg-brand py-3 font-bold text-white disabled:opacity-50">
            {busy ? "Please wait…" : creating ? "Create account" : "Sign in"}
          </button>
          <button type="button" onClick={() => { setCreating(!creating); setError(null); }} className="w-full text-sm font-semibold text-brand underline">
            {creating ? "I already have an account" : "New here? Create an account"}
          </button>
        </form>
      )}
    </main>
  );
}
