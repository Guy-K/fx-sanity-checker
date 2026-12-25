/** Saves a text file from the browser. */
export function downloadText(name: string, text: string) {
  const link = document.createElement("a");
  link.href = URL.createObjectURL(new Blob([text], { type: "text/csv;charset=utf-8" }));
  link.download = name;
  link.click();
  // After the click has been handled, because Safari reads the address late.
  setTimeout(() => URL.revokeObjectURL(link.href));
}
