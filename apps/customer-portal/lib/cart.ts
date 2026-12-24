import { api } from './session';

export const CART_EVENT = 'sanvi:cart';

export type CartItem = {
  itemId: string;
  productName: string;
  productSlug: string | null;
  variantId: string;
  sku: string;
  variantTitle: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
  imageUrl: string | null;
  available: boolean;
};

export type Cart = { items: CartItem[]; itemCount: number; subtotal: number };

/** Every cart change is announced so the header badge stays current. */
async function changed(request: Promise<Cart>) {
  const cart = await request;
  window.dispatchEvent(new CustomEvent(CART_EVENT, { detail: cart.itemCount }));
  return cart;
}

export const cartApi = {
  get: () => changed(api<Cart>('/api/v1/cart')),
  add: (variantId: string, quantity: number) =>
    changed(api<Cart>('/api/v1/cart/items', { method: 'POST', body: JSON.stringify({ variantId, quantity }) })),
  update: (itemId: string, quantity: number) =>
    changed(api<Cart>(`/api/v1/cart/items/${itemId}`, { method: 'PATCH', body: JSON.stringify({ quantity }) })),
  remove: (itemId: string) => changed(api<Cart>(`/api/v1/cart/items/${itemId}`, { method: 'DELETE' })),
};
