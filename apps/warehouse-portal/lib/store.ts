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

const send = <T>(path: string, body?: unknown, method = 'POST') =>
  api<T>(path, { method, body: body === undefined ? undefined : JSON.stringify(body) });

export type WarehouseAction = 'start-picking' | 'pack' | 'dispatch' | 'deliver';

export const store = {
  orders: () => api<StaffOrder[]>('/api/v1/warehouse/orders'),
  move: (n: string, action: WarehouseAction, body?: { courierName: string; trackingNumber: string }) =>
    send<StaffOrder>(`/api/v1/warehouse/orders/${n}/${action}`, body),

  stock: () => api<StockRow[]>('/api/v1/inventory'),
  receiveStock: (id: string, quantity: number, note?: string) => send<StockRow[]>(`/api/v1/inventory/${id}/receive`, { quantity, note }),
  countStock: (id: string, onHand: number, reorderLevel: number, note?: string) =>
    send<StockRow[]>(`/api/v1/inventory/${id}`, { onHand, reorderLevel, note }, 'PUT'),
};

export const statusLabel: Record<string, string> = {
  PLACED: 'New', CONFIRMED: 'Confirmed', PICKING: 'Picking', PACKED: 'Packed',
  DISPATCHED: 'Dispatched', DELIVERED: 'Delivered', CANCELLED: 'Cancelled',
};
