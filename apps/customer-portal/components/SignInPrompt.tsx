import Link from "next/link";

export function SignInPrompt({ text }: { text: string }) {
  return (
    <div className="mt-6 rounded-2xl border border-dashed border-stone-300 bg-white p-10 text-center">
      <p className="font-semibold">{text}</p>
      <Link href="/account" className="mt-4 inline-block rounded-full bg-brand px-6 py-2.5 text-sm font-bold text-white">Sign in / Create account</Link>
    </div>
  );
}
