import { vi } from "vitest";

/** jsdom has no screen size. Every test gets a wide screen, unless it asks for a phone. */
export function stubScreen(isPhone: boolean) {
  const query = Object.assign(new EventTarget(), { matches: isPhone });
  const matchMedia = vi.fn((_query: string) => query);
  vi.stubGlobal("matchMedia", matchMedia);
  return {
    matchMedia,
    query,
    resize(toPhone: boolean) {
      query.matches = toPhone;
      query.dispatchEvent(new Event("change"));
    },
  };
}

export function stubPhone() {
  stubScreen(true);
}
