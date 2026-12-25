import { vi } from "vitest";

export type Answer = [status: number, body: string];

/**
 * Stubs fetch with one answer per call, such as `"GET /rates/latest?base=EUR"`. A list is used in
 * turn, and its last answer repeats. A call with no answer fails the test that made it. Returns the
 * stub, which can also be given new answers.
 */
export function fakeApi(answers: Record<string, Answer | Answer[]>) {
  const used = new Map<string, number>();
  const stub = vi.fn<typeof fetch>(async (url, init) => {
    const call = `${init?.method ?? "GET"} ${String(url).replace("/api/v1", "")}`;
    const answer = answers[call];
    if (answer === undefined) {
      throw new Error(`No answer for ${call}`);
    }
    const turn = used.get(call) ?? 0;
    used.set(call, turn + 1);
    const [status, body] = isList(answer) ? (answer[turn] ?? answer.at(-1) ?? [500, ""]) : answer;
    return new Response(body, { status });
  });
  vi.stubGlobal("fetch", stub);
  return stub;
}

function isList(answer: Answer | Answer[]): answer is Answer[] {
  return Array.isArray(answer[0]);
}
