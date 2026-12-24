"use client";

/* eslint-disable @next/next/no-img-element */
import Link from "next/link";
import { useEffect, useState } from "react";
import { ProductGrid } from "@/components/ProductCard";
import { ProductArt } from "@/components/ProductArt";
import { catalog, type CategoryNode, type Product } from "@/lib/catalog";

export default function HomePage() {
  const [data, setData] = useState<{ categories: CategoryNode[]; products: Product[] } | null>(null);
  const [failed, setFailed] = useState(false);
  const categories = data?.categories ?? [];
  const products = data?.products ?? [];

  useEffect(() => {
    Promise.all([catalog.categories(), catalog.products({ size: "100", sort: "oldest" })])
      .then(([c, p]) => setData({ categories: c, products: p.content }))
      .catch(() => setFailed(true));
  }, []);

  return (
    <main>
      <section className="overflow-hidden bg-sun">
        <div className="mx-auto grid w-full max-w-6xl items-end gap-6 px-4 sm:px-6 md:grid-cols-[1.3fr_0.7fr]">
          <div className="self-center py-12">
            <p className="text-lg font-semibold">अस्सल महाराष्ट्रीयन चवीष्ट मसाले</p>
            <h1 className="mt-2 text-4xl font-extrabold leading-tight text-brand sm:text-6xl">महाराष्ट्रीयन मसाले</h1>
            <p className="mt-4 max-w-lg text-lg">The real taste of a Maharashtrian kitchen: Goda, Kala, Kanda Lasun and more, delivered to your door.</p>
            <div className="mt-6 flex flex-wrap items-center gap-4">
              <Link href="/catalog" className="rounded-full bg-brand px-7 py-3 font-bold text-white shadow-lg hover:bg-brand-dark">Shop all masale</Link>
              <span className="text-sm font-semibold">Cash on delivery available</span>
            </div>
          </div>
          <div className="relative flex justify-center">
            <img src="/brand/premium-quality.png" alt="100% premium quality guaranteed" className="absolute right-0 top-6 w-28 sm:w-36" />
            <img src="/brand/mascot.webp" alt="" className="h-80 w-auto sm:h-[30rem]" />
          </div>
        </div>
      </section>
      <div className="h-3 bg-brand" />

      <div className="mx-auto w-full max-w-6xl px-4 sm:px-6">
        {!data && !failed && <p className="mt-10 text-center text-stone-500">Loading our masale…</p>}
        {failed && <p className="mt-10 rounded-xl bg-red-50 p-6 text-center text-brand">Our products could not be loaded. Please refresh in a moment.</p>}

        {categories.length > 0 && (
          <section className="mt-10 grid gap-4 sm:grid-cols-3">
            {categories.map((category) => {
              const first = products.find((p) => p.categoryId === category.id);
              return (
                <Link key={category.id} href={`/catalog?categoryId=${category.id}`} className="group flex items-center gap-4 rounded-2xl border-2 border-brand/20 bg-white p-3 hover:border-brand">
                  <ProductArt url={first?.images[0]?.url} alt="" className="h-28 w-24 shrink-0 rounded-xl" />
                  <span>
                    <span className="block text-lg font-bold text-brand">{category.name}</span>
                    <span className="block text-sm text-stone-600">{products.filter((p) => p.categoryId === category.id).length} products</span>
                  </span>
                </Link>
              );
            })}
          </section>
        )}

        {categories.map((category) => {
          const items = products.filter((p) => p.categoryId === category.id);
          return items.length === 0 ? null : (
            <section key={category.id} className="mt-12">
              <div className="mb-5 flex items-end justify-between gap-3 border-b-4 border-sun pb-2">
                <h2 className="text-2xl font-extrabold text-brand sm:text-3xl">{category.name}</h2>
                <Link href={`/catalog?categoryId=${category.id}`} className="text-sm font-bold text-brand-dark">View all →</Link>
              </div>
              <ProductGrid products={items} />
            </section>
          );
        })}
      </div>
    </main>
  );
}
