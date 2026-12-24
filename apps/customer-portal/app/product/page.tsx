"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { BuyBox } from "@/components/BuyBox";
import { ProductArt } from "@/components/ProductArt";
import { ProductGrid } from "@/components/ProductCard";
import { catalog, marathiName, packs, type Product } from "@/lib/catalog";
import { storeName } from "@/lib/brand";
import { ApiError } from "@/lib/session";

const ABOUT = [["ingredients", "Ingredients"], ["howToUse", "How to use"], ["storage", "Storage and shelf life"]];

/** The product's story and facts. Only what has been filled in for it is shown. */
function About({ product }: { product: Product }) {
  const texts = [
    ["", product.description?.trim() ?? ""],
    ...ABOUT.map(([key, title]) => [title, String(product.specifications?.[key] ?? "").trim()]),
  ].filter(([, text]) => text);
  const facts = [
    ["Category", product.categoryName],
    ["Pack sizes", packs(product).map((v) => v.title).join(", ")],
    ["Marathi name", marathiName(product)],
    ["Brand", product.brand],
  ].filter(([, value]) => value);

  return (
    <section className="mt-10 rounded-3xl border border-amber-200 bg-white p-6 sm:p-8">
      <h2 className="text-2xl font-extrabold text-brand">About this product</h2>
      <div className={`mt-4 grid gap-8 ${texts.length > 0 ? "md:grid-cols-[1.6fr_1fr]" : ""}`}>
        {texts.length > 0 && (
          <div className="min-w-0 space-y-5 break-words">
            {texts.map(([title, text]) => (
              <div key={title || "description"}>
                {title && <h3 className="font-bold">{title}</h3>}
                <p className="whitespace-pre-line leading-7 text-stone-700">{text}</p>
              </div>
            ))}
          </div>
        )}
        <dl className="h-fit divide-y divide-amber-100 rounded-2xl bg-cream px-4 text-sm">
          {facts.map(([label, value]) => (
            <div key={label} className="flex justify-between gap-4 py-3">
              <dt className="text-stone-500">{label}</dt>
              <dd className="text-right font-semibold">{value}</dd>
            </div>
          ))}
        </dl>
      </div>
    </section>
  );
}

function Note({ children }: { children: React.ReactNode }) {
  return (
    <main className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6">
      <p className="rounded-2xl border border-dashed border-stone-300 bg-white p-10 text-center">{children}</p>
    </main>
  );
}

function ProductDetail({ item }: { item: string }) {
  const [product, setProduct] = useState<Product | null>(null);
  const [problem, setProblem] = useState<"missing" | "failed" | null>(item ? null : "missing");
  const [related, setRelated] = useState<Product[]>([]);

  useEffect(() => {
    if (!item) return;
    let current = true;
    catalog.product(item).then((found) => {
      if (!current) return;
      setProduct(found);
      document.title = `${found.name} | ${storeName}`;
      catalog.products({ categoryId: found.categoryId, size: "20", sort: "oldest" })
        .then((r) => { if (current) setRelated(r.content.filter((p) => p.id !== found.id).slice(0, 4)); })
        .catch(() => undefined);
    }).catch((caught) => {
      // Only "no such product" is a missing page; anything else is a problem on our side.
      if (current) setProblem(caught instanceof ApiError && caught.status >= 400 && caught.status < 500 ? "missing" : "failed");
    });
    return () => { current = false; };
  }, [item]);

  if (problem === "missing") return <Note>We could not find that product. <Link href="/catalog" className="font-bold text-brand underline">See all masale</Link></Note>;
  if (problem === "failed") return <Note><span role="alert">This product could not be loaded. Please refresh in a moment.</span></Note>;
  if (!product) return <Note>Loading…</Note>;

  return (
    <main className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6">
      <Link href="/catalog" className="text-sm font-bold text-brand">← All Masale</Link>
      <div className="mt-4 grid gap-8 md:grid-cols-2">
        <ProductArt url={product.images[0]?.url} alt={product.name} className="h-[28rem] rounded-3xl border border-amber-200" />
        <div>
          <p className="text-sm font-semibold uppercase tracking-wide text-gold">{product.categoryName}</p>
          <h1 className="mt-1 text-4xl font-extrabold">{product.name}</h1>
          <p className="text-xl text-brand">{marathiName(product)}</p>
          <div className="mt-6 rounded-2xl border border-amber-200 bg-white p-5"><BuyBox product={product} large /></div>
        </div>
      </div>
      <About product={product} />
      {related.length > 0 && (
        <section className="mt-12">
          <h2 className="mb-5 text-2xl font-extrabold text-brand">You may also like</h2>
          <ProductGrid products={related} />
        </section>
      )}
    </main>
  );
}

export default function ProductPage() {
  return (
    <Suspense fallback={<Note>Loading…</Note>}>
      <ProductFromAddress />
    </Suspense>
  );
}

function ProductFromAddress() {
  const item = useSearchParams().get("item") ?? "";
  // A new product starts from a clean page.
  return <ProductDetail key={item} item={item} />;
}
