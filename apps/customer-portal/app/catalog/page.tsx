import Link from "next/link";
import { ProductGrid } from "@/components/ProductCard";
import { catalog, type CategoryNode, type Product } from "@/lib/catalog";

export const dynamic = "force-dynamic";

export default async function CatalogPage({ searchParams }: { searchParams: Promise<{ categoryId?: string; q?: string; sort?: string }> }) {
  const { categoryId, q, sort = "oldest" } = await searchParams;
  let failed = false;
  const [categories, products] = await Promise.all([
    catalog.categories().catch(() => [] as CategoryNode[]),
    catalog.products({ categoryId, q, sort, size: "100" }).then((r) => r.content).catch(() => { failed = true; return [] as Product[]; }),
  ]);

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
      {failed ? (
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
