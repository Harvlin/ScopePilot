import { readFileSync, existsSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { HttpResponse, http } from "msw";
import { setupServer } from "msw/node";
import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import type { AgentRun, RunStatus, TraceStep } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { handlers } from "@/lib/api/mock/handlers";
import { resetMockStore } from "@/lib/api/mock/store";
import { pollRunSteps } from "@/lib/api/hooks/runs";
import { streamRun } from "@/lib/api/sse";
import { afterQuestion, beforeQuestion } from "@/fixtures/run-script";
import { coffeeHiddenBill, coffeeShop } from "@/fixtures";

const server = setupServer(...handlers);

beforeAll(() => server.listen({ onUnhandledRequest: "error" }));
afterEach(() => {
  vi.useRealTimers();
  server.resetHandlers();
  resetMockStore();
});
afterAll(() => server.close());

async function seedCoffee(): Promise<number> {
  const seeded = await unwrap(api.POST("/api/v1/demo/seed"));
  return seeded.project!.id!;
}

async function watch(runId: string, afterSequence: number) {
  const steps: TraceStep[] = [];
  let status: RunStatus | undefined;
  const done = streamRun({
    runId,
    afterSequence,
    onStep: (step) => steps.push(step),
    onStatus: (value) => (status = value),
    poll: pollRunSteps,
  });
  await vi.advanceTimersByTimeAsync(30_000);
  await done;
  return { steps, status };
}

describe("scripted run", () => {
  it("pauses on the question, resumes from the last sequence and finishes with findings", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: false });
    const projectId = await seedCoffee();
    const run = (await unwrap(
      api.POST("/api/v1/projects/{projectId}/runs", {
        params: { path: { projectId } },
        body: { goal: "Cari pelanggaran kesepakatan" },
      }),
    )) as AgentRun;

    const first = await watch(run.runId, -1);
    expect(first.status).toBe("WAITING_FOR_USER");
    expect(first.steps).toHaveLength(beforeQuestion.length);
    expect(first.steps.at(-1)!.tool).toBe("ask_user");

    await unwrap(
      api.POST("/api/v1/runs/{runId}/resume", {
        params: { path: { runId: run.runId } },
        body: { answer: "2 putaran" },
      }),
    );

    const second = await watch(run.runId, first.steps.at(-1)!.sequenceNo);
    expect(second.status).toBe("COMPLETED");
    expect(second.steps).toHaveLength(afterQuestion.length);
    expect(second.steps[0]!.sequenceNo).toBe(beforeQuestion.length + 1);
    expect(second.steps.map((step) => step.tool)).toContain("finalize_change_order");

    const bill = await unwrap(
      api.GET("/api/v1/projects/{projectId}/hidden-bill", { params: { path: { projectId } } }),
    );
    expect(bill.totalExtraCost).toBe(coffeeHiddenBill.cost);
  });

  it("backs off five times, then falls back to polling", async () => {
    server.use(http.get("*/api/v1/runs/:runId/stream", () => HttpResponse.error()));
    const waits: number[] = [];
    let status: RunStatus | undefined;
    const poll = vi.fn(async () => ({ run: { status: "COMPLETED" as const }, steps: [] }));
    await streamRun({
      runId: "run-1",
      onStep: () => {},
      onStatus: (value) => (status = value),
      wait: async (ms) => void waits.push(ms),
      poll,
    });
    expect(waits).toEqual([1000, 2000, 4000, 8000, 8000]);
    expect(poll).toHaveBeenCalledOnce();
    expect(status).toBe("COMPLETED");
  });
});

describe("demo data", () => {
  it("matches the brief's arithmetic", () => {
    expect(coffeeShop.messages).toHaveLength(50);
    expect(coffeeHiddenBill).toEqual({ hours: 22, cost: 3_300_000, days: 2 });
  });

  it("is byte-identical to the backend seed copies", () => {
    for (const name of ["coffee-shop", "logo-umkm", "video-promo"]) {
      const backend = fileURLToPath(
        new URL(`../../../../backend/src/main/resources/demo/${name}.json`, import.meta.url),
      );
      if (!existsSync(backend)) continue;
      const frontend = fileURLToPath(new URL(`../../../fixtures/${name}.json`, import.meta.url));
      expect(readFileSync(frontend, "utf8")).toBe(readFileSync(backend, "utf8"));
    }
  });
});
