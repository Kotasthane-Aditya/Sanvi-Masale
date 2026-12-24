"use client";

/* eslint-disable @next/next/no-img-element */
import { useEffect, useState } from "react";
import { AboutFields } from "./AboutFields";
import { Modal, ModalHeader } from "./Modal";
import { PackCard, packError, SizePicker, toggleSize, type NewPackDraft } from "./PackFields";
import { ShopPreview } from "./ShopPreview";
import { button, ghost, input } from "../ui";
import { mediaUrl } from "@/lib/session";
import { aboutOf, photoProblem, store, type Category, type Product, type Variant } from "@/lib/store";

type Row = { mrp: string; price: string; onSale: boolean };

const asRow = (v: Variant): Row => ({ mrp: String(v.price.mrp), price: String(v.price.sellingPrice), onSale: v.status === "ACTIVE" });
const marathiOf = (p: Product) => String(p.specifications?.marathiName ?? "");

/**
 * Everything about one product on a single screen. Only what differs from the saved product is sent,
 * so after a failed save `product` is reloaded and saving again sends just what is still missing.
 */
export function EditProduct({ product, products, categories, onSaved, onFailed, onClose }: {
  product: Product;
  products: Product[];
  categories: Category[];
  onSaved: (name: string) => void;
  onFailed: () => void;
  onClose: () => void;
}) {
  const [name, setName] = useState(product.name);
  const [marathiName, setMarathiName] = useState(marathiOf(product));
  const [categoryId, setCategoryId] = useState(product.categoryId);
  const [description, setDescription] = useState(product.description ?? "");
  const [about, setAbout] = useState(() => aboutOf(product.specifications));
  const [gstRate, setGstRate] = useState(String(product.gstRate));
  const [hsnCode, setHsnCode] = useState(product.hsnCode ?? "");
  const [rows, setRows] = useState<Record<string, Row>>({});
  const [added, setAdded] = useState<NewPackDraft[]>([]);
  const [photo, setPhoto] = useState<File | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const [photoError, setPhotoError] = useState<string | null>(null);
  const [dragging, setDragging] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [leaving, setLeaving] = useState(false);

  useEffect(() => {
    if (!photo) { setPreview(null); return; }
    const url = URL.createObjectURL(photo);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [photo]);

  const variants = [...product.variants].sort((a, b) => parseFloat(a.title) - parseFloat(b.title));
  const rowOf = (v: Variant) => rows[v.id] ?? asRow(v);
  const setRow = (v: Variant, change: Partial<Row>) => setRows((all) => ({ ...all, [v.id]: { ...(all[v.id] ?? asRow(v)), ...change } }));
  const newPacks = added.filter((p) => !variants.some((v) => v.title === `${p.grams} g`));

  const detailsChanged = name.trim() !== product.name || marathiName.trim() !== marathiOf(product) || categoryId !== product.categoryId
    || description.trim() !== (product.description ?? "") || Object.entries(aboutOf(product.specifications)).some(([key, was]) => about[key as keyof typeof about].trim() !== was.trim()) || Number(gstRate) !== Number(product.gstRate) || hsnCode.trim() !== (product.hsnCode ?? "");
  const changedVariants = variants.filter((v) => {
    const row = rowOf(v);
    return Number(row.mrp) !== Number(v.price.mrp) || Number(row.price) !== Number(v.price.sellingPrice) || row.onSale !== (v.status === "ACTIVE");
  });
  const dirty = detailsChanged || changedVariants.length > 0 || newPacks.length > 0 || photo !== null;

  const duplicate = products.some((p) => p.id !== product.id && p.name.trim().toLowerCase() === name.trim().toLowerCase());
  const noneOnSale = product.status === "ACTIVE" && newPacks.length === 0 && !variants.some((v) => rowOf(v).onSale);
  const taxProblem = gstRate === "" || Number(gstRate) < 0 || Number(gstRate) > 100 ? "GST must be between 0 and 100."
    : hsnCode.trim() !== "" && !/^\d{4,8}$/.test(hsnCode.trim()) ? "The HSN code must be 4 to 8 digits."
      : Number(gstRate) > 0 && hsnCode.trim() === "" ? "An HSN code is needed when GST is above 0." : null;
  const problem = name.trim() === "" ? "The product needs a name."
    : duplicate ? "Another product already has this name."
      : changedVariants.some((v) => packError(rowOf(v))) || newPacks.some(packError) ? "Fix the prices marked above."
        : noneOnSale ? "Keep at least one size on sale, or use Hide to take the whole product off the shop."
          : taxProblem;

  // Unsaved work is only thrown away by the Discard button; Esc or × again means keep editing.
  const close = () => {
    if (saving) return;
    if (dirty) setLeaving(!leaving);
    else onClose();
  };

  function choosePhoto(file: File | undefined) {
    if (!file) return;
    const refused = photoProblem(file);
    setPhotoError(refused);
    if (!refused) setPhoto(file);
  }

  async function save() {
    setError(null);
    setSaving(true);
    try {
      await store.saveProduct(product, {
        details: detailsChanged ? {
          name: name.trim(), marathiName: marathiName.trim(), categoryId, description: description.trim(),
          gstRate: Number(gstRate), hsnCode: hsnCode.trim(), about,
        } : null,
        variants: changedVariants.map((v) => {
          const row = rowOf(v);
          return { variant: v, mrp: Number(row.mrp), price: Number(row.price), onSale: row.onSale };
        }),
        newPacks: newPacks.map((p) => ({ grams: p.grams, mrp: Number(p.mrp), price: Number(p.price), stock: Number(p.stock) })),
        photo,
      });
      onSaved(name.trim());
    } catch (caught) {
      setError(`${(caught as Error).message} Some changes may already be saved. Check, then save again.`);
      onFailed();
    } finally {
      setSaving(false);
    }
  }

  const shownPhoto = preview ?? mediaUrl(product.images[0]?.url) ?? null;
  const previewPacks = [
    ...variants.filter((v) => rowOf(v).onSale).map((v) => ({ label: v.title, mrp: rowOf(v).mrp, price: rowOf(v).price })),
    ...newPacks.map((p) => ({ label: `${p.grams} g`, mrp: p.mrp, price: p.price })),
  ].sort((a, b) => parseFloat(a.label) - parseFloat(b.label));

  return (
    <Modal label={`Edit ${product.name}`} onClose={close} className="max-w-5xl">
      <ModalHeader title={`Edit ${product.name}`} subtitle={product.status === "ACTIVE" ? "Visible in your shop" : "Hidden from your shop"} onClose={close} />
      <div className="grid gap-6 p-4 sm:p-6 md:grid-cols-[1fr_17rem]">
        <div className="min-w-0 space-y-4">
          <label onDragOver={(e) => { e.preventDefault(); setDragging(true); }} onDragLeave={() => setDragging(false)}
            onDrop={(e) => { e.preventDefault(); setDragging(false); choosePhoto(e.dataTransfer.files[0]); }}
            className={`flex cursor-pointer items-center gap-4 rounded-2xl border-2 border-dashed p-4 transition focus-within:border-brand ${dragging ? "scale-[1.02] border-brand bg-red-50" : "border-stone-300 bg-white hover:border-brand"}`}>
            {shownPhoto ? <img src={shownPhoto} alt="Product photo" className="h-24 w-20 object-contain" />
              : <span className="flex h-24 w-20 items-center justify-center text-4xl" aria-hidden>📸</span>}
            <span>
              <span className="block font-bold">{photo ? "New photo ready. Save to use it" : "Drop a new photo to replace it"}</span>
              <span className="block text-sm text-stone-500">or click to choose · PNG, JPG or WebP, up to 2 MB</span>
            </span>
            <input type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" onChange={(e) => { choosePhoto(e.target.files?.[0]); e.target.value = ""; }} />
          </label>
          {photoError && <p role="alert" className="text-sm text-brand">{photoError}</p>}

          <div className="grid gap-3 sm:grid-cols-2">
            <label className="text-sm font-bold">Product name
              <input maxLength={200} value={name} onChange={(e) => setName(e.target.value)} className={`${input} mt-1`} />
            </label>
            <label className="text-sm font-bold">मराठी नाव <span className="font-normal text-stone-500">(Marathi name)</span>
              <input maxLength={200} lang="mr" value={marathiName} onChange={(e) => setMarathiName(e.target.value)} className={`${input} mt-1`} />
            </label>
          </div>

          <div>
            <p className="text-sm font-bold">Which shelf?</p>
            <div className="mt-2 flex flex-wrap gap-2">
              {categories.map((c) => (
                <button key={c.id} type="button" aria-pressed={c.id === categoryId} onClick={() => setCategoryId(c.id)}
                  className={`rounded-full border px-4 py-2 text-sm font-semibold ${c.id === categoryId ? "border-brand bg-brand text-white" : "border-stone-300 bg-white"}`}>
                  {c.id === categoryId && "✓ "}{c.name}
                </button>
              ))}
            </div>
          </div>

          <label className="block text-sm font-bold">Tell customers about it <span className="font-normal text-stone-500">(optional)</span>
            <textarea rows={2} maxLength={5000} value={description} onChange={(e) => setDescription(e.target.value)} className={`${input} mt-1`} />
          </label>
          <AboutFields values={about} onChange={setAbout} />

          <div className="space-y-4">
            <p className="text-sm font-bold">Sizes and prices</p>
            {variants.map((v) => {
              const row = rowOf(v);
              return (
                <PackCard key={v.id} title={v.title} grams={parseFloat(v.title) || 0} values={{ mrp: row.mrp, price: row.price }}
                  onChange={(key, value) => setRow(v, { [key]: value })}
                  action={
                    <label className="flex cursor-pointer items-center gap-1.5 font-bold">
                      <input type="checkbox" className="accent-brand" checked={row.onSale} onChange={(e) => setRow(v, { onSale: e.target.checked })} />
                      On sale
                    </label>
                  } />
              );
            })}
            <div>
              <p className="text-sm text-stone-500">Add another size</p>
              <SizePicker selected={newPacks.map((p) => p.grams)} taken={variants.map((v) => parseFloat(v.title))}
                onToggle={(grams) => setAdded((all) => toggleSize(all, grams))} />
            </div>
            {newPacks.map((p) => (
              <PackCard key={p.grams} title={`${p.grams} g · new`} grams={p.grams} values={{ mrp: p.mrp, price: p.price, stock: p.stock }}
                onChange={(key, value) => setAdded((all) => all.map((x) => (x.grams === p.grams ? { ...x, [key]: value } : x)))} />
            ))}
            <p className="text-xs text-stone-500">To change how many packs are in stock, use the Stock page.</p>
          </div>

          <details className="rounded-2xl bg-white p-4 text-sm">
            <summary className="cursor-pointer font-bold">Tax details · GST {gstRate || "?"}%, HSN {hsnCode || "none"}</summary>
            <div className="mt-3 grid grid-cols-2 gap-3">
              <label className="text-xs font-bold">GST % (included in price)
                <input type="number" min={0} max={100} step="0.01" value={gstRate} onChange={(e) => setGstRate(e.target.value)} className={`${input} mt-1`} />
              </label>
              <label className="text-xs font-bold">HSN code
                <input maxLength={8} value={hsnCode} onChange={(e) => setHsnCode(e.target.value)} className={`${input} mt-1`} />
              </label>
            </div>
          </details>
        </div>

        <aside className="hidden md:block">
          <div className="sticky top-4">
            <p className="mb-2 text-xs font-bold uppercase tracking-wide text-stone-500">Live shop preview</p>
            <ShopPreview photo={shownPhoto} name={name} marathiName={marathiName} packs={previewPacks} />
          </div>
        </aside>
      </div>

      <footer className="sticky bottom-0 border-t border-stone-200 bg-cream px-4 py-3 sm:px-6">
        {error && <p role="alert" className="mb-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-brand">{error}</p>}
        {leaving ? (
          <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-sun px-4 py-2 text-sm font-bold">
            Discard your changes?
            <span className="flex gap-2">
              <button type="button" className={ghost} onClick={() => setLeaving(false)}>Keep editing</button>
              <button type="button" className={button} onClick={onClose}>Discard</button>
            </span>
          </div>
        ) : (
          <div className="flex flex-wrap items-center justify-between gap-3">
            <button type="button" className={ghost} disabled={saving} onClick={close}>Cancel</button>
            <span className="flex flex-wrap items-center gap-3">
              {dirty && problem && <span role="alert" className="text-sm text-brand">{problem}</span>}
              <button type="button" className={`${button} !px-6`} disabled={saving || !dirty || problem !== null} onClick={() => void save()}>
                {saving ? "Saving…" : "Save changes"}
              </button>
            </span>
          </div>
        )}
      </footer>
    </Modal>
  );
}
