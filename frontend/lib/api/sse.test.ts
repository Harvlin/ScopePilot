import { describe, expect, it } from "vitest";
import { initialSseState, parseSseChunk, type SseEvent } from "@/lib/api/sse";

function feed(chunks: string[]): SseEvent[] {
  let state = initialSseState;
  const events: SseEvent[] = [];
  for (const chunk of chunks) {
    const result = parseSseChunk(state, chunk);
    state = result.state;
    events.push(...result.events);
  }
  return events;
}

const frame = 'id: run:1\nevent: trace-step\ndata: {"a":1}\n\n';
const parsed = [{ id: "run:1", event: "trace-step", data: '{"a":1}' }];

describe("parseSseChunk", () => {
  it("survives a split at every position, including mid-line", () => {
    for (let cut = 1; cut < frame.length; cut += 1) {
      expect(feed([frame.slice(0, cut), frame.slice(cut)])).toEqual(parsed);
    }
  });

  it("handles CRLF, even split between CR and LF", () => {
    const crlf = frame.replaceAll("\n", "\r\n");
    for (let cut = 1; cut < crlf.length; cut += 1) {
      expect(feed([crlf.slice(0, cut), crlf.slice(cut)])).toEqual(parsed);
    }
  });

  it("joins multi-line data and ignores comments", () => {
    expect(feed([": ping\ndata: one\n: again\ndata:two\n\n"])).toEqual([
      { event: "message", data: "one\ntwo", id: undefined },
    ]);
  });

  it("keeps the last id for later events that carry none", () => {
    const events = feed([frame, "event: run-status\ndata: COMPLETED\n\n"]);
    expect(events[1]).toEqual({ id: "run:1", event: "run-status", data: "COMPLETED" });
  });

  it("does not emit an event until its blank line arrives", () => {
    expect(feed(["data: half\n"])).toEqual([]);
  });
});
