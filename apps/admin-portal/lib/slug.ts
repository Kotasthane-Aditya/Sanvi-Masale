/** Names written only in Devanagari have no Latin slug, so fall back to a unique one. */
export const slugFor = (name: string) =>
  name.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "") || `item-${Date.now()}`;
