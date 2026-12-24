import { input } from "../ui";
import { aboutFields, type About } from "@/lib/store";

/** Optional facts for the "About this product" section in the shop. An empty one is not shown there. */
export function AboutFields({ values, onChange }: { values: About; onChange: (values: About) => void }) {
  return (
    <div className="space-y-3">
      {aboutFields.map(({ key, label, hint }) => (
        <label key={key} className="block text-sm font-bold">{label} <span className="font-normal text-stone-500">(optional)</span>
          <textarea rows={2} maxLength={500} value={values[key]} onChange={(e) => onChange({ ...values, [key]: e.target.value })} placeholder={hint} className={`${input} mt-1`} />
        </label>
      ))}
    </div>
  );
}
