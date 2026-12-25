import { readFileSync } from "node:fs";
import { vi } from "vitest";

/** A response saved from the running service. The text is untouched, so numbers keep their form. */
export function saved(name: string): string {
  return readFileSync(new URL(`./fixtures/${name}.json`, import.meta.url), "utf8");
}

/** Stubs fetch to answer every call with this status and body, and returns the stub. */
export function respondWith(status: number, body: string) {
  const type = status === 200 ? "application/json" : "application/problem+json";
  const stub = vi.fn<typeof fetch>(
    async () => new Response(body, { status, headers: { "content-type": type } }),
  );
  vi.stubGlobal("fetch", stub);
  return stub;
}
