"use client";

/* eslint-disable @next/next/no-img-element */
import { useEffect, useState } from "react";
import { AboutFields } from "./AboutFields";
import { Confetti, Modal, ModalHeader } from "./Modal";
import { PackCard, packError, SizePicker, toggleSize, type NewPackDraft } from "./PackFields";
import { ShopPreview } from "./ShopPreview";
import { button, ghost, input } from "../ui";
import { slugFor } from "@/lib/slug";
import { aboutOf, photoProblem, publishSteps, store, type Category, type Product } from "@/lib/store";

const SHOP_URL = (process.env.NEXT_PUBLIC_SHOP_URL || "http://localhost:3000").replace(/\/+$/, "");
const STEPS = ["Photo & name", "Sizes & prices", "Check & publish"];

export function ProductStudio({ categories, products, categoryId, onCategory, onNewCategory, onPublished, onClose }: {
  categories: Category[];
  products: Product[];
  categoryId: string;
  onCategory: (id: string) => void;
  onNewCategory: () => void;
  onPublished: () => void;
  onClose: () => void;
}) {
  const [step, setStep] = useState(0);
  const [name, setName] = useState("");
  const [marathiName, setMarathiName] = useState("");
  const [description, setDescription] = useState("");
  const [about, setAbout] = useState(() => aboutOf({}));
  const [gstRate, setGstRate] = useState("5");
  const [hsnCode, setHsnCode] = useState("0910");
  const [packs, setPacks] = useState<NewPackDraft[]>([]);
  const [photo, setPhoto] = useState<File | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const [photoError, setPhotoError] = useState<string | null>(null);
  const [dragging, setDragging] = useState(false);
  const [saving, setSaving] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [published, setPublished] = useState<Product | null>(null);
  const [leaving, setLeaving] = useState(false);

  useEffect(() => {
    if (!photo) { setPreview(null); return; }
    const url = URL.createObjectURL(photo);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [photo]);

  // "Saved" slugs include the one just published, so it is not reported as a clash afterwards.
  const duplicate = !published && saving === null && name.trim() !== "" && products.some((p) => p.slug === slugFor(name.trim()));
  const ready = [
    name.trim() !== "" && !duplicate && categoryId !== "",
    packs.length > 0 && packs.every((p) => !packError(p)),
    gstRate !== "" && Number(gstRate) >= 0 && Number(gstRate) <= 100,
  ];
  const dirty = !published && (name !== "" || photo !== null || packs.length > 0);
  const category = categories.find((c) => c.id === categoryId);

  // Unsaved work is only thrown away by the Discard button; Esc or × again means keep editing.
  const close = () => {
    if (saving !== null) return;
    if (dirty) setLeaving(!leaving);
    else onClose();
  };

  function choosePhoto(file: File | undefined) {
    if (!file) return;
    const refused = photoProblem(file);
    setPhotoError(refused);
    if (refused) return;
    setPhoto(file);
  }

  const setPack = (grams: number, key: string, value: string) =>
    setPacks((all) => all.map((p) => (p.grams === grams ? { ...p, [key]: value } : p)));
  const previewPacks = packs.map((p) => ({ label: `${p.grams} g`, mrp: p.mrp, price: p.price }));

  async function publish() {
    setError(null);
    setSaving(0);
    try {
      const product = await store.publishProduct({
        name: name.trim(), slug: slugFor(name.trim()), marathiName: marathiName.trim(), categoryId, description: description.trim(),
        gstRate: Number(gstRate), hsnCode: hsnCode.trim(), photo, about,
        packs: packs.map((p) => ({ grams: p.grams, mrp: Number(p.mrp), price: Number(p.price), stock: Number(p.stock) })),
      }, setSaving);
      setPublished(product);
      onPublished();
    } catch (caught) {
      setError((caught as Error).message);
    } finally {
      setSaving(null);
    }
  }

  function another() {
    setStep(0); setName(""); setMarathiName(""); setDescription(""); setAbout(aboutOf({})); setPacks([]); setPhoto(null); setPublished(null);
  }

  return (
    <Modal label="Add a product" onClose={close} className="max-w-5xl">
      <ModalHeader title="Product studio" subtitle="Create a new pack for your shop" onClose={close} />

      {published ? (
        <div className="relative grid items-center gap-6 p-8 md:grid-cols-[1fr_18rem]">
          <Confetti />
          <div className="text-center md:text-left">
            <p className="pop text-6xl" aria-hidden>🎉</p>
            <p className="mt-2 text-2xl font-extrabold text-brand">{published.name} is in your shop</p>
            <p className="mt-1 text-sm text-stone-600">{packs.length} pack size(s) in {category?.name}.</p>
            <div className="relative mt-5 flex flex-wrap justify-center gap-3 md:justify-start">
              <a href={`${SHOP_URL}/product?item=${published.slug}`} target="_blank" rel="noreferrer" className={button}>See it in the shop ↗</a>
              <button type="button" className={ghost} onClick={another}>Add another</button>
              <button type="button" className={ghost} onClick={onClose}>Done</button>
            </div>
          </div>
          <ShopPreview photo={preview} name={published.name} marathiName={marathiName} packs={previewPacks} />
        </div>
      ) : (
        <div className="grid gap-6 p-4 sm:p-6 md:grid-cols-[1fr_17rem]">
          <div className="min-w-0">
            <ol className="mb-5 flex gap-2">
              {STEPS.map((title, i) => (
                <li key={title} className="flex-1">
                  <button type="button" disabled={saving !== null || ready.slice(0, i).includes(false)} onClick={() => setStep(i)}
                    aria-current={step === i ? "step" : undefined} className="w-full text-left disabled:opacity-40">
                    <span className={`block h-1.5 rounded-full ${i <= step ? "bg-brand" : "bg-stone-200"}`} />
                    <span className={`mt-1 block text-xs font-bold ${i === step ? "text-brand" : "text-stone-500"}`}>{i + 1}. {title}</span>
                  </button>
                </li>
              ))}
            </ol>

            {step === 0 && (
              <div className="space-y-4">
                <label onDragOver={(e) => { e.preventDefault(); setDragging(true); }} onDragLeave={() => setDragging(false)}
                  onDrop={(e) => { e.preventDefault(); setDragging(false); choosePhoto(e.dataTransfer.files[0]); }}
                  className={`flex cursor-pointer items-center gap-4 rounded-2xl border-2 border-dashed p-4 transition focus-within:border-brand ${dragging ? "scale-[1.02] border-brand bg-red-50" : "border-stone-300 bg-white hover:border-brand"}`}>
                  {preview ? <img src={preview} alt="Chosen product photo" className="pop h-24 w-20 object-contain" />
                    : <span className="flex h-24 w-20 items-center justify-center text-4xl" aria-hidden>📸</span>}
                  <span>
                    <span className="block font-bold">{preview ? "Looking good! Drop another to change it" : "Drop the pack photo here"}</span>
                    <span className="block text-sm text-stone-500">or click to choose · PNG, JPG or WebP, up to 2 MB</span>
                    {!preview && <span className="block text-xs text-stone-500">Optional. A cut-out with no background looks best.</span>}
                  </span>
                  <input type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" onChange={(e) => { choosePhoto(e.target.files?.[0]); e.target.value = ""; }} />
                </label>
                {photoError && <p role="alert" className="text-sm text-brand">{photoError}</p>}
                <div className="grid gap-3 sm:grid-cols-2">
                  <label className="text-sm font-bold">Product name
                    <input maxLength={200} value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Thecha Masala" className={`${input} mt-1`} />
                  </label>
                  <label className="text-sm font-bold">मराठी नाव <span className="font-normal text-stone-500">(Marathi name)</span>
                    <input maxLength={200} lang="mr" value={marathiName} onChange={(e) => setMarathiName(e.target.value)} placeholder="ठेचा मसाला" className={`${input} mt-1`} />
                  </label>
                </div>
                {duplicate && <p role="alert" className="text-sm text-brand">A product with this name already exists.</p>}
                <div>
                  <p className="text-sm font-bold">Which shelf?</p>
                  <div className="mt-2 flex flex-wrap gap-2">
                    {categories.map((c) => (
                      <button key={c.id} type="button" aria-pressed={c.id === categoryId} onClick={() => onCategory(c.id)}
                        className={`rounded-full border px-4 py-2 text-sm font-semibold ${c.id === categoryId ? "border-brand bg-brand text-white" : "border-stone-300 bg-white"}`}>
                        {c.id === categoryId && "✓ "}{c.name}
                      </button>
                    ))}
                    <button type="button" onClick={onNewCategory} className="rounded-full border-2 border-dashed border-brand/50 px-4 py-1.5 text-sm font-bold text-brand">+ New category</button>
                  </div>
                </div>
                <label className="block text-sm font-bold">Tell customers about it <span className="font-normal text-stone-500">(optional)</span>
                  <textarea rows={2} maxLength={500} value={description} onChange={(e) => setDescription(e.target.value)} placeholder="What is it for? What makes it special?" className={`${input} mt-1`} />
                </label>
                <details className="rounded-2xl bg-white p-4">
                  <summary className="cursor-pointer text-sm font-bold">Ingredients, how to use, storage</summary>
                  <div className="mt-3"><AboutFields values={about} onChange={setAbout} /></div>
                </details>
              </div>
            )}

            {step === 1 && (
              <div className="space-y-4">
                <div>
                  <p className="text-sm font-bold">Tap the sizes you sell</p>
                  <SizePicker selected={packs.map((p) => p.grams)} onToggle={(grams) => setPacks((all) => toggleSize(all, grams))} />
                </div>
                {packs.length === 0 && <p className="rounded-2xl bg-white p-6 text-center text-sm text-stone-500">Pick at least one size to set its price.</p>}
                {packs.map((pack) => (
                  <PackCard key={pack.grams} title={`${pack.grams} g`} grams={pack.grams} values={{ mrp: pack.mrp, price: pack.price, stock: pack.stock }}
                    onChange={(key, value) => setPack(pack.grams, key, value)} />
                ))}
              </div>
            )}

            {step === 2 && (
              <div className="space-y-4">
                <ul className="space-y-2 rounded-2xl bg-white p-4 text-sm">
                  <li>✅ <b>{name}</b> {marathiName && `· ${marathiName}`} on the <b>{category?.name}</b> shelf</li>
                  <li>{photo ? "✅ Photo added" : "⚠️ No photo. The shop shows “No image” until you add one."}</li>
                  {packs.map((p) => <li key={p.grams}>✅ {p.grams} g at ₹{p.price} (MRP ₹{p.mrp}) · {p.stock} in stock{Number(p.stock) === 0 && " — will show as out of stock"}</li>)}
                </ul>
                <details className="rounded-2xl bg-white p-4 text-sm">
                  <summary className="cursor-pointer font-bold">Tax details · GST {gstRate || "?"}%, HSN {hsnCode || "none"}</summary>
                  <div className="mt-3 grid grid-cols-2 gap-3">
                    <label className="text-xs font-bold">GST % (included in price)
                      <input type="number" min={0} max={100} step="0.01" value={gstRate} onChange={(e) => setGstRate(e.target.value)} className={`${input} mt-1`} />
                    </label>
                    <label className="text-xs font-bold">HSN code
                      <input maxLength={20} value={hsnCode} onChange={(e) => setHsnCode(e.target.value)} className={`${input} mt-1`} />
                    </label>
                  </div>
                </details>
                {saving !== null && (
                  <ul className="space-y-1 text-sm" aria-live="polite">
                    {publishSteps.map((title, i) => (
                      <li key={title} className={i > saving ? "text-stone-400" : i === saving ? "animate-pulse font-bold" : "text-emerald-700"}>
                        {i < saving ? "✓" : i === saving ? "●" : "○"} {title}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )}

            {error && <p role="alert" className="mt-4 rounded-lg bg-red-50 px-3 py-2 text-sm text-brand">{error}</p>}
            {leaving ? (
              <div role="alert" className="mt-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-sun px-4 py-3 text-sm font-bold">
                Discard this product?
                <span className="flex gap-2">
                  <button type="button" className={ghost} onClick={() => setLeaving(false)}>Keep editing</button>
                  <button type="button" className={button} onClick={onClose}>Discard</button>
                </span>
              </div>
            ) : (
              <div className="mt-5 flex justify-between gap-3">
                <button type="button" className={ghost} disabled={saving !== null} onClick={() => (step === 0 ? close() : setStep(step - 1))}>{step === 0 ? "Cancel" : "← Back"}</button>
                {step < 2
                  ? <button type="button" className={`${button} !px-6`} disabled={!ready[step]} onClick={() => setStep(step + 1)}>Next →</button>
                  : <button type="button" className={`${button} !px-6 !py-3 !text-base`} disabled={saving !== null || ready.includes(false)} onClick={() => void publish()}>{saving !== null ? "Publishing…" : "🚀 Publish to shop"}</button>}
              </div>
            )}
          </div>

          <aside className="hidden md:block">
            <p className="mb-2 text-xs font-bold uppercase tracking-wide text-stone-500">Live shop preview</p>
            <ShopPreview photo={preview} name={name} marathiName={marathiName} packs={previewPacks} />
          </aside>
        </div>
      )}
    </Modal>
  );
}
