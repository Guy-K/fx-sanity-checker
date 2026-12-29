import { useSyncExternalStore } from "react";

/** The opposite of the wide layout in index.css. */
const PHONE = "(width < 48rem)";

/** For what CSS cannot do, such as moving something into another part of the page. */
export function useIsPhone(): boolean {
  return useSyncExternalStore(subscribe, () => matchMedia(PHONE).matches);
}

function subscribe(onChange: () => void): () => void {
  const query = matchMedia(PHONE);
  query.addEventListener("change", onChange);
  return () => query.removeEventListener("change", onChange);
}
