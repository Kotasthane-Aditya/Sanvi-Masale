import { api } from './session';

export type Order = {
  orderNumber: string;
  status: string;
  grandTotal: number;
  paymentStatus: string;
  shippingAddress: Record<string, string | null>;
  items: Array<{ variantId: string; sku: string; name: string; variantTitle: string; quantity: number; lineTotal: number }>;
  statusHistory: Array<{ toStatus: string; actorType: string; reason: string | null; createdAt: string }>;
  placedAt: string;
  courierName?: string | null;
  trackingNumber?: string | null;
};
export type StaffOrder = { customerName: string; customerEmail: string; order: Order };

export type StockRow = {
  variantId: string;
  sku: string;
  productName: string;
  variantTitle: string;
  imageUrl: string | null;
  onHand: number;
  reserved: number;
  available: number;
  reorderLevel: number;
  lowStock: boolean;
};

export type Dashboard = {
  orderValue: number;
  collected: number;
  totalOrders: number;
  customers: number;
  activeProducts: number;
  ordersByStatus: Record<string, number>;
  topProducts: Array<{ name: string; quantity: number; sales: number }>;
  lowStock: StockRow[];
};

export type Customer = { name: string; email: string; orders: number; orderValue: number };

export type Category = { id: string; name: string; slug: string; status: string; sortOrder: number };

export type Variant = {
  id: string;
  sku: string;
  title: string;
  attributes: Record<string, string>;
  price: { mrp: number; sellingPrice: number };
  status: string;
  version: number;
};

export type Product = {
  id: string;
  categoryId: string;
  categoryName: string;
  name: string;
  slug: string;
  status: string;
  version: number;
  description: string | null;
  brand: string | null;
  gstRate: number;
  hsnCode: string | null;
  gstInclusive: boolean;
  specifications: Record<string, unknown>;
  variants: Variant[];
  images: Array<{ id: string; url: string }>;
};

export const aboutFields = [
  { key: 'ingredients', label: 'Ingredients', hint: 'As printed on the pack label' },
  { key: 'howToUse', label: 'How to use', hint: 'When to add it, and how much' },
  { key: 'storage', label: 'Storage and shelf life', hint: 'As printed on the pack label' },
] as const;
export type About = Record<(typeof aboutFields)[number]['key'], string>;
export const aboutOf = (specifications: Record<string, unknown>) =>
  Object.fromEntries(aboutFields.map(({ key }) => [key, String(specifications?.[key] ?? '')])) as About;

/** Marathi name and About texts live in the product's specifications; empty ones are left out. */
const specificationsWith = (existing: Record<string, unknown>, marathiName: string, about: About) => {
  const result = { ...existing };
  for (const [key, value] of Object.entries({ marathiName, ...about })) {
    if (value.trim()) result[key] = value.trim();
    else delete result[key];
  }
  return result;
};

export type NewPack = { grams: number; mrp: number; price: number; stock: number };
export type NewProduct = {
  name: string; slug: string; marathiName: string; categoryId: string; description: string;
  gstRate: number; hsnCode: string; packs: NewPack[]; photo: File | null; about: About;
};
export type ProductChanges = {
  details: {
    name: string; marathiName: string; categoryId: string; description: string; gstRate: number; hsnCode: string; about: About;
  } | null;
  variants: Array<{ variant: Variant; mrp: number; price: number; onSale: boolean }>;
  newPacks: NewPack[];
  photo: File | null;
};
/** Why a chosen picture cannot be used, or null when it can. */
export const photoProblem = (file: File) =>
  !['image/png', 'image/jpeg', 'image/webp'].includes(file.type) ? 'Use a PNG, JPG or WebP picture.'
    : file.size > 2 * 1024 * 1024 ? 'That picture is over 2 MB. Choose a smaller one.' : null;
export const publishSteps = ['Saving the product', 'Adding pack sizes and stock', 'Uploading the photo', 'Putting it in the shop'];

const send = <T>(path: string, method: string, body?: unknown) =>
  api<T>(path, { method, body: body === undefined ? undefined : JSON.stringify(body) });

