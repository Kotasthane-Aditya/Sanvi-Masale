import { api, money } from './session';

export type Granularity = 'DAY' | 'WEEK' | 'MONTH' | 'QUARTER' | 'YEAR';
export type CompareMode = 'PREVIOUS' | 'LAST_YEAR' | 'NONE';

export type Summary = {
  sales: number; orders: number; units: number; averageOrderValue: number;
  customers: number; newCustomers: number; returningCustomers: number; repeatCustomers: number;
  cancelledOrders: number; cancelledValue: number; collected: number; pending: number;
  deliveryFees: number; gst: number; discount: number; hoursToDeliver: number | null;
};
export type Point = {
  start: string; partial: boolean; sales: number; orders: number; units: number; customers: number;
  newCustomers: number; cancelledOrders: number; collected: number; categories: Record<string, number>;
};
export type ProductRow = {
  productId: string; name: string; category: string; units: number; sales: number; previousUnits: number; previousSales: number;
};
export type PackRow = {
  variantId: string; sku: string; product: string; pack: string; units: number; sales: number;
  available: number; unitsLast30Days: number; daysOfStockLeft: number | null;
};
export type Slice = { label: string; count: number; sales: number };
export type SalesReport = {
  from: string; to: string; compareFrom: string | null; compareTo: string | null; granularity: Granularity;
  firstOrderDate: string | null; sampleOrders: number;
  summary: Summary; previous: Summary | null;
  series: Point[]; previousSeries: Point[];
  products: ProductRow[]; variants: PackRow[]; packSizes: Slice[];
  cities: Array<{ city: string; orders: number; customers: number; sales: number }>;
  weekdayHour: Array<{ weekday: number; hour: number; orders: number; sales: number }>;
  statuses: Array<{ status: string; orders: number; value: number }>;
  topCustomers: Array<{ name: string; email: string; orders: number; sales: number; lastOrder: string }>;
  orderFrequency: Slice[];
};

// Dates are plain YYYY-MM-DD strings; arithmetic is done in UTC so no time zone can shift a day.
const parse = (iso: string) => new Date(`${iso}T00:00:00Z`);
const format = (d: Date) => d.toISOString().slice(0, 10);
export const addDays = (iso: string, days: number) => format(new Date(parse(iso).getTime() + days * 86_400_000));
export const daysBetween = (from: string, to: string) => Math.round((parse(to).getTime() - parse(from).getTime()) / 86_400_000) + 1;
function addMonths(iso: string, months: number) {
  const d = parse(iso);
  const first = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + months, 1));
  const lastDay = new Date(Date.UTC(first.getUTCFullYear(), first.getUTCMonth() + 1, 0)).getUTCDate();
  first.setUTCDate(Math.min(d.getUTCDate(), lastDay));
  return format(first);
}
export const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());

export const presets = [
  ['today', 'Today'], ['yesterday', 'Yesterday'], ['last7', 'Last 7 days'], ['last30', 'Last 30 days'], ['last90', 'Last 90 days'],
  ['thisWeek', 'This week'], ['lastWeek', 'Last week'], ['thisMonth', 'This month'], ['lastMonth', 'Last month'],
  ['thisQuarter', 'This quarter'], ['lastQuarter', 'Last quarter'], ['last12', 'Last 12 months'],
  ['thisFy', 'This financial year (Apr–Mar)'], ['lastFy', 'Last financial year'], ['thisYear', 'This calendar year'],
  ['lastYear', 'Last calendar year'], ['all', 'All time'], ['custom', 'Custom dates'],
] as const;
export type Preset = (typeof presets)[number][0];

type Range = { from?: string; to: string; previous?: { from: string; to: string }; granularity: Granularity };

