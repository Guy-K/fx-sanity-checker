/**
 * Looks for things on the page that are visible and usable, but do not line up. Runs in the
 * browser, so it can use nothing from outside this function. Returns one line per fault.
 */
export function layoutFaults(): string[] {
  /** Browsers place things on fractions of a pixel. */
  const ROUNDING = 1;
  /** Less than this between a control and the text above or below it looks like a mistake. */
  const LEAST_GAP = 4;
  /** The long name of a currency may lose its end. "USD – US Dollar" has to fit. */
  const COMMON_NAME = 15;
  /** With larger text, the code of a currency is enough. */
  const CODE = 3;
  const NORMAL_TEXT = 16;
  const CONTROLS = "button, select, input, .switch label";

  interface ShownText {
    node: Text;
    name: string;
    lines: DOMRect[];
  }

  const faults = new Set<string>();

  function isShown(element: Element): boolean {
    return (
      element.checkVisibility({ opacityProperty: true, visibilityProperty: true }) &&
      element.closest(".visually-hidden") === null
    );
  }

  function nameOf(element: Element): string {
    const label = element instanceof HTMLInputElement || element instanceof HTMLSelectElement;
    const text = label ? element.labels?.[0]?.textContent : element.textContent;
    const name = element.getAttribute("aria-label") ?? text ?? "";
    return `${element.tagName.toLowerCase()} "${name.trim().slice(0, 40)}"`;
  }

  /** How far two boxes reach into each other. Negative when they are apart. */
  function shared(a: DOMRect, b: DOMRect) {
    return {
      across: Math.min(a.right, b.right) - Math.max(a.left, b.left),
      down: Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top),
    };
  }

  function overlap(a: DOMRect, b: DOMRect): boolean {
    const { across, down } = shared(a, b);
    return across > ROUNDING && down > ROUNDING;
  }

  /** A sticky heading is meant to cover what scrolls below it. */
  function isSticky(element: Element | null): boolean {
    return (
      element !== null &&
      (getComputedStyle(element).position === "sticky" || isSticky(element.parentElement))
    );
  }

  const controls = [...document.querySelectorAll(CONTROLS)].filter(isShown);

  const texts: ShownText[] = [];
  const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    const node = walker.currentNode as Text;
    const parent = node.parentElement;
    if (parent && node.data.trim() !== "" && !parent.closest("select, script") && isShown(parent)) {
      const range = document.createRange();
      range.selectNodeContents(node);
      const lines = [...range.getClientRects()].filter(({ width }) => width > 0);
      texts.push({ node, name: `text "${node.data.trim().slice(0, 40)}"`, lines });
    }
  }

  /** Text that sticks out of a box around it is cut off, or lies on top of something else. */
  function checkTextFits({ node, name, lines }: ShownText) {
    for (let box = node.parentElement; box; box = box.parentElement) {
      if (!getComputedStyle(box).display.startsWith("inline")) {
        const { left, right, top, bottom } = box.getBoundingClientRect();
        const fits = lines.every(
          (line) =>
            line.left >= left - ROUNDING &&
            line.right <= right + ROUNDING &&
            // The letters of some fonts are taller than their line, which only shows in a control.
            (!box?.matches(CONTROLS) ||
              (line.top >= top - ROUNDING && line.bottom <= bottom + ROUNDING)),
        );
        if (!fits) {
          faults.add(`${name} does not fit in its ${box.tagName.toLowerCase()}.${box.className}`);
          return;
        }
      }
    }
  }

  /** A table or a control that is too wide sticks out into the space around it. */
  function checkStaysInside(element: Element) {
    const parent = element.parentElement;
    if (parent && !getComputedStyle(parent).display.startsWith("inline")) {
      const { left, right } = element.getBoundingClientRect();
      const around = parent.getBoundingClientRect();
      const { paddingLeft, paddingRight } = getComputedStyle(parent);
      if (
        left < around.left + Number.parseFloat(paddingLeft) - ROUNDING ||
        right > around.right - Number.parseFloat(paddingRight) + ROUNDING
      ) {
        faults.add(`${nameOf(element)} is wider than the space for it`);
      }
    }
  }

  /** What is in a box to type in or choose from is not in the page as text. */
  function checkContentFits(control: Element) {
    const style = getComputedStyle(control);
    const nameLength = Number.parseFloat(style.fontSize) > NORMAL_TEXT ? CODE : COMMON_NAME;
    let needed = 0;
    if (control instanceof HTMLInputElement && control.type !== "date" && control.type !== "time") {
      const pen = document.createElement("canvas").getContext("2d");
      if (pen) {
        pen.font = style.font;
        needed =
          // A search can be of any length, a price has to be read in full.
          pen.measureText(control.type === "search" ? control.placeholder : control.value).width +
          Number.parseFloat(style.paddingLeft) +
          Number.parseFloat(style.paddingRight) +
          Number.parseFloat(style.borderLeftWidth) +
          Number.parseFloat(style.borderRightWidth);
      }
    } else if (control instanceof HTMLSelectElement || control instanceof HTMLInputElement) {
      const copy = control.cloneNode(true) as typeof control;
      if (control instanceof HTMLSelectElement && copy instanceof HTMLSelectElement) {
        copy.replaceChildren(new Option(control.selectedOptions[0]?.text.slice(0, nameLength)));
      }
      copy.removeAttribute("id");
      copy.style.cssText += ";position:absolute;width:max-content;visibility:hidden";
      control.after(copy);
      needed = copy.getBoundingClientRect().width;
      copy.remove();
    }
    const { width } = control.getBoundingClientRect();
    if (needed > width + ROUNDING) {
      faults.add(
        `the content of ${nameOf(control)} is cut off: needs ${Math.ceil(needed)} px, has ${Math.floor(width)} px`,
      );
    }
  }

  function checkOverlaps() {
    texts.forEach((text, index) => {
      const sticky = isSticky(text.node.parentElement);
      for (const other of texts.slice(index + 1)) {
        if (
          sticky === isSticky(other.node.parentElement) &&
          text.lines.some((line) => other.lines.some((otherLine) => overlap(line, otherLine)))
        ) {
          faults.add(`${text.name} overlaps ${other.name}`);
        }
      }
      for (const control of controls) {
        if (control.contains(text.node) || sticky !== isSticky(control)) {
          continue;
        }
        const box = control.getBoundingClientRect();
        for (const line of text.lines) {
          const { across, down } = shared(line, box);
          if (across > ROUNDING && down > -LEAST_GAP) {
            faults.add(`${text.name} is less than ${LEAST_GAP} px from ${nameOf(control)}`);
          }
        }
      }
    });
    controls.forEach((control, index) => {
      for (const other of controls.slice(index + 1)) {
        if (
          isSticky(control) === isSticky(other) &&
          overlap(control.getBoundingClientRect(), other.getBoundingClientRect())
        ) {
          faults.add(`${nameOf(control)} overlaps ${nameOf(other)}`);
        }
      }
    });
  }

  /** The part of a row that holds the control: a child of what holds both. */
  function partWith(control: Element, row: Element): Element {
    let part = control;
    while (part.parentElement && part.parentElement !== row) {
      part = part.parentElement;
    }
    return part;
  }

  /** What holds both. */
  function holderOf(control: Element, other: Element): Element {
    let common = control.parentElement ?? document.body;
    while (!common.contains(other) && common.parentElement) {
      common = common.parentElement;
    }
    return common;
  }

  /** Controls next to each other in a form start and end at the same height. */
  function checkRows() {
    controls.forEach((control, index) => {
      for (const other of controls.slice(index + 1)) {
        const row = holderOf(control, other);
        const parts = [partWith(control, row), partWith(other, row)] as const;
        // The columns of the page are not a row, a table aligns its own cells, and what spans two rows belongs to neither.
        if (
          row.matches(".quote-check, .rates *") ||
          parts.some((part) => getComputedStyle(part).gridRowEnd !== "auto")
        ) {
          continue;
        }
        const { across, down } = shared(
          parts[0].getBoundingClientRect(),
          parts[1].getBoundingClientRect(),
        );
        const a = control.getBoundingClientRect();
        const b = other.getBoundingClientRect();
        if (
          across <= ROUNDING &&
          down > ROUNDING &&
          (Math.abs(a.top - b.top) > ROUNDING || Math.abs(a.bottom - b.bottom) > ROUNDING)
        ) {
          faults.add(
            `${nameOf(control)} (${Math.round(a.top)} to ${Math.round(a.bottom)}) is not level with ${nameOf(other)} (${Math.round(b.top)} to ${Math.round(b.bottom)})`,
          );
        }
      }
    });
  }

  texts.forEach(checkTextFits);
  [...document.querySelectorAll("table"), ...controls].forEach(checkStaysInside);
  checkOverlaps();
  checkRows();
  // Last, because it adds to the page for a moment.
  controls.forEach(checkContentFits);
  return [...faults];
}
