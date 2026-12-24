import Link from "next/link";
import { BuyBox } from "./BuyBox";
import { ProductArt } from "./ProductArt";
import { marathiName, type Product } from "@/lib/catalog";

export function ProductCard({ product }: { product: Product }) {
  return (
    <article className="group flex flex-col overflow-hidden rounded-2xl border border-amber-200 bg-white shadow-sm transition hover:shadow-lg">
      <Link href={`/product?item=${product.slug}`}>
        <ProductArt url={product.images[0]?.url} alt={product.name} className="aspect-square" />
      </Link>
      <div className="flex flex-1 flex-col p-3 sm:p-4">
        <Link href={`/product?item=${product.slug}`} className="font-bold leading-snug hover:text-brand">{product.name}</Link>
        <p className="mb-3 text-sm text-stone-500">{marathiName(product)}</p>
        <div className="mt-auto"><BuyBox product={product} /></div>
      </div>
    </article>
  );
}

export function ProductGrid({ products }: { products: Product[] }) {
  return (
    <div className="grid grid-cols-2 gap-3 sm:gap-5 lg:grid-cols-4">
      {products.map((p) => <ProductCard key={p.id} product={p} />)}
    </div>
  );
}
