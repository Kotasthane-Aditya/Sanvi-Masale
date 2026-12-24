// Demo-grade session: the access token is kept in localStorage.
// Production should move to an in-memory token with a refresh/BFF layer.
const PUBLIC_BASE = (process.env.NEXT_PUBLIC_API_URL?.trim() || 'http://localhost:8080').replace(/\/+$/, '');
const SERVER_BASE = typeof window === 'undefined' ? process.env.INTERNAL_API_URL?.trim().replace(/\/+$/, '') : undefined;
const API_BASE = SERVER_BASE || PUBLIC_BASE;

const ACCESS_TOKEN_KEY = 'sanvi_customer_access_token';
const USER_KEY = 'sanvi_customer_user';
export const SESSION_EVENT = 'sanvi:session';

export type SessionUser = {
  id: string;
  email: string;
  firstName?: string | null;
  lastName?: string | null;
  roles: string[];
};

export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
  }
}

/** Resolves images served by the API; absolute URLs are returned unchanged. */
export function mediaUrl(url?: string | null): string | null {
  if (!url) return null;
  return url.startsWith('/media/') ? `${PUBLIC_BASE}${url}` : url;
}

export function money(value: number | string | null | undefined) {
  if (value === null || value === undefined) return '—';
  return new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: 0, maximumFractionDigits: 2 }).format(Number(value));
}

function expired(token: string) {
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    return payload.exp * 1000 <= Date.now();
  } catch {
    return true;
  }
}

export function getStoredAccessToken(): string | null {
  if (typeof window === 'undefined') return null;
  const token = window.localStorage.getItem(ACCESS_TOKEN_KEY);
  return token && !expired(token) ? token : null;
}

export function getStoredUser(): SessionUser | null {
  if (!getStoredAccessToken()) return null;
  try {
    return JSON.parse(window.localStorage.getItem(USER_KEY) || 'null') as SessionUser | null;
  } catch {
    return null;
  }
}

function storeSession(accessToken: string, user: SessionUser) {
  window.localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
  window.localStorage.setItem(USER_KEY, JSON.stringify(user));
  window.dispatchEvent(new Event(SESSION_EVENT));
}

export function clearSession() {
  window.localStorage.removeItem(ACCESS_TOKEN_KEY);
  window.localStorage.removeItem(USER_KEY);
  window.dispatchEvent(new Event(SESSION_EVENT));
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (typeof init.body === 'string') headers.set('Content-Type', 'application/json');
  const token = getStoredAccessToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);

  let response: Response;
  try {
    response = await fetch(`${API_BASE}${path}`, { ...init, headers, credentials: 'include', cache: 'no-store' });
  } catch {
    throw new ApiError('Cannot reach the store server. Please try again.', 0);
  }
  const text = await response.text();
  let data: any = null;
  if (text) {
    try { data = JSON.parse(text); } catch { data = null; }
  }
  if (!response.ok) {
    // A token the server no longer accepts (e.g. after a database reset) signs the user out.
    if (token && (response.status === 401 || response.status === 403) && path !== '/api/v1/auth/me') {
      await api('/api/v1/auth/me').catch(() => clearSession());
    }
    const fieldError = data?.errors ? Object.entries(data.errors)[0]?.join(': ') : null;
    throw new ApiError(fieldError || data?.detail || `Request failed (${response.status})`, response.status);
  }
  return data as T;
}

type AuthResult = { accessToken: string; user: SessionUser };

async function authenticate(path: string, payload: unknown) {
  clearSession();
  const result = await api<AuthResult>(path, { method: 'POST', body: JSON.stringify(payload) });
  storeSession(result.accessToken, result.user);
  return result.user;
}

export const login = (email: string, password: string) => authenticate('/api/v1/auth/login', { email, password });

export const register = (payload: { email: string; password: string; firstName: string; lastName?: string }) =>
  authenticate('/api/v1/auth/register', payload);
