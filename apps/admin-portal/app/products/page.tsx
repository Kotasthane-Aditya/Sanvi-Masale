"use client";

import { useCallback, useState } from "react";
import { CategoryDialog } from "@/components/products/CategoryDialog";
import { EditProduct } from "@/components/products/EditProduct";
import { ProductStudio } from "@/components/products/ProductStudio";
import { button, ErrorNote, input, panel, Thumb, useData } from "@/components/ui";
import { store, type Category, type Product, type Variant } from "@/lib/store";

function PriceRow({ variant, busy, onSave }: { variant: Variant; busy: boolean; onSave: (mrp: number, price: number) => void }) {
  const [mrp, setMrp] = useState(String(variant.price.mrp));
  const [price, setPrice] = useState(String(variant.price.sellingPrice));
  const changed = Number(mrp) !== Number(variant.price.mrp) || Number(price) !== Number(variant.price.sellingPrice);
  return (
    <form onSubmit={(e) => { e.preventDefault(); onSave(Number(mrp), Number(price)); }} className="flex flex-wrap items-center gap-2 text-sm">
      <span className="w-14 shrink-0 font-bold">{variant.title}{variant.status !== "ACTIVE" && <span className="block text-xs font-normal text-stone-500">off sale</span>}</span>
      <label className="flex items-center gap-1 text-xs text-stone-500">MRP<input type="number" min="1" step="0.01" required value={mrp} onChange={(e) => setMrp(e.target.value)} className={`${input} !w-16 !py-1 sm:!w-20`} /></label>
      <label className="flex items-center gap-1 text-xs text-stone-500">Price<input type="number" min="1" step="0.01" required value={price} onChange={(e) => setPrice(e.target.value)} className={`${input} !w-16 !py-1 sm:!w-20`} /></label>
      {changed && <button disabled={busy} className={`${button} !px-3 !py-1 !text-xs`}>Save</button>}
    </form>
  );
}

function ShelfTile({ name, items, photos, active, onClick }: { name: string; items: number; photos: string[]; active: boolean; onClick: () => void }) {
  return (
    <button onClick={onClick} aria-pressed={active}
      className={`flex w-52 shrink-0 flex-col items-start rounded-2xl border-2 p-3 text-left transition hover:-translate-y-0.5 hover:shadow-md ${active ? "border-brand bg-red-50" : "border-stone-200 bg-white"}`}>
      <span className="flex h-16 items-end">
        {photos.length === 0 ? <span className="text-4xl" aria-hidden>🌿</span>
          : photos.map((url, i) => <Thumb key={url} url={url} className={`h-16 w-12 ${i ? "-ml-4" : ""} ${i === 1 ? "rotate-6" : i === 2 ? "rotate-12" : ""}`} />)}
      </span>
      <span className="mt-2 font-bold text-brand">{name}</span>
      <span className="text-xs text-stone-500">{items === 0 ? "Empty shelf" : `${items} product(s)`}{active && " · showing"}</span>
    </button>
  );
}

