import { api } from './session';

export type Variant = {
  id: string;
  sku: string;
  title: string;
  price: { mrp: number; sellingPrice: number; discountPercent: number };
  inStock: boolean;
};

export type Product = {
  id: string;
  categoryId: string;
  categoryName?: string | null;
  name: string;
  slug: string;
  description?: string | null;
  brand?: string | null;
  specifications: Record<string, unknown>;
  variants: Variant[];
  images: Array<{ id: string; url: string; altText?: string | null }>;
};

export type CategoryNode = { id: string; name: string; slug: string; description?: string | null };

export type PageResponse<T> = { content: T[]; page: number; totalElements: number; totalPages: number };

export const catalog = {
  categories: () => api<CategoryNode[]>('/api/v1/catalog/categories'),
  products: (params: Record<string, string | undefined> = {}) => {
    const query = new URLSearchParams();
    Object.entries(params).forEach(([key, value]) => { if (value) query.set(key, value); });
    return api<PageResponse<Product>>(`/api/v1/catalog/products?${query}`);
  },
  product: (idOrSlug: string) => api<Product>(`/api/v1/catalog/products/${encodeURIComponent(idOrSlug)}`),
};

export const marathiName = (product: Product) => String(product.specifications?.marathiName ?? '');

/** Smallest pack first. */
export const packs = (product: Product) =>
  [...product.variants].sort((a, b) => parseFloat(a.title) - parseFloat(b.title) || a.title.localeCompare(b.title));
