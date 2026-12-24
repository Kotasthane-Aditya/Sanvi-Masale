"use client";

import { useEffect, useRef, useState } from "react";
import { cartApi, type Cart } from "./cart";
import { getStoredAccessToken } from "./session";

/**
 * Re-reads an open cart so a price or stock change made by the store shows without a reload.
 * Returns true once any price in the cart has changed while the page was open.
 */
export function useLiveCart(setCart: (cart: Cart) => void, cart: Cart | null, paused: boolean) {
  const [repriced, setRepriced] = useState(false);
  const prices = useRef(new Map<string, number>());

  // Compares every new cart, however it arrived: the timer, a quantity change or a refused order.
  useEffect(() => {
    if (!cart) return;
    if (cart.items.some((i) => prices.current.has(i.itemId) && prices.current.get(i.itemId) !== Number(i.unitPrice))) setRepriced(true);
    prices.current = new Map(cart.items.map((i) => [i.itemId, Number(i.unitPrice)]));
  }, [cart]);

  useEffect(() => {
    if (paused) return;
    // Pausing drops any reply still on its way, so an old cart cannot overwrite the customer's change.
    let current = true;
    const refresh = () => {
      if (getStoredAccessToken()) cartApi.get().then((next) => { if (current) setCart(next); }).catch(() => {});
    };
    const timer = setInterval(refresh, 5000);
    window.addEventListener("focus", refresh);
    return () => { current = false; clearInterval(timer); window.removeEventListener("focus", refresh); };
  }, [paused, setCart]);

  return repriced;
}
