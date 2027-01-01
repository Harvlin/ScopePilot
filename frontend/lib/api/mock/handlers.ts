import { HttpResponse, http, type HttpResponseResolver, type PathParams } from "msw";
import type { Action, AgreementItem, Finding, Message } from "@/lib/api/adapters";
import {
  msUntilNextChange,
  statusAt,
  stepsAt,
  toAgentRun,
  type MockRun,
} from "@/lib/api/mock/run-engine";
import {
  DISCLAIMER,
  addAction,
  applyRunResults,
  changeOrderText,
  database,
  hiddenBill,
  messageText,
  seedAllDemos,
  seedProject,
  type Database,
  type ProjectData,
} from "@/lib/api/mock/store";
import { API_BASE_URL } from "@/lib/api/transport";
import { coffeeShop } from "@/fixtures";

type Body = Record<string, unknown>;
type Method = "get" | "post" | "put" | "patch" | "delete";

interface Context {
  db: Database;
  params: PathParams;
  request: Request;
  url: URL;
}

const url = (path: string) => `${API_BASE_URL}${path}`;

function fail(status: number, message: string, headers?: HeadersInit) {
  return HttpResponse.json(
    { timestamp: new Date().toISOString(), status, error: String(status), message, errors: [] },
    { status, headers },
  );
}

class MockFailure extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

const notFound = () => new MockFailure(404, "Resource not found");

/** `?mockError=findings`, `findings:429` or `findings:network` on the page URL. */
function forcedError(resource: string) {
  if (typeof window === "undefined") return null;
  for (const entry of new URLSearchParams(window.location.search).getAll("mockError")) {
    const [name, kind = "500"] = entry.split(":");
    if (name !== resource) continue;
    if (kind === "network") return HttpResponse.error();
    return fail(Number(kind), "Forced mock error", { "Retry-After": "30" });
  }
  return null;
}

function route(
  method: Method,
  path: string,
  resource: string,
  handle: (context: Context) => Response | Promise<Response>,
) {
  const resolver: HttpResponseResolver = async ({ request, params }) => {
    const forced = forcedError(resource);
    if (forced) return forced;
    const db = database(request.headers.get("X-Workspace-Key") ?? "default");
    try {
      return await handle({ db, params, request, url: new URL(request.url) });
    } catch (error) {
      if (error instanceof MockFailure) return fail(error.status, error.message);
      throw error;
    }
  };
  return http[method](url(path), resolver);
}

const json = (body: unknown, status = 200) => HttpResponse.json(body as Body, { status });
const body = async (request: Request) => (await request.json().catch(() => ({}))) as Body;

function project({ db, params }: Context, name = "projectId"): ProjectData {
  const found = db.projects.find((data) => data.project.id === Number(params[name]));
  if (!found) throw notFound();
  return found;
}

function findAction({ db, params }: Context): { data: ProjectData; action: Action } {
  for (const data of db.projects) {
    const action = data.actions.find((item) => item.id === Number(params.actionId));
    if (action) return { data, action };
  }
  throw notFound();
}

function findRun({ db, params }: Context): MockRun {
  const run = db.runs.get(String(params.runId));
  if (!run) throw notFound();
  settle(db, run);
  return run;
}

function settle(db: Database, run: MockRun) {
  if (statusAt(run, Date.now()) !== "COMPLETED") return;
  const data = db.projects.find((item) => item.project.id === run.projectId);
  if (data) applyRunResults(db, data);
}

function requireText(input: Body, field: string): string {
  const value = input[field];
  if (typeof value !== "string" || !value.trim()) {
    throw new MockFailure(400, `${field} is required`);
  }
  return value;
}

function strategyActions({ db }: Context, data: ProjectData, finding: Finding, input: Body) {
  if (finding.type !== "IMPLICIT_COMMITMENT") {
    throw new MockFailure(400, "Strategy selection applies only to IMPLICIT_COMMITMENT findings");
  }
  finding.resolvedStrategy = requireText(input, "strategy") as Finding["resolvedStrategy"];
  finding.status = "RESOLVED";
  if (finding.resolvedStrategy === "ABSORB_AND_LOG") {
    return [
      addAction(db, data, finding.id, "UPDATE_LEDGER", "Dicatat sebagai pengecualian satu kali."),
      addAction(db, data, finding.id, "DRAFT_MESSAGE", messageText(data)),
    ];
  }
  return [
    addAction(db, data, finding.id, "DRAFT_CHANGE_ORDER", changeOrderText(data, finding)),
    addAction(db, data, finding.id, "DRAFT_MESSAGE", messageText(data)),
  ];
}

