import { act, renderHook } from "@testing-library/react";
import { expect, it } from "vitest";
import { stubScreen } from "../../test/screenSize";
import { useIsPhone } from "./useIsPhone";

it("follows the width of the screen", () => {
  const screen = stubScreen(false);
  const { result, unmount } = renderHook(() => useIsPhone());
  expect(screen.matchMedia).toHaveBeenCalledWith("(width < 48rem)");
  expect(result.current).toBe(false);

  act(() => screen.resize(true));
  expect(result.current).toBe(true);

  unmount();
  screen.resize(false);
  expect(result.current).toBe(true);
});
