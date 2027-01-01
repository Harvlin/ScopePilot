import coffee from "@/fixtures/coffee-shop.json";
import logo from "@/fixtures/logo-umkm.json";
import video from "@/fixtures/video-promo.json";
import { WORK_HOURS_PER_DAY, computeImpact } from "@/lib/impact";

export { WORK_HOURS_PER_DAY, computeImpact };

export type ProjectFixture = typeof coffee | typeof logo | typeof video;

export const coffeeShop = coffee;
export const projectFixtures: ProjectFixture[] = [coffee, logo, video];

function hoursFor(category: string): number {
  return coffee.rateCard.find((item) => item.category === category)!.standardHours;
}

function message(fragment: string) {
  const index = coffee.messages.findIndex((item) => item.content.includes(fragment));
  if (index === -1) throw new Error(`Fixture message missing: ${fragment}`);
  return { index, ...coffee.messages[index]! };
}

export const coffeeMessages = {
  revisionOne: message("Revisi 1:"),
  revisionTwo: message("Revisi 2:"),
  revisionThree: message("Revisi tipis lagi"),
  revisionFour: message("Sekalian satu revisi lagi"),
  galleryRequest: message("section galeri foto"),
  commitment: message("oke bisa kok sekalian"),
  dashboard: message("dashboard admin sederhana"),
};

const rate = coffee.hourlyRate;
const revisionLimit = 2;
const revisionsUsed = 4;
const termin2 = coffee.milestones[1]!;
const overdueDays = 11;

export const coffeeImpacts = {
  dashboard: computeImpact(hoursFor("Dashboard"), rate),
  revisions: computeImpact((revisionsUsed - revisionLimit) * hoursFor("Revisi"), rate),
  gallery: computeImpact(hoursFor("Section"), rate),
};

const allImpacts = Object.values(coffeeImpacts);

export const coffeeHiddenBill = {
  hours: allImpacts.reduce((sum, item) => sum + item.hours, 0),
  cost: allImpacts.reduce((sum, item) => sum + item.cost, 0),
  days: Math.max(...allImpacts.map((item) => item.days)),
};

/** `messageIndex` is the position in the fixture's message list. */
export const coffeeFindings = [
  {
    type: "OUT_OF_SCOPE" as const,
    confidence: 0.96,
    ...coffeeImpacts.dashboard,
    messageIndex: coffeeMessages.dashboard.index,
    evidence: {
      message_quote: coffeeMessages.dashboard.content,
      related_deliverables: [coffee.agreementItems[0]!.value],
      clause: coffee.contract[0]!,
    },
  },
  {
    type: "REVISION_OVERAGE" as const,
    confidence: 0.92,
    ...coffeeImpacts.revisions,
    messageIndex: coffeeMessages.revisionThree.index,
    evidence: {
      message_quote: coffeeMessages.revisionThree.content,
      revision_limit: revisionLimit,
      revisions_used: revisionsUsed,
      clause: coffee.contract[3]!,
    },
  },
  {
    type: "IMPLICIT_COMMITMENT" as const,
    confidence: 0.88,
    ...coffeeImpacts.gallery,
    messageIndex: coffeeMessages.commitment.index,
    evidence: {
      freelancer_message_quote: coffeeMessages.commitment.content,
      client_request_quote: coffeeMessages.galleryRequest.content,
      clause: coffee.contract[4]!,
    },
  },
  {
    type: "LATE_PAYMENT" as const,
    confidence: 0.99,
    ...computeImpact(0, rate),
    messageIndex: message("Untuk termin 2 menyusul").index,
    evidence: {
      payment_milestone: {
        milestone_name: termin2.milestoneName,
        amount: termin2.amount,
        due_date: termin2.dueDate,
        status: termin2.status,
      },
      current_date: "2026-12-31",
      overdue_days: overdueDays,
      clause: coffee.contract[2]!,
    },
  },
];
