/* eslint-disable @next/next/no-img-element */
import { storeName } from "@/lib/brand";

export function Logo({ className = "h-14" }: { className?: string }) {
  return <img src="/brand/logo.png" alt={storeName} className={`w-auto ${className}`} />;
}