export const store = {
  dashboard: () => api<Dashboard>('/api/v1/admin/dashboard'),
  customers: () => api<Customer[]>('/api/v1/admin/customers'),
  orders: () => api<StaffOrder[]>('/api/v1/admin/orders'),
  confirmOrder: (n: string) => send<StaffOrder>(`/api/v1/admin/orders/${n}/confirm`, 'POST'),
  cancelOrder: (n: string, reason: string) => send<StaffOrder>(`/api/v1/admin/orders/${n}/cancel`, 'POST', { reason }),

  stock: () => api<StockRow[]>('/api/v1/inventory'),
  receiveStock: (id: string, quantity: number, note?: string) => send<StockRow[]>(`/api/v1/inventory/${id}/receive`, 'POST', { quantity, note }),
  countStock: (id: string, onHand: number, reorderLevel: number, note?: string) =>
    send<StockRow[]>(`/api/v1/inventory/${id}`, 'PUT', { onHand, reorderLevel, note }),

  categories: () => api<Category[]>('/api/v1/admin/catalog/categories'),
  createCategory: (name: string, slug: string, sortOrder: number) =>
    send<Category>('/api/v1/admin/catalog/categories', 'POST', { name, slug, sortOrder, status: 'ACTIVE' }),
  products: () => api<{ content: Product[] }>('/api/v1/admin/catalog/products?size=100').then((r) => r.content),
  product: (id: string) => api<Product>(`/api/v1/admin/catalog/products/${id}`),
  createProduct: (body: Record<string, unknown>) => send<Product>('/api/v1/admin/catalog/products', 'POST', body),
  setProductStatus: (p: { id: string; version: number }, status: string) =>
    send<Product>(`/api/v1/admin/catalog/products/${p.id}/status`, 'PATCH', { status, version: p.version }),
  deleteProduct: (id: string) => send<void>(`/api/v1/admin/catalog/products/${id}`, 'DELETE'),
  addVariant: (productId: string, body: Record<string, unknown>) =>
    send<Variant>(`/api/v1/admin/catalog/products/${productId}/variants`, 'POST', body),
  updatePrice: (v: Variant, mrp: number, sellingPrice: number) =>
    send<Variant>(`/api/v1/admin/catalog/variants/${v.id}`, 'PUT', {
      sku: v.sku, title: v.title, attributes: v.attributes, status: v.status, version: v.version, mrp, sellingPrice,
    }),

  /** A new pack size that is on sale, with its opening stock. */
  async addPack(product: { id: string; slug: string }, pack: NewPack) {
    const variant = await store.addVariant(product.id, {
      sku: `SAN-${product.slug.toUpperCase().slice(0, 40)}-${pack.grams}`,
      title: `${pack.grams} g`, attributes: { weight: `${pack.grams} g` },
      mrp: pack.mrp, sellingPrice: pack.price, status: 'ACTIVE',
    });
    if (pack.stock > 0) await store.receiveStock(variant.id, pack.stock);
  },

  /**
   * Saves an edited product. Sizes go first, because a product in the shop must keep one on sale.
   * The web address (slug) stays as it was, so existing links keep working after a rename.
   */
  async saveProduct(product: Product, changes: ProductChanges) {
    for (const pack of changes.newPacks) await store.addPack(product, pack);
    for (const { variant, mrp, price, onSale } of changes.variants) {
      const status = onSale === (variant.status === 'ACTIVE') ? variant.status : onSale ? 'ACTIVE' : 'INACTIVE';
      await store.updatePrice({ ...variant, status }, mrp, price);
    }
    if (changes.details) {
      const { marathiName, about, description, hsnCode, ...rest } = changes.details;
      const specifications = specificationsWith(product.specifications, marathiName, about);
      await send<Product>(`/api/v1/admin/catalog/products/${product.id}`, 'PUT', {
        ...rest, specifications, description: description || undefined, hsnCode: hsnCode || undefined,
        slug: product.slug, brand: product.brand ?? undefined, gstInclusive: product.gstInclusive,
        status: product.status, version: product.version,
      });
    }
    if (changes.photo) await store.setPhoto(product, changes.photo);
  },

  /** Creates, fills and publishes a product. A half-made one is removed so that retrying works. */
  async publishProduct(input: NewProduct, onStep: (step: number) => void) {
    onStep(0);
    const product = await store.createProduct({
      name: input.name, slug: input.slug, categoryId: input.categoryId, description: input.description || undefined,
      brand: 'Sanvi Masale', gstRate: input.gstRate, hsnCode: input.hsnCode || undefined, gstInclusive: true,
      status: 'DRAFT', specifications: specificationsWith({}, input.marathiName, input.about),
    });
    try {
      onStep(1);
      for (const pack of input.packs) await store.addPack(product, pack);
      onStep(2);
      if (input.photo) await store.setPhoto(product, input.photo);
      onStep(3);
      await store.setProductStatus(await store.product(product.id), 'ACTIVE');
      return product;
    } catch (error) {
      await store.deleteProduct(product.id).catch(() => {});
      throw error;
    }
  },

  /** Uploads the file, attaches it as the product photo and removes the previous one. */
  async setPhoto(product: { id: string; name: string; images: Array<{ id: string }> }, file: File) {
    const data = new FormData();
    data.set('file', file);
    const { url } = await api<{ url: string }>('/api/v1/admin/catalog/uploads', { method: 'POST', body: data });
    await send(`/api/v1/admin/catalog/products/${product.id}/images`, 'POST', { url, altText: product.name, sortOrder: 0 });
    for (const old of product.images) await send(`/api/v1/admin/catalog/images/${old.id}`, 'DELETE');
  },
};

export const statusLabel: Record<string, string> = {
  PLACED: 'New', CONFIRMED: 'Confirmed', PICKING: 'Picking', PACKED: 'Packed',
  DISPATCHED: 'Dispatched', DELIVERED: 'Delivered', CANCELLED: 'Cancelled',
};