function findFinding(db: Database, id: number) {
  for (const data of db.projects) {
    const finding = data.findings.find((item) => item.id === id);
    if (finding) return { data, finding };
  }
  throw notFound();
}

async function sha256(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

function traceStream(context: Context, run: MockRun) {
  const { db, request, url: target } = context;
  let last = Number(
    target.searchParams.get("afterSequence") ??
      request.headers.get("Last-Event-ID")?.split(":").pop() ??
      -1,
  );
  const encoder = new TextEncoder();
  let timer: ReturnType<typeof setTimeout> | undefined;

  const stream = new ReadableStream({
    start(controller) {
      const send = (text: string) => controller.enqueue(encoder.encode(text));
      const pump = () => {
        const now = Date.now();
        for (const step of stepsAt(run, now, last)) {
          last = step.sequenceNo;
          send(`id: ${run.runId}:${last}\nevent: trace-step\ndata: ${JSON.stringify(step)}\n\n`);
        }
        const next = msUntilNextChange(run, now);
        if (next === null) {
          settle(db, run);
          send(`event: run-status\ndata: ${statusAt(run, now)}\n\n`);
          controller.close();
          return;
        }
        timer = setTimeout(pump, next);
      };
      pump();
    },
    cancel() {
      clearTimeout(timer);
    },
  });

  return new HttpResponse(stream, { headers: { "Content-Type": "text/event-stream" } });
}

const seedResponse = (data: ProjectData, created: boolean) => ({
  created,
  project: data.project,
  rateCard: data.catalog,
  agreementItems: data.items,
  paymentMilestones: data.milestones,
  disclaimer: DISCLAIMER,
});

// One-page placeholder document; enough to exercise the download flow offline.
const PDF =
  "%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF";

const P = "/api/v1/projects";
const ONE = `${P}/:projectId`;

export const handlers = [
  http.get(url("/actuator/health"), () => forcedError("health") ?? json({ status: "UP" })),

  route("get", P, "projects", ({ db }) => json(db.projects.map((data) => data.project))),
  route("post", P, "projects", async ({ db, request }) => {
    const input = await body(request);
    const created = {
      id: db.nextId(),
      name: requireText(input, "name"),
      clientName: requireText(input, "clientName"),
      hourlyRate: Number(input.hourlyRate),
      status: "ACTIVE" as const,
      demo: false,
    };
    db.projects.push({
      project: created,
      demoKey: null,
      catalog: [],
      items: [],
      milestones: [],
      messages: [],
      findings: [],
      actions: [],
      reminders: [],
    });
    return json(created, 201);
  }),
  route("get", `${P}/:id`, "projects", (context) => json(project(context, "id").project)),
  route("delete", `${P}/:id`, "projects", (context) => {
    const data = project(context, "id");
    context.db.projects = context.db.projects.filter((item) => item !== data);
    return new HttpResponse(null, { status: 204 });
  }),

  route("get", `${ONE}/effort-catalog`, "effort-catalog", (c) => json(project(c).catalog)),
  route("post", `${ONE}/effort-catalog`, "effort-catalog", async (c) => {
    const data = project(c);
    const input = await body(c.request);
    const item = {
      id: c.db.nextId(),
      projectId: data.project.id,
      category: requireText(input, "category"),
      workType: requireText(input, "category"),
      description: requireText(input, "description"),
      standardHours: Number(input.standardHours),
    };
    data.catalog.push(item);
    return json(item, 201);
  }),
  route("put", `${ONE}/effort-catalog/:itemId`, "effort-catalog", async (c) => {
    const item = project(c).catalog.find((entry) => entry.id === Number(c.params.itemId));
    if (!item) throw notFound();
    Object.assign(item, await body(c.request));
    return json(item);
  }),
  route("delete", `${ONE}/effort-catalog/:itemId`, "effort-catalog", (c) => {
    const data = project(c);
    data.catalog = data.catalog.filter((entry) => entry.id !== Number(c.params.itemId));
    return new HttpResponse(null, { status: 204 });
  }),

  route("get", `${ONE}/agreement-items`, "agreement-items", (c) => json(project(c).items)),
  route("get", `${ONE}/agreement-items/clarifications`, "agreement-items", (c) =>
    json(
      project(c)
        .items.filter((item) => item.confirmationStatus === "AMBIGUOUS")
        .map((item) => ({
          agreementItemId: item.id,
          type: item.type,
          currentValue: item.value,
          sourceQuote: item.sourceQuote,
          page: item.page,
          question: "Berapa putaran revisi yang kalian sepakati?",
        })),
    ),
  ),
  route("post", `${ONE}/agreement-items`, "agreement-items", async (c) => {
    const data = project(c);
    const item = {
      confirmationStatus: "PENDING",
      revisionsUsed: null,
      ...(await body(c.request)),
      id: c.db.nextId(),
      projectId: data.project.id,
    } as AgreementItem;
    data.items.push(item);
    return json(item, 201);
  }),
  route("put", `${ONE}/agreement-items/:itemId`, "agreement-items", async (c) => {
    const item = project(c).items.find((entry) => entry.id === Number(c.params.itemId));
    if (!item) throw notFound();
    Object.assign(item, await body(c.request));
    return json(item);
  }),
  route("post", `${ONE}/agreement-items/:itemId/resolve`, "agreement-items", async (c) => {
    const item = project(c).items.find((entry) => entry.id === Number(c.params.itemId));
    if (!item) throw notFound();
    item.value = requireText(await body(c.request), "answer");
    item.confirmationStatus = "CONFIRMED";
    return json(item);
  }),
  route("post", `${ONE}/agreements/ingest`, "ingest", async (c) => {
    const data = project(c);
    const input = await body(c.request);
    const text = requireText(input, "documentText");
    return ingestion(c.db, data, String(input.sourceName ?? "kontrak.txt"), text.length);
  }),
  route("post", `${ONE}/agreements/ingest-pdf`, "ingest", async (c) => {
    const data = project(c);
    const file = (await c.request.formData()).get("file");
    if (!(file instanceof File)) throw new MockFailure(400, "file is required");
    return ingestion(c.db, data, file.name, file.size);
  }),

  route("get", `${ONE}/milestones`, "milestones", (c) => json(project(c).milestones)),
  route("patch", `${ONE}/milestones/:milestoneId/status`, "milestones", async (c) => {
    const item = project(c).milestones.find((entry) => entry.id === Number(c.params.milestoneId));
    if (!item) throw notFound();
    const input = await body(c.request);
    item.status = requireText(input, "status") as "PAID" | "UNPAID";
    if (typeof input.dueDate === "string") item.dueDate = input.dueDate;
    item.paidDate = item.status === "PAID" ? new Date().toISOString().slice(0, 10) : null;
    return json(item);
  }),
  route("get", `${ONE}/reminders`, "reminders", (c) => json(project(c).reminders)),

  route("post", `${ONE}/chat/import`, "chat", async (c) => {
    const data = project(c);
    const input = await body(c.request);
    return json(importChat(c.db, data, input));
  }),
  route("get", `${ONE}/messages`, "messages", (c) => json(project(c).messages)),

  route("get", `${ONE}/findings`, "findings", (c) => json(project(c).findings)),
  route("post", `${ONE}/findings`, "findings", async (c) => {
    const data = project(c);
    const input = await body(c.request);
    const confidence = Number(input.confidence);
    const finding: Finding = {
      id: c.db.nextId(),
      projectId: data.project.id,
      type: confidence < 0.7 ? "AMBIGUOUS" : (requireText(input, "type") as Finding["type"]),
      evidenceType: input.type as Finding["evidenceType"],
      evidencePayload: JSON.stringify(input.evidencePayload ?? {}),
      confidence,
      estimatedHours: 0,
      estimatedCost: 0,
      deadlineShiftDays: 0,
      resolvedStrategy: null,
      commitmentResponseOption: null,
      firstCrossingMessageId: null,
      evidenceMessageIds: "",
      status: "OPEN",
      disclaimer: DISCLAIMER,
    };
    data.findings.push(finding);
    return json(
      {
        finding,
        requiresUserInput: confidence < 0.7,
        question: confidence < 0.7 ? "Bisa jelaskan konteksnya?" : "",
        disclaimer: DISCLAIMER,
      },
      201,
    );
  }),
  route("get", `${ONE}/hidden-bill`, "hidden-bill", (c) => json(hiddenBill(project(c)))),
  route("post", `${ONE}/findings/:findingId/strategy`, "findings", async (c) => {
    const data = project(c);
    const finding = data.findings.find((item) => item.id === Number(c.params.findingId));
    if (!finding) throw notFound();
    return json(strategyActions(c, data, finding, await body(c.request)), 201);
  }),
  route("post", "/api/v1/findings/:findingId/resolve", "findings", async (c) => {
    const { data, finding } = findFinding(c.db, Number(c.params.findingId));
    return json(strategyActions(c, data, finding, await body(c.request)), 201);
  }),

  route("get", `${ONE}/actions`, "actions", (c) => json(project(c).actions)),
  route("post", `${ONE}/findings/:findingId/actions`, "actions", async (c) => {
    const data = project(c);
    const finding = data.findings.find((item) => item.id === Number(c.params.findingId));
    if (!finding) throw notFound();
    const input = await body(c.request);
    const type = requireText(input, "type") as Action["type"];
    const draft =
      typeof input.customDraftContent === "string"
        ? input.customDraftContent
        : type === "DRAFT_MESSAGE" || type === "SEND_EMAIL"
          ? messageText(data)
          : changeOrderText(data, finding);
    return json(addAction(c.db, data, finding.id, type, draft), 201);
  }),
  route("get", "/api/v1/actions/:actionId", "actions", (c) => json(findAction(c).action)),
  route("put", "/api/v1/actions/:actionId", "actions", async (c) => {
    const { action } = findAction(c);
    if (action.status === "EXECUTED") throw new MockFailure(409, "Action already executed");
    action.draftContent = requireText(await body(c.request), "draftContent");
    // Editing invalidates any approval.
    Object.assign(action, {
      status: "DRAFT",
      payloadHash: null,
      tokenExpiresAt: null,
      approvedAt: null,
    });
    c.db.tokens.delete(action.id);
    return json(action);
  }),
  route("post", "/api/v1/actions/:actionId/approve", "approve", async (c) => {
    const { action } = findAction(c);
    if (action.status === "EXECUTED") throw new MockFailure(409, "Action already executed");
    const hash = await sha256(action.draftContent);
    const expiresAt = Date.now() + 10 * 60_000;
    const token = crypto.randomUUID();
    c.db.tokens.set(action.id, { token, hash, expiresAt });
    Object.assign(action, {
      status: "APPROVED",
      payloadHash: hash,
      tokenExpiresAt: new Date(expiresAt).toISOString(),
      approvedAt: new Date().toISOString(),
    });
    return json({
      action,
      approvalToken: token,
      tokenExpiresAt: action.tokenExpiresAt,
      payloadHash: hash,
      disclaimer: DISCLAIMER,
    });
  }),
  route("post", "/api/v1/actions/:actionId/reject", "actions", (c) => {
    const { action } = findAction(c);
    if (action.status === "EXECUTED") {
      throw new MockFailure(400, "Executed actions cannot be rejected");
    }
    action.status = "REJECTED";
    c.db.tokens.delete(action.id);
    return json(action);
  }),
  route("post", "/api/v1/actions/:actionId/execute", "execute", async (c) => {
    const { data, action } = findAction(c);
    const input = await body(c.request);
    if (action.status === "EXECUTED") throw new MockFailure(409, "Action already executed");
    if (action.status === "REJECTED") throw new MockFailure(400, "Rejected actions cannot run");
    if (action.tier === "T2") {
      const token = c.db.tokens.get(action.id);
      if (!token || token.token !== input.approvalToken || token.expiresAt < Date.now()) {
        throw new MockFailure(403, "Valid approval token required");
      }
      c.db.tokens.delete(action.id);
    }
    const fallback = Number(input.simulateEmailFailures ?? 0) >= 2;
    action.status = "EXECUTED";
    action.waMeUrl = fallback
      ? `https://wa.me/?text=${encodeURIComponent(action.draftContent)}`
      : null;
    return json({
      action,
      executed: true,
      fallbackChannel: fallback ? "WHATSAPP_WA_ME" : "",
      waMeUrl: action.waMeUrl ?? "",
      copyPasteText: fallback ? action.draftContent : "",
      attempts: fallback ? 2 : 1,
      updatedDeadline: action.type === "FINALIZE_CHANGE_ORDER" ? "2027-01-17" : null,
      rescheduledReminders: data.reminders,
      pdfSizeBytes: PDF.length,
      errorMessage: "",
      disclaimer: DISCLAIMER,
    });
  }),
  route("get", "/api/v1/actions/:actionId/change-order.pdf", "pdf", (c) => {
    findAction(c);
    return new HttpResponse(PDF, { headers: { "Content-Type": "application/pdf" } });
  }),

  route("post", `${ONE}/runs`, "runs", async (c) => {
    const data = project(c);
    const goal = requireText(await body(c.request), "goal");
    const run: MockRun = {
      runId: crypto.randomUUID(),
      projectId: data.project.id,
      goal,
      startedAt: Date.now(),
      resumedAt: null,
    };
    c.db.runs.set(run.runId, run);
    return json(toAgentRun(run, Date.now()), 202);
  }),
  route("get", "/api/v1/runs/:runId/stream", "stream", (c) => traceStream(c, findRun(c))),
  route("post", "/api/v1/runs/:runId/step", "runs", (c) => {
    const run = findRun(c);
    const after = Number(c.url.searchParams.get("afterSequence") ?? -1);
    return json({ run: toAgentRun(run, Date.now()), steps: stepsAt(run, Date.now(), after) });
  }),
  route("post", "/api/v1/runs/:runId/resume", "runs", async (c) => {
    const run = findRun(c);
    requireText(await body(c.request), "answer");
    if (statusAt(run, Date.now()) !== "WAITING_FOR_USER") {
      throw new MockFailure(409, "Run is not waiting for input");
    }
    run.resumedAt = Date.now();
    return json(toAgentRun(run, Date.now()), 202);
  }),
  route("get", "/api/v1/runs/:runId/export", "runs", (c) => {
    const run = findRun(c);
    const data = c.db.projects.find((item) => item.project.id === run.projectId);
    if (!data) throw notFound();
    return json({
      run: toAgentRun(run, Date.now()),
      traceSteps: stepsAt(run, Date.now()),
      findings: data.findings,
      actions: data.actions,
      hiddenBill: hiddenBill(data),
      disclaimer: DISCLAIMER,
    });
  }),

  route("post", "/api/v1/demo/seed", "demo", ({ db }) => {
    const existing = db.projects.find((data) => data.demoKey === coffeeShop.demoKey);
    if (existing) return json(seedResponse(existing, false));
    return json(seedResponse(seedProject(db, coffeeShop), true), 201);
  }),
  route("post", "/api/v1/demo/reset", "demo", ({ db }) => {
    db.runs.clear();
    db.tokens.clear();
    return json({
      projects: seedAllDemos(db).map((data) => seedResponse(data, true)),
      disclaimer: DISCLAIMER,
    });
  }),
];

function ingestion(db: Database, data: ProjectData, sourceName: string, length: number) {
  if (data.items.length === 0) {
    data.items = coffeeShop.agreementItems.map((item) => ({
      ...(item as Omit<AgreementItem, "id" | "projectId">),
      id: db.nextId(),
      projectId: data.project.id,
    }));
  }
  return json(
    {
      projectId: data.project.id,
      sourceName,
      status: "EXTRACTED",
      textLength: length,
      pageCount: coffeeShop.contract.length,
      message: "Data demo sintetis: hasil ekstraksi mengikuti kontrak contoh.",
      extractedItems: data.items,
      disclaimer: DISCLAIMER,
    },
    202,
  );
}

const CHAT_LINE =
  /^\[?(\d{1,2})\/(\d{1,2})\/(\d{2,4}),?\s+(\d{1,2})[.:](\d{2})(?:[.:]\d{2})?\]?\s*(?:-\s*)?([^:]+):\s*(.+)$/;

function importChat(db: Database, data: ProjectData, input: Body) {
  const freelancer = requireText(input, "freelancerName").toLowerCase();
  const lines = requireText(input, "text")
    .split(/\r?\n/)
    .filter((line) => line.trim());
  const inserted: Message[] = [];
  let parsed = 0;
  for (const line of lines) {
    const match = CHAT_LINE.exec(line);
    if (!match) continue;
    parsed += 1;
    const [, day, month, year, hour, minute, name, content] = match as unknown as string[];
    const pad = (value: string) => value.padStart(2, "0");
    const sentAt = `${year!.length === 2 ? `20${year}` : year}-${pad(month!)}-${pad(day!)}T${pad(hour!)}:${minute}:00`;
    const sender = name!.trim().toLowerCase() === freelancer ? "FREELANCER" : "CLIENT";
    const dedupHash = `${sentAt}|${sender}|${content}`;
    if (data.messages.some((message) => message.dedupHash === dedupHash)) continue;
    const message: Message = {
      id: db.nextId(),
      projectId: data.project.id,
      sentAt,
      sender,
      content: content!,
      sourceId: String(input.sourceId ?? "impor"),
      dedupHash,
    };
    data.messages.push(message);
    inserted.push(message);
  }
  return {
    projectId: data.project.id,
    parsedCount: parsed,
    insertedCount: inserted.length,
    duplicateCount: parsed - inserted.length,
    skippedLineCount: lines.length - parsed,
    insertedMessages: inserted,
  };
}
