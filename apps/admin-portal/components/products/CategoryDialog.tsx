"use client";

import { useState } from "react";
import { Confetti, Modal, ModalHeader } from "./Modal";
import { button, ghost, input } from "../ui";
import { slugFor } from "@/lib/slug";
import { store, type Category } from "@/lib/store";

const ideas = [["🥭", "Pickles"], ["🫓", "Papad"], ["🥜", "Chutney Powders"], ["🌶️", "Whole Spices"], ["🍲", "Instant Mixes"], ["🎁", "Gift Packs"]];

export function CategoryDialog({ categories, onClose, onCreated, onAddProduct }: {
  categories: Category[];
  onClose: () => void;
  onCreated: (category: Category) => void;
  /** Offered after saving, to fill the new category straight away. */
  onAddProduct: (category: Category) => void;
}) {
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState<Category | null>(null);
  const clean = name.trim();
  const taken = categories.some((c) => c.name.toLowerCase() === clean.toLowerCase() || c.slug === slugFor(clean));
  const unused = ideas.filter(([, idea]) => !categories.some((c) => c.name.toLowerCase() === idea.toLowerCase()));

  async function save(event: React.FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const category = await store.createCategory(clean, slugFor(clean), categories.length);
      setSaved(category);
      onCreated(category);
    } catch (caught) {
      setError((caught as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal label="New category" onClose={onClose} className="max-w-lg">
      <ModalHeader title="New category" subtitle="A new shelf in your shop" onClose={onClose} />
      {saved ? (
        <div className="relative space-y-3 px-6 py-10 text-center">
          <Confetti />
          <p className="pop text-6xl" aria-hidden>🎉</p>
          <p className="text-xl font-extrabold text-brand">{saved.name} is ready</p>
          <p className="text-sm text-stone-600">It is already in the shop. Add a product so it has a picture.</p>
          <div className="relative flex justify-center gap-3 pt-2">
            <button type="button" className={button} onClick={() => onAddProduct(saved)}>Add its first product</button>
            <button type="button" className={ghost} onClick={onClose}>Done</button>
          </div>
        </div>
      ) : (
        <form onSubmit={save} className="space-y-4 p-6">
          <label className="block text-sm font-bold">What is it called?
            <input autoFocus required maxLength={150} value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Pickles" className={`${input} mt-1 !py-3 !text-lg`} />
          </label>
          {unused.length > 0 && (
            <div>
              <p className="text-xs font-semibold text-stone-500">Or start from an idea</p>
              <div className="mt-2 flex flex-wrap gap-2">
                {unused.map(([icon, idea]) => (
                  <button key={idea} type="button" onClick={() => setName(idea)}
                    className={`rounded-full border px-3 py-1.5 text-sm font-semibold transition hover:-translate-y-0.5 ${clean === idea ? "border-brand bg-brand text-white" : "border-stone-300 bg-white"}`}>
                    <span aria-hidden>{icon} </span>{idea}
                  </button>
                ))}
              </div>
            </div>
          )}
          <div>
            <p className="text-xs font-semibold text-stone-500">How customers will see it</p>
            <div className="mt-2 flex items-center gap-4 rounded-2xl border-2 border-brand/20 bg-white p-3">
              <span className="flex h-20 w-16 items-center justify-center rounded-xl bg-radial from-white via-cream to-amber-100 text-3xl" aria-hidden>
                {ideas.find(([, idea]) => idea === clean)?.[0] ?? "🌿"}
              </span>
              <span>
                <span className="block text-lg font-bold text-brand">{clean || "Category name"}</span>
                <span className="block text-sm text-stone-600">0 products</span>
              </span>
            </div>
          </div>
          {(taken || error) && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-brand">{error ?? "You already have this category."}</p>}
          <div className="flex justify-end gap-3">
            <button type="button" className={ghost} onClick={onClose}>Cancel</button>
            <button className={button} disabled={busy || !clean || taken}>{busy ? "Saving…" : "Create category"}</button>
          </div>
        </form>
      )}
    </Modal>
  );
}
