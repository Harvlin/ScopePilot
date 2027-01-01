import type { RunPhase } from "@/lib/api/adapters";
import { formatHours, formatIDR } from "@/lib/format";
import { WORK_HOURS_PER_DAY, coffeeFindings, coffeeHiddenBill, coffeeShop } from "@/fixtures";

export interface ScriptStep {
  /** Offset from run start (before the question) or from the answer (after it). */
  atMs: number;
  phase: RunPhase;
  tool: string;
  args: Record<string, unknown>;
  resultSummary: string;
  reasoning: string;
  durationMs: number;
  failed?: boolean;
}

const rate = coffeeShop.hourlyRate;
const bill = coffeeHiddenBill;
const changeOrderItems = coffeeFindings.filter((finding) => finding.hours > 0);

export const QUESTION =
  "Kontrak menyebut “revisi yang wajar” tanpa angka. Berapa putaran revisi yang kalian sepakati?";
export const ANSWER = "Maksimal 2 putaran revisi.";

export const beforeQuestion: ScriptStep[] = [
  {
    atMs: 800,
    phase: "TRIAGE",
    tool: "parse_document",
    args: { source: "kontrak-toko-kopi.txt" },
    resultSummary: "5 pasal terbaca dari kontrak.",
    reasoning: "Perlu dasar kesepakatan sebelum membaca chat.",
    durationMs: 640,
  },
  {
    atMs: 2200,
    phase: "TRIAGE",
    tool: "read_chat_window",
    args: { scope: "all" },
    resultSummary: `${coffeeShop.messages.length} pesan dibaca, 3 pesan sistem dilewati.`,
    reasoning: "Pelanggaran batas sering tersebar di banyak pesan.",
    durationMs: 1180,
  },
  {
    atMs: 4000,
    phase: "TRIAGE",
    tool: "triage_candidates",
    args: { messages: coffeeShop.messages.length },
    resultSummary: "Kandidat dikelompokkan: revisi, permintaan baru, pembayaran, komitmen.",
    reasoning: "Verifikasi cukup pada pesan yang mencurigakan.",
    durationMs: 1420,
  },
  {
    atMs: 5600,
    phase: "TRIAGE",
    tool: "query_ledger",
    args: { fields: ["revision_limit", "milestones", "deadline"] },
    resultSummary: "Batas revisi tidak ditemukan. Termin 2 belum dibayar.",
    reasoning: "Jumlah revisi hanya bisa dinilai jika batasnya diketahui.",
    durationMs: 90,
  },
  {
    atMs: 7400,
    phase: "TRIAGE",
    tool: "ask_user",
    args: { question: QUESTION },
    resultSummary: "Menunggu jawabanmu.",
    reasoning: "Agen tidak menebak batas yang tidak tertulis.",
    durationMs: 12,
  },
];

export const afterQuestion: ScriptStep[] = [
  {
    atMs: 1200,
    phase: "VERIFICATION",
    tool: "update_ledger",
    args: { revision_limit: 2 },
    resultSummary: "Batas revisi dicatat: 2 putaran.",
    reasoning: "Jawabanmu menjadi bagian dari kesepakatan.",
    durationMs: 140,
  },
  {
    atMs: 2600,
    phase: "VERIFICATION",
    tool: "query_ledger",
    args: { fields: ["revision_limit", "revisions_used"] },
    resultSummary: "Revisi terpakai 4 dari batas 2.",
    reasoning: "Revisi ketiga adalah titik lewat batas.",
    durationMs: 80,
  },
  {
    atMs: 5200,
    phase: "VERIFICATION",
    tool: "match_clauses",
    args: { candidates: ["dashboard admin", "galeri foto"] },
    resultSummary: "Gagal: model tidak menjawab dalam 20\u00a0dtk. Dicoba ulang satu kali.",
    reasoning: "Kegagalan sementara layak diulang sekali.",
    durationMs: 20_000,
    failed: true,
  },
  {
    atMs: 6800,
    phase: "VERIFICATION",
    tool: "match_clauses",
    args: { candidates: ["dashboard admin", "galeri foto"], mode: "keyword_fallback" },
    resultSummary: "Lewat pencocokan kata kunci: dashboard admin dan galeri tidak ada di 5 pasal.",
    reasoning: "Percobaan kedua gagal, jadi pakai pencocokan deterministik.",
    durationMs: 210,
  },
  {
    atMs: 9000,
    phase: "IMPACT_AND_ACTION",
    tool: "estimate_impact",
    args: {
      hours: bill.hours,
      hourly_rate: rate,
      work_hours_per_day: WORK_HOURS_PER_DAY,
    },
    resultSummary: `${formatHours(bill.hours)} x ${formatIDR(rate)} = ${formatIDR(bill.cost)}.`,
    reasoning: "Semua angka dihitung kode dari katalog jam kerja.",
    durationMs: 35,
  },
  {
    atMs: 11_200,
    phase: "IMPACT_AND_ACTION",
    tool: "draft_change_order",
    args: { items: changeOrderItems.length },
    resultSummary: `Draf change order ${formatIDR(bill.cost)} disusun.`,
    reasoning: "Pekerjaan di luar kesepakatan perlu ditulis dulu.",
    durationMs: 1650,
  },
  {
    atMs: 13_200,
    phase: "IMPACT_AND_ACTION",
    tool: "draft_message",
    args: { tone: "NEUTRAL" },
    resultSummary: "Draf balasan untuk Toko Kopi disusun.",
    reasoning: "Nada netral menjaga hubungan dengan klien.",
    durationMs: 1340,
  },
  {
    atMs: 15_000,
    phase: "IMPACT_AND_ACTION",
    tool: "schedule_reminder",
    args: { type: "INVOICE" },
    resultSummary: "Pengingat termin 2 dijadwalkan.",
    reasoning: "Termin 2 sudah lewat jatuh tempo.",
    durationMs: 60,
  },
  {
    atMs: 17_600,
    phase: "IMPACT_AND_ACTION",
    tool: "finalize_change_order",
    args: { requires: "approval_token" },
    resultSummary: "Menunggu persetujuanmu.",
    reasoning: "Mengikat harga dan tenggat hanya boleh atas persetujuanmu.",
    durationMs: 8,
  },
];

/** How long after the last step the run reports COMPLETED. */
export const COMPLETION_TAIL_MS = 600;
