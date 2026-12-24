export const storeName = process.env.NEXT_PUBLIC_STORE_NAME?.trim() || "Store";

/** A file from public/, wherever the portal is served from. */
export const asset = (path: string) => `${process.env.NEXT_PUBLIC_BASE_PATH ?? ""}${path}`;
