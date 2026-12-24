"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { SignInPrompt } from "@/components/SignInPrompt";
import { cartApi, type Cart } from "@/lib/cart";
import { checkoutApi, type Address, type CheckoutOptions, type Order } from "@/lib/checkout";
import { getStoredAccessToken, money } from "@/lib/session";
import { useLiveCart } from "@/lib/use-live-cart";

const emptyAddress = { label: "Home", fullName: "", phone: "", line1: "", line2: "", city: "", state: "Maharashtra", postalCode: "" };
const card = "rounded-2xl border border-amber-200 bg-white p-5";

export default function CheckoutPage() {
  const [signedIn, setSignedIn] = useState<boolean | null>(null);
  const [cart, setCart] = useState<Cart | null>(null);
  const [options, setOptions] = useState<CheckoutOptions | null>(null);
  const [addresses, setAddresses] = useState<Address[]>([]);
  const [addressId, setAddressId] = useState("");
  const [form, setForm] = useState(emptyAddress);
  const [adding, setAdding] = useState(false);
  const [placed, setPlaced] = useState<Order | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // Reused on retry so a repeated click cannot create a second order.
  const idempotencyKey = useRef<string | null>(null);

  useEffect(() => {
    const token = Boolean(getStoredAccessToken());
    setSignedIn(token);
    if (!token) return;
    Promise.all([cartApi.get(), checkoutApi.options(), checkoutApi.addresses()])
      .then(([c, o, a]) => {
        setCart(c);
        setOptions(o);
        setAddresses(a);
        setAddressId((a.find((x) => x.isDefault) ?? a[0])?.id ?? "");
        setAdding(a.length === 0);
      })
      .catch((caught: Error) => setError(caught.message));
  }, []);

  const repriced = useLiveCart(setCart, cart, busy || !signedIn || placed !== null);

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setError(null);
    try { await action(); }
    catch (caught) { setError((caught as Error).message); }
    finally { setBusy(false); }
  }

  const saveAddress = (event: React.FormEvent) => {
    event.preventDefault();
    void run(async () => {
      const created = await checkoutApi.createAddress({ ...form, line2: form.line2 || null, isDefault: true });
      setAddresses(await checkoutApi.addresses());
      setAddressId(created.id);
      setAdding(false);
      setForm(emptyAddress);
    });
  };

  const placeOrder = () => void run(async () => {
    idempotencyKey.current ??= crypto.randomUUID();
    try {
      setPlaced(await checkoutApi.placeOrder(addressId, options!.paymentMethods[0], idempotencyKey.current, subtotal + shipping));
    } catch (caught) {
      idempotencyKey.current = null;
      // A price or stock change is the usual reason, so show the cart as it is now.
      setCart(await cartApi.get());
      throw caught;
    }
    await cartApi.get();
  });

  const input = (key: keyof typeof emptyAddress, label: string, extra: React.InputHTMLAttributes<HTMLInputElement> = {}, wide = false) => (
    <label className={`text-xs font-semibold ${wide ? "sm:col-span-2" : ""}`}>{label}
      <input required value={form[key]} onChange={(e) => setForm({ ...form, [key]: e.target.value })} className="mt-1 w-full rounded-lg border border-stone-300 px-3 py-2 text-sm font-normal" {...extra} />
    </label>
  );

  const subtotal = Number(cart?.subtotal ?? 0);
  const shipping = options && subtotal < Number(options.freeShippingThreshold) ? Number(options.flatShippingFee) : 0;

  if (placed) {
    return (
      <main className="mx-auto w-full max-w-lg px-4 py-12 text-center">
        <div className={card}>
          <p className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-emerald-100 text-3xl text-emerald-700">✓</p>
          <h1 className="mt-4 text-2xl font-extrabold text-brand">Order placed!</h1>
          <p className="mt-2 font-mono text-sm">{placed.orderNumber}</p>
          <p className="mt-2">Pay <b>{money(placed.grandTotal)}</b> in cash when it arrives.</p>
          <div className="mt-6 flex justify-center gap-3">
            <Link href="/orders" className="rounded-full bg-brand px-5 py-2.5 text-sm font-bold text-white">Track order</Link>
            <Link href="/catalog" className="rounded-full border border-stone-300 px-5 py-2.5 text-sm font-bold">Keep shopping</Link>
          </div>
        </div>
      </main>
    );
  }

  return (
    <main className="mx-auto w-full max-w-5xl px-4 py-8 sm:px-6">
      <h1 className="text-3xl font-extrabold text-brand">Checkout</h1>
      {signedIn === false && <SignInPrompt text="Sign in to check out." />}
      {error && <p role="alert" className="mt-4 rounded-lg bg-red-50 px-4 py-3 text-sm text-brand">{error}</p>}
      {repriced && !error && <p role="status" className="mt-4 rounded-lg bg-amber-100 px-4 py-3 text-sm font-semibold">Prices have been updated. Your cart now shows today&apos;s prices.</p>}
      {signedIn && cart && (cart.items.length === 0 ? (
        <p className={`mt-6 text-center ${card}`}>Your cart is empty. <Link href="/catalog" className="font-bold text-brand underline">Shop masale</Link></p>
      ) : (
        <div className="mt-6 grid gap-6 lg:grid-cols-[1.5fr_1fr]">
          <div className="space-y-5">
            <section className={card}>
              <div className="flex items-center justify-between">
                <h2 className="text-lg font-bold">Delivery address</h2>
                {addresses.length > 0 && <button onClick={() => setAdding(!adding)} className="text-sm font-bold text-brand underline">{adding ? "Cancel" : "Add new"}</button>}
              </div>
              <div className="mt-3 space-y-2">
                {addresses.map((a) => (
                  <label key={a.id} className={`flex cursor-pointer gap-3 rounded-xl border p-3 text-sm ${addressId === a.id ? "border-brand bg-red-50" : "border-stone-200"}`}>
                    <input type="radio" name="address" checked={addressId === a.id} onChange={() => setAddressId(a.id)} className="mt-1 accent-brand" />
                    <span><b>{a.fullName}</b> · {a.phone}<br />{[a.line1, a.line2, a.city, a.state].filter(Boolean).join(", ")} {a.postalCode}</span>
                  </label>
                ))}
              </div>
              {adding && (
                <form onSubmit={saveAddress} className="mt-4 grid gap-3 sm:grid-cols-2">
                  {input("fullName", "Full name", { maxLength: 120 })}
                  {input("phone", "Mobile number", { inputMode: "tel", pattern: "[0-9+ ]{10,15}" })}
                  {input("line1", "House / street", { maxLength: 200 }, true)}
                  {input("line2", "Area / landmark (optional)", { required: false, maxLength: 200 }, true)}
                  {input("city", "City", { maxLength: 100 })}
                  {input("postalCode", "PIN code", { inputMode: "numeric", pattern: "[1-9][0-9]{5}" })}
                  {input("state", "State", { maxLength: 100 }, true)}
                  <button disabled={busy} className="rounded-full bg-brand py-2.5 text-sm font-bold text-white sm:col-span-2">Save address</button>
                </form>
              )}
            </section>
            <section className={card}>
              <h2 className="text-lg font-bold">Payment</h2>
              <p className="mt-2 text-sm">
                {options?.paymentMethods.includes("COD") ? "Cash on delivery" : "Ordering is currently closed: no payment method is enabled."}
              </p>
            </section>
          </div>
          <aside className={`h-fit ${card}`}>
            <h2 className="text-lg font-bold">Order summary</h2>
            <ul className="mt-3 divide-y divide-stone-100 text-sm">
              {cart.items.map((i) => (
                <li key={i.itemId} className="flex justify-between gap-2 py-2">
                  <span>{i.productName} ({i.variantTitle}) × {i.quantity}{!i.available && <span className="block text-xs font-bold text-brand">Not available any more</span>}</span>
                  <b>{money(i.lineTotal)}</b>
                </li>
              ))}
            </ul>
            <dl className="mt-3 space-y-1 border-t border-stone-200 pt-3 text-sm">
              <div className="flex justify-between"><dt>Subtotal</dt><dd>{money(subtotal)}</dd></div>
              <div className="flex justify-between"><dt>Delivery</dt><dd>{shipping ? money(shipping) : "Free"}</dd></div>
              <div className="flex justify-between text-lg font-extrabold"><dt>Total</dt><dd>{money(subtotal + shipping)}</dd></div>
            </dl>
            {shipping > 0 && <p className="mt-1 text-xs text-emerald-700">Free delivery on orders of {money(options!.freeShippingThreshold)} or more.</p>}
            {cart.items.some((i) => !i.available) && (
              <p role="alert" className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-brand">
                Something in your cart is not available. <Link href="/cart" className="font-bold underline">Go to your cart</Link> to remove it, then order.
              </p>
            )}
            <button disabled={busy || !addressId || adding || !options?.paymentMethods.length || cart.items.some((i) => !i.available)} onClick={placeOrder}
              className="mt-5 w-full rounded-full bg-brand py-3 font-bold text-white disabled:opacity-40">
              {busy ? "Please wait…" : "Place order"}
            </button>
          </aside>
        </div>
      ))}
    </main>
  );
}
