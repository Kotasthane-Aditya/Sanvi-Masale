export function apiUrl(path: string): string | null {
  const base = process.env.NEXT_PUBLIC_API_URL?.trim();
  if (!base) {
    return null;
  }
  return new URL(path, `${base.replace(/\/+$/, "")}/`).toString();
}
