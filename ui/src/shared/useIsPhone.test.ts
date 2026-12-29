import { act, renderHook } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { stubScreen } from "../../test/screenSize";
import { useIsPhone } from "./useIsPhone";

it("follows the width of the screen, and stops when it is no longer used", () => {
  const screen = stubScreen(false);
  const listening = vi.spyOn(screen.query, "addEventListener");
  const stopped = vi.spyOn(screen.query, "removeEventListener");
  const { result, unmount } = renderHook(() => useIsPhone());
  expect(screen.matchMedia).toHaveBeenCalledWith("(width < 48rem)");
  expect(result.current).toBe(false);

  act(() => screen.resize(true));
  expect(result.current).toBe(true);

  unmount();
  expect(listening).toHaveBeenCalledExactlyOnceWith("change", expect.any(Function));
  expect(stopped.mock.calls).toEqual(listening.mock.calls);
});