/** The dates of a preset, the period just before it, and the grouping that suits its length. */
export function resolve(preset: Preset, custom: { from: string; to: string }): Range {
  const now = today();
  const d = parse(now);
  const monday = addDays(now, -((d.getUTCDay() + 6) % 7));
  const month = `${now.slice(0, 7)}-01`;
  const quarter = `${d.getUTCFullYear()}-${String(Math.floor(d.getUTCMonth() / 3) * 3 + 1).padStart(2, '0')}-01`;
  const year = `${d.getUTCFullYear()}-01-01`;
  const fy = `${d.getUTCMonth() >= 3 ? d.getUTCFullYear() : d.getUTCFullYear() - 1}-04-01`;

  const rolling = (from: string, to: string, granularity: Granularity): Range => {
    const length = daysBetween(from, to);
    return { from, to, previous: { from: addDays(from, -length), to: addDays(from, -1) }, granularity };
  };
  /** A period still in progress is compared with the same stretch of the one before. */
  const toDate = (from: string, months: number, granularity: Granularity): Range =>
    ({ from, to: now, previous: { from: addMonths(from, -months), to: addMonths(now, -months) }, granularity });
  const complete = (current: string, months: number, granularity: Granularity): Range => {
    const from = addMonths(current, -months);
    return { from, to: addDays(current, -1), previous: { from: addMonths(from, -months), to: addDays(from, -1) }, granularity };
  };

  switch (preset) {
    case 'today': return rolling(now, now, 'DAY');
    case 'yesterday': return rolling(addDays(now, -1), addDays(now, -1), 'DAY');
    case 'last7': return rolling(addDays(now, -6), now, 'DAY');
    case 'last30': return rolling(addDays(now, -29), now, 'DAY');
    case 'last90': return rolling(addDays(now, -89), now, 'WEEK');
    case 'thisWeek': return { from: monday, to: now, previous: { from: addDays(monday, -7), to: addDays(now, -7) }, granularity: 'DAY' };
    case 'lastWeek': return rolling(addDays(monday, -7), addDays(monday, -1), 'DAY');
    case 'thisMonth': return toDate(month, 1, 'DAY');
    case 'lastMonth': return complete(month, 1, 'DAY');
    case 'thisQuarter': return toDate(quarter, 3, 'WEEK');
    case 'lastQuarter': return complete(quarter, 3, 'WEEK');
    case 'last12': return toDate(addMonths(month, -11), 12, 'MONTH');
    case 'thisFy': return toDate(fy, 12, 'MONTH');
    case 'lastFy': return complete(fy, 12, 'MONTH');
    case 'thisYear': return toDate(year, 12, 'MONTH');
    case 'lastYear': return complete(year, 12, 'MONTH');
    case 'all': return { to: now, granularity: 'MONTH' };
    case 'custom': {
      const length = daysBetween(custom.from, custom.to);
      return rolling(custom.from, custom.to, length <= 45 ? 'DAY' : length <= 180 ? 'WEEK' : length <= 1100 ? 'MONTH' : 'QUARTER');
    }
  }
}

export function fetchReport(range: Range, granularity: Granularity, compare: CompareMode) {
  const query = new URLSearchParams({ to: range.to, granularity });
  if (range.from) query.set('from', range.from);
  const other = compare === 'NONE' || !range.from ? undefined
    : compare === 'LAST_YEAR' ? { from: addMonths(range.from, -12), to: addMonths(range.to, -12) } : range.previous;
  if (other) {
    query.set('compareFrom', other.from);
    query.set('compareTo', other.to);
  }
  return api<SalesReport>(`/api/v1/admin/analytics/sales?${query}`);
}

const date = (iso: string, options: Intl.DateTimeFormatOptions) =>
  new Intl.DateTimeFormat('en-IN', { ...options, timeZone: 'UTC' }).format(parse(iso));
export const longDate = (iso: string) => date(iso, { day: 'numeric', month: 'short', year: 'numeric' });

export function bucketLabel(start: string, granularity: Granularity) {
  switch (granularity) {
    case 'DAY': return date(start, { day: 'numeric', month: 'short' });
    case 'WEEK': return `Week of ${date(start, { day: 'numeric', month: 'short' })}`;
    case 'MONTH': return date(start, { month: 'short', year: 'numeric' });
    case 'QUARTER': return `${date(start, { month: 'short' })}–${date(addMonths(start, 2), { month: 'short' })} ${start.slice(0, 4)}`;
    case 'YEAR': return start.slice(0, 4);
  }
}

/** Short rupee amounts for axes, in thousands, lakhs and crores. */
export function compactMoney(value: number) {
  const trim = (n: number) => Number(n.toFixed(n >= 100 ? 0 : 1)).toString();
  if (value >= 1e7) return `₹${trim(value / 1e7)}Cr`;
  if (value >= 1e5) return `₹${trim(value / 1e5)}L`;
  if (value >= 1e3) return `₹${trim(value / 1e3)}K`;
  return `₹${Math.round(value)}`;
}

export const count = (value: number) => new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 }).format(value);
export const rupees = (value: number) => money(Math.round(value));
export const change = (now: number, before: number) => (before === 0 ? null : ((now - before) / before) * 100);
export const share = (part: number, whole: number) => (whole === 0 ? 0 : (part / whole) * 100);

export function downloadCsv(filename: string, header: string[], rows: Array<Array<string | number | null>>) {
  const cell = (value: string | number | null) => {
    let text = value === null ? '' : String(value);
    // Names come from customers; stop a spreadsheet from treating one as a formula.
    if (typeof value === 'string' && /^[=+\-@\t\r]/.test(text)) text = `'${text}`;
    return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
  };
  const csv = [header, ...rows].map((row) => row.map(cell).join(',')).join('\r\n');
  const link = document.createElement('a');
  // The byte-order mark makes Excel read Marathi text and ₹ correctly.
  link.href = URL.createObjectURL(new Blob(['\ufeff', csv], { type: 'text/csv;charset=utf-8' }));
  link.download = filename;
  link.click();
  URL.revokeObjectURL(link.href);
}