export default function ProductsPage() {
  const loader = useCallback(async () => {
    const [products, categories] = await Promise.all([store.products(), store.categories()]);
    return { products, categories: categories.filter((c: Category) => c.status === "ACTIVE") };
  }, []);
  const { data, error, busy, act, reload } = useData(loader);
  const [search, setSearch] = useState("");
  const [shelf, setShelf] = useState("");
  const [studio, setStudio] = useState(false);
  const [newCategory, setNewCategory] = useState(false);
  const [categoryId, setCategoryId] = useState("");
  const [editing, setEditing] = useState("");
  const [notice, setNotice] = useState("");
  const edited = data?.products.find((p) => p.id === editing);

  const shown = data?.products.filter((p) => (!shelf || p.categoryId === shelf) && p.name.toLowerCase().includes(search.toLowerCase())) ?? [];

  function addProduct(category = shelf) {
    setCategoryId(category);
    setStudio(true);
  }

  return (
    <>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-extrabold text-brand">Products</h1>
        <button onClick={() => addProduct()} className={`${button} !px-6 !py-3 !text-base shadow-lg transition hover:-translate-y-0.5 hover:shadow-xl`}>✨ Add product</button>
      </div>
      <ErrorNote error={error} />
      {notice && <p role="status" className="pop mb-4 rounded-lg bg-emerald-100 px-4 py-3 text-sm font-bold text-emerald-900">✓ {notice}</p>}

      <div className="mb-5 flex gap-3 overflow-x-auto pb-2">
        {data && (
          <ShelfTile name="All products" items={data.products.length} active={shelf === ""} onClick={() => setShelf("")}
            photos={data.categories.flatMap((c) => data.products.find((p) => p.categoryId === c.id && p.images[0])?.images[0]?.url ?? []).slice(0, 3)} />
        )}
        {data?.categories.map((c) => {
          const items = data.products.filter((p) => p.categoryId === c.id);
          return (
            <ShelfTile key={c.id} name={c.name} items={items.length} active={shelf === c.id} onClick={() => setShelf(shelf === c.id ? "" : c.id)}
              photos={items.flatMap((p) => p.images[0]?.url ?? []).slice(0, 3)} />
          );
        })}
        <button onClick={() => setNewCategory(true)}
          className="flex w-44 shrink-0 flex-col items-center justify-center rounded-2xl border-2 border-dashed border-brand/40 bg-white/60 p-3 font-bold text-brand transition hover:-translate-y-0.5 hover:border-brand hover:bg-white">
          <span className="text-4xl leading-none" aria-hidden>+</span>
          <span className="mt-1 text-sm">New category</span>
        </button>
      </div>

      {studio && data && (
        <ProductStudio categories={data.categories} products={data.products} categoryId={categoryId} onCategory={setCategoryId}
          onNewCategory={() => setNewCategory(true)} onPublished={() => void reload()} onClose={() => setStudio(false)} />
      )}
      {newCategory && data && (
        <CategoryDialog categories={data.categories} onClose={() => setNewCategory(false)}
          onCreated={(c) => { setCategoryId(c.id); void reload(); }}
          onAddProduct={(c) => { setNewCategory(false); addProduct(c.id); }} />
      )}

      {edited && data && (
        <EditProduct key={edited.id} product={edited} products={data.products} categories={data.categories}
          onClose={() => setEditing("")} onFailed={() => void reload()}
          onSaved={(name) => { setEditing(""); setNotice(`Saved your changes to ${name}.`); void reload(); }} />
      )}

      <input aria-label="Search products" placeholder="Search products…" value={search} onChange={(e) => setSearch(e.target.value)} className={`${input} mb-4 max-w-sm`} />

      <div className="grid grid-cols-1 gap-3 xl:grid-cols-2">
        {shown.map((product: Product) => (
          <article key={product.id} className={`${panel} flex gap-4 !p-4`}>
            <div className="flex w-20 shrink-0 flex-col items-center gap-2">
              <Thumb url={product.images[0]?.url} className="h-28 w-20" />
              <label className="cursor-pointer text-xs font-bold text-brand underline">Change photo
                <input type="file" accept="image/png,image/jpeg,image/webp" className="sr-only"
                  onChange={(e) => { const file = e.target.files?.[0]; if (file) void act(() => store.setPhoto(product, file)); e.target.value = ""; }} />
              </label>
            </div>
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <h2 className="font-bold">{product.name}</h2>
                  <p className="text-xs text-stone-500">{product.categoryName} · {product.status === "ACTIVE" ? "Visible in shop" : "Hidden from shop"}</p>
                </div>
                <div className="flex items-center gap-3 text-xs font-bold">
                  <button disabled={busy} className="rounded-full bg-brand px-4 py-1 text-white" onClick={() => { setNotice(""); setEditing(product.id); }}>✎ Edit</button>
                  <button disabled={busy} className="underline" onClick={() => void act(() => store.setProductStatus(product, product.status === "ACTIVE" ? "INACTIVE" : "ACTIVE"))}>
                    {product.status === "ACTIVE" ? "Hide" : "Show"}
                  </button>
                  <button disabled={busy} className="text-brand underline" onClick={() => { if (window.confirm(`Delete ${product.name}?`)) void act(() => store.deleteProduct(product.id)); }}>Delete</button>
                </div>
              </div>
              <div className="mt-3 space-y-2">
                {[...product.variants].sort((a, b) => parseFloat(a.title) - parseFloat(b.title)).map((v) => (
                  <PriceRow key={`${v.id}-${v.version}`} variant={v} busy={busy} onSave={(mrp, price) => void act(() => store.updatePrice(v, mrp, price))} />
                ))}
                {product.variants.length === 0 && <p className="text-xs text-stone-500">No pack sizes, so this product cannot be sold yet.</p>}
              </div>
            </div>
          </article>
        ))}
      </div>
      {data && shown.length === 0 && <p className="p-8 text-center text-sm text-stone-500">No products found.</p>}
    </>
  );
}
