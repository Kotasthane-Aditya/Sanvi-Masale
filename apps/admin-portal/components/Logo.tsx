/* eslint-disable @next/next/no-img-element */
import { asset, storeName } from "@/lib/brand";

export function Logo({ className = "h-14" }: { className?: string }) {
  return <img src={asset("/brand/logo.png")} alt={storeName} className={`w-auto ${className}`} />;
}
