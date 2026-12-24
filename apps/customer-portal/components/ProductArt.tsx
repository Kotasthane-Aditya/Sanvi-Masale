/* eslint-disable @next/next/no-img-element */
import { mediaUrl } from "@/lib/session";

/** A product pack cutout on a soft spotlight. */
export function ProductArt({ url, alt, className = "" }: { url?: string | null; alt: string; className?: string }) {
  const src = mediaUrl(url);
  return (
    <div className={`flex items-center justify-center bg-radial from-white via-cream to-amber-100 p-4 ${className}`}>
      {src ? (
        <img src={src} alt={alt} className="h-full w-full object-contain drop-shadow-xl transition duration-300 group-hover:scale-105" />
      ) : (
        <span className="text-sm text-stone-400">No image</span>
      )}
    </div>
  );
}
