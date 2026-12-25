import { expect, it, vi } from "vitest";
import { downloadText } from "./downloadText";

it("saves the text under the name, and frees it afterwards", async () => {
  let clicked: HTMLAnchorElement | undefined;
  let blob: Blob | undefined;
  const revoke = vi.fn();
  vi.stubGlobal(
    "URL",
    Object.assign(URL, {
      createObjectURL: (made: Blob) => {
        blob = made;
        return "blob:rates";
      },
      revokeObjectURL: revoke,
    }),
  );
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (
    this: HTMLAnchorElement,
  ) {
    clicked = this;
    expect(revoke).not.toHaveBeenCalled();
  });
  vi.useFakeTimers();

  downloadText("rates.csv", "a,b\r\n");
  vi.runAllTimers();
  vi.useRealTimers();

  expect(clicked?.download).toBe("rates.csv");
  expect(clicked?.href).toBe("blob:rates");
  expect(blob?.type).toBe("text/csv;charset=utf-8");
  expect(await blob?.text()).toBe("a,b\r\n");
  expect(revoke).toHaveBeenCalledExactlyOnceWith("blob:rates");
});
