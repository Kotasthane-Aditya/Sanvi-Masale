import { api } from './session';

export type Address = {
  id: string;
  label: string;
  fullName: string;
  phone: string;
  line1: string;
  line2?: string | null;
  city: string;
  state: string;
  postalCode: string;
  isDefault: boolean;
};

export type CheckoutOptions = { flatShippingFee: number; freeShippingThreshold: number; paymentMethods: string[] };

export type Order = {
  orderNumber: string;
  status: string;
  subtotal: number;
  discountTotal: number;
  taxTotal: number;
  shippingTotal: number;
  grandTotal: number;
  paymentMethod: string;
  paymentStatus: string;
  shippingAddress: Record<string, string | null>;
  items: Array<{ variantId: string; sku: string; name: string; variantTitle: string; quantity: number; lineTotal: number }>;
  placedAt: string;
  courierName?: string | null;
  trackingNumber?: string | null;
};

export const checkoutApi = {
  options: () => api<CheckoutOptions>('/api/v1/checkout/options'),
  addresses: () => api<Address[]>('/api/v1/addresses'),
  createAddress: (payload: Omit<Address, 'id'>) =>
    api<Address>('/api/v1/addresses', { method: 'POST', body: JSON.stringify(payload) }),
  placeOrder: (addressId: string, paymentMethod: string, idempotencyKey: string, expectedTotal: number) =>
    api<Order>('/api/v1/checkout', {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: JSON.stringify({ addressId, shippingMethod: 'STANDARD', paymentMethod, expectedTotal }),
    }),
  orders: () => api<Order[]>('/api/v1/orders'),
  cancel: (orderNumber: string) => api<Order>(`/api/v1/orders/${encodeURIComponent(orderNumber)}/cancel`, { method: 'POST' }),
};
