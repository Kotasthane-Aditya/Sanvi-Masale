"use client";

import { useEffect, useRef, type ReactNode } from "react";

/** A native modal dialog: it traps focus, closes on Esc and dims the page behind it. */
export function Modal({ label, onClose, children, className = "" }: {
  label: string; onClose: () => void; children: ReactNode; className?: string;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current;
    dialog?.showModal();
    return () => dialog?.close();
  }, []);
  return (
    // Browsers may close a dialog despite a cancelled Esc (on a repeat press, or two windows at once).
    // So Esc is handled at the key press, and a dialog closed behind React's back is reopened.
    <dialog ref={ref} aria-label={label} onCancel={(e) => { e.preventDefault(); onClose(); }}
      onKeyDown={(e) => { if (e.key === "Escape") { e.preventDefault(); onClose(); } }}
      onClose={() => { if (ref.current && !ref.current.open) ref.current.showModal(); }}
      className={`modal m-auto max-h-[92vh] w-[calc(100%-1.5rem)] overflow-y-auto rounded-3xl bg-cream p-0 text-stone-900 shadow-2xl backdrop:bg-stone-900/60 ${className}`}>
      {children}
    </dialog>
  );
}

export function ModalHeader({ title, subtitle, onClose }: { title: string; subtitle: string; onClose: () => void }) {
  return (
    <header className="flex items-start justify-between gap-4 bg-gradient-to-r from-brand-dark to-brand px-6 py-4 text-white">
      <div>
        <h2 className="text-xl font-extrabold">{title}</h2>
        <p className="text-sm text-white/80">{subtitle}</p>
      </div>
      <button type="button" onClick={onClose} aria-label="Close" className="rounded-full bg-white/15 px-3 py-1 text-lg leading-none hover:bg-white/30">×</button>
    </header>
  );
}

/** A burst of falling spice-coloured flecks. Hidden for people who ask for less motion. */
export function Confetti() {
  const colors = ["#d71920", "#ffe600", "#d9a020", "#a50f15", "#008a5a"];
  return (
    <div aria-hidden className="confetti pointer-events-none absolute inset-0 overflow-hidden">
      {Array.from({ length: 36 }, (_, i) => (
        <span key={i} style={{ left: `${(i * 37) % 100}%`, background: colors[i % colors.length], animationDelay: `${(i % 9) * 0.08}s` }} />
      ))}
    </div>
  );
}
