"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { ProductGrid } from "@/components/ProductCard";
import { catalog, type CategoryNode, type Product } from "@/lib/catalog";

type Query = { categoryId?: string; q?: string; sort: string };

export default function CatalogPage() {
  return (
    <Suspense>
      <CatalogFromAddress />
    </Suspense>
  );
}

function CatalogFromAddress() {
  const params = useSearchParams();
  return <Catalog categoryId={params.get("categoryId") ?? undefined} q={params.get("q") ?? undefined} sort={params.get("sort") ?? "oldest"} />;
}

function Catalog({ categoryId, q, sort }: Query) {
  const [categories, setCategories] = useState<CategoryNode[]>([]);
  const [result, setResult] = useState<{ key: string; products: Product[]; failed: boolean } | null>(null);
  const key = JSON.stringify([categoryId, q, sort]);
  // The last answer is only shown for the search it belongs to.
  const loading = result?.key !== key;
  const products = loading ? [] : result.products;
  const failed = !loading && result.failed;

  useEffect(() => { catalog.categories().then(setCategories).catch(() => undefined); }, []);
  useEffect(() => {
    let current = true;
    catalog.products({ categoryId, q, sort, size: "100" })
      .then((r) => { if (current) setResult({ key, products: r.content, failed: false }); })
      .catch(() => { if (current) setResult({ key, products: [], failed: true }); });
    return () => { current = false; };
  }, [key, categoryId, q, sort]);

  const chip = (label: string, id?: string) => (
    <Link key={id ?? "all"} href={id ? `/catalog?categoryId=${id}` : "/catalog"}
      className={`rounded-full border px-4 py-2 text-sm font-semibold ${categoryId === id ? "border-brand bg-brand text-white" : "border-stone-300 bg-white"}`}>
      {label}
    </Link>
  );

  return (
    <main className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6">
      <h1 className="text-3xl font-extrabold text-brand">All Masale</h1>
      <form action="/catalog" className="mt-4 flex gap-2">
        {categoryId && <input type="hidden" name="categoryId" value={categoryId} />}
        <input name="q" defaultValue={q} key={q ?? ""} placeholder="Search masale, powders…" aria-label="Search products" className="w-full max-w-md rounded-full border border-stone-300 bg-white px-5 py-2.5" />
        <button className="rounded-full bg-brand px-6 py-2.5 text-sm font-bold text-white">Search</button>
      </form>
      <div className="my-5 flex flex-wrap gap-2">
        {chip("All")}
        {categories.map((c) => chip(c.name, c.id))}
      </div>
      {loading ? (
        <p className="p-6 text-center text-stone-500">Loading…</p>
      ) : failed ? (
        <p role="alert" className="rounded-xl bg-red-50 p-6 text-center text-brand">Our products could not be loaded. Please refresh in a moment.</p>
      ) : products.length === 0 ? (
        <p className="rounded-2xl border border-dashed border-stone-300 bg-white p-10 text-center">
          No products found. <Link href="/catalog" className="font-bold text-brand underline">Show all</Link>
        </p>
      ) : (
        <ProductGrid products={products} />
      )}
    </main>
  );
}
