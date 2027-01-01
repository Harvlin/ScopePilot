import type {
  Action,
  AgreementItem,
  CatalogItem,
  Finding,
  HiddenBill,
  Message,
  Milestone,
  Project,
  Reminder,
} from "@/lib/api/adapters";
import type { MockRun } from "@/lib/api/mock/run-engine";
import { formatDays, formatHours, formatIDR } from "@/lib/format";
import {
  coffeeFindings,
  coffeeShop,
  computeImpact,
  projectFixtures,
  type ProjectFixture,
} from "@/fixtures";

export const DISCLAIMER = "Estimate only, not legal advice.";

export interface ProjectData {
  project: Project;
  demoKey: string | null;
  catalog: CatalogItem[];
  items: AgreementItem[];
  milestones: Milestone[];
  messages: Message[];
  findings: Finding[];
  actions: Action[];
  reminders: Reminder[];
}

export interface Database {
  projects: ProjectData[];
  runs: Map<string, MockRun>;
  tokens: Map<number, { token: string; hash: string; expiresAt: number }>;
  nextId: () => number;
}

const databases = new Map<string, Database>();

export function resetMockStore(): void {
  databases.clear();
}

/** One isolated database per workspace key, like the backend. */
export function database(workspaceKey: string): Database {
  let db = databases.get(workspaceKey);
  if (!db) {
    let id = 0;
    db = { projects: [], runs: new Map(), tokens: new Map(), nextId: () => ++id };
    databases.set(workspaceKey, db);
  }
  return db;
}

export function seedProject(db: Database, fixture: ProjectFixture): ProjectData {
  const projectId = db.nextId();
  const data: ProjectData = {
    project: {
      id: projectId,
      name: fixture.name,
      clientName: fixture.clientName,
      hourlyRate: fixture.hourlyRate,
      status: "ACTIVE",
      demo: true,
    },
    demoKey: fixture.demoKey,
    catalog: fixture.rateCard.map((item) => ({
      id: db.nextId(),
      projectId,
      workType: item.category,
      ...item,
    })),
    items: fixture.agreementItems.map((item) => ({
      id: db.nextId(),
      projectId,
      ...(item as Omit<AgreementItem, "id" | "projectId">),
    })),
    milestones: fixture.milestones.map((item) => ({
      id: db.nextId(),
      projectId,
      ...(item as Omit<Milestone, "id" | "projectId">),
    })),
    messages: fixture.messages.map((item) => ({
      id: db.nextId(),
      projectId,
      sentAt: item.sentAt,
      sender: item.sender as Message["sender"],
      content: item.content,
      sourceId: "demo-seed",
      dedupHash: `${item.sentAt}|${item.sender}|${item.content}`,
    })),
    findings: [],
    actions: [],
    reminders: [],
  };
  db.projects.push(data);
  return data;
}

export function seedAllDemos(db: Database): ProjectData[] {
  db.projects = db.projects.filter((data) => !data.project.demo);
  return projectFixtures.map((fixture) => seedProject(db, fixture));
}

/** What a completed run leaves behind on the coffee-shop project. */
export function applyRunResults(db: Database, data: ProjectData): void {
  if (data.demoKey !== coffeeShop.demoKey || data.findings.length > 0) return;
  data.findings = coffeeFindings.map((finding) => ({
    id: db.nextId(),
    projectId: data.project.id,
    type: finding.type,
    evidenceType: finding.type,
    evidencePayload: JSON.stringify(finding.evidence),
    confidence: finding.confidence,
    estimatedHours: finding.hours,
    estimatedCost: finding.cost,
    deadlineShiftDays: finding.days,
    resolvedStrategy: null,
    commitmentResponseOption: null,
    firstCrossingMessageId: data.messages[finding.messageIndex]!.id,
    evidenceMessageIds: String(data.messages[finding.messageIndex]!.id),
    status: "OPEN",
    disclaimer: DISCLAIMER,
  }));
  const outOfScope = data.findings[0]!;
  addAction(db, data, outOfScope.id, "DRAFT_CHANGE_ORDER", changeOrderText(data, outOfScope));
  addAction(db, data, outOfScope.id, "DRAFT_MESSAGE", messageText(data));
  addAction(db, data, outOfScope.id, "FINALIZE_CHANGE_ORDER", changeOrderText(data, outOfScope));
  data.reminders.push({
    id: db.nextId(),
    projectId: data.project.id,
    type: "INVOICE",
    scheduledAt: "2027-01-02T09:00:00",
    status: "SCHEDULED",
  });
}

export function changeOrderText(data: ProjectData, finding: Finding): string {
  const impact = computeImpact(finding.estimatedHours, data.project.hourlyRate);
  return [
    `Change order untuk ${data.project.name}`,
    `Tambahan jam: ${formatHours(impact.hours)}`,
    `Tambahan biaya: ${formatIDR(impact.cost)}`,
    `Geser tenggat: ${formatDays(impact.days)}`,
    "Estimasi, bukan nasihat hukum.",
  ].join("\n");
}

export function messageText(data: ProjectData): string {
  return `Halo ${data.project.clientName}, permintaan ini belum termasuk dalam kesepakatan kita. Saya sudah siapkan change order supaya lingkup, biaya, dan jadwalnya jelas sebelum saya kerjakan.`;
}

export function addAction(
  db: Database,
  data: ProjectData,
  findingId: number,
  type: Action["type"],
  draftContent: string,
): Action {
  const tier: Action["tier"] =
    type === "FINALIZE_CHANGE_ORDER" || type === "SEND_EMAIL" ? "T2" : "T1";
  const action: Action = {
    id: db.nextId(),
    findingId,
    type,
    draftContent,
    tier,
    status: "DRAFT",
    payloadHash: null,
    tokenExpiresAt: null,
    approvedAt: null,
    waMeUrl: null,
    errorMessage: null,
    disclaimer: DISCLAIMER,
  };
  data.actions.push(action);
  return action;
}

export function hiddenBill(data: ProjectData): HiddenBill {
  const open = data.findings.filter((finding) => finding.status !== "DISMISSED");
  const sum = (items: Finding[], pick: (finding: Finding) => number) =>
    items.reduce((total, finding) => total + pick(finding), 0);
  const maxShift = (items: Finding[]) =>
    Math.max(0, ...items.map((finding) => finding.deadlineShiftDays));
  const types = [...new Set(open.map((finding) => finding.type))];
  return {
    projectId: data.project.id,
    totalUnbilledHours: sum(open, (f) => f.estimatedHours),
    totalExtraCost: sum(open, (f) => f.estimatedCost),
    maxDeadlineShiftDays: maxShift(open),
    findingCount: open.length,
    breakdownByType: types.map((type) => {
      const items = open.filter((finding) => finding.type === type);
      return {
        type,
        count: items.length,
        hours: sum(items, (f) => f.estimatedHours),
        cost: sum(items, (f) => f.estimatedCost),
        maxDeadlineShiftDays: maxShift(items),
      };
    }),
    disclaimer: DISCLAIMER,
  };
}
