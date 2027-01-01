import type { ReactNode } from "react";
import { RevisionTimeline } from "@/components/app/revision-timeline";
import { AmbiguousGlyph } from "@/components/brand/glyphs";
import { ImpactMath } from "@/components/landing/impact-math";
import { QuoteSerif } from "@/components/ui/quote-serif";
import { bento } from "@/content/landing";
import { ui } from "@/content/id";
import { formatDate, formatHours, formatIDR } from "@/lib/format";
import { cn } from "@/lib/cn";
import { coffeeHiddenBill, coffeeImpacts, coffeeMessages, coffeeShop } from "@/fixtures";

function Tile({
  title,
  caption,
  glass = false,
  className,
  children,
}: {
  title: string;
  caption: string;
  glass?: boolean;
  className?: string;
  children: ReactNode;
}) {
  return (
    <article
      className={cn(
        "flex min-w-0 flex-col justify-between gap-s5 border-r border-b border-line p-s4",
        glass && "bg-glass backdrop-blur-[3px]",
        className,
      )}
    >
      <div>
        <h3 className="text-title">{title}</h3>
        <p className={cn("mt-s1 text-ui", glass ? "text-text" : "text-text-2")}>{caption}</p>
      </div>
      <div className="min-w-0">{children}</div>
    </article>
  );
}

function Ledger() {
  return (
    <ul className="divide-y divide-line border-y border-line">
      {coffeeShop.agreementItems.map((item) => {
        const missing = item.confirmationStatus === "AMBIGUOUS";
        const value =
          item.type === "DEADLINE" ? formatDate(item.value) : missing ? null : item.value;
        return (
          <li key={item.type} className="py-s2">
            <p className="flex justify-between gap-s2 text-micro text-text-2">
              <span>{bento.ledger.types[item.type]}</span>
              <span className="tnum">{bento.ledger.page(item.page)}</span>
            </p>
            {missing ? (
              <p className="flex items-center gap-s1 text-ui font-medium text-warn">
                <AmbiguousGlyph />
                {bento.ledger.missing}
              </p>
            ) : (
              <p className="text-ui break-words">{value}</p>
            )}
            <p className="text-meta break-words text-text-2">“{item.sourceQuote}”</p>
            {missing ? <p className="mt-s1 text-meta">{bento.ledger.ask}</p> : null}
          </li>
        );
      })}
    </ul>
  );
}

function Crossing() {
  const revisions = [
    coffeeMessages.revisionOne,
    coffeeMessages.revisionTwo,
    coffeeMessages.revisionThree,
    coffeeMessages.revisionFour,
  ];
  return (
    <RevisionTimeline
      limit={2}
      limitLabel={bento.crossing.limit}
      crossedLabel={bento.crossing.crossed}
      markers={revisions.map((message, index) => ({
        label: bento.crossing.revision(index + 1),
        sentAt: message.sentAt,
        quote: message.content,
      }))}
    />
  );
}

function Bill() {
  const parts = [coffeeImpacts.dashboard, coffeeImpacts.revisions, coffeeImpacts.gallery];
  return (
    <div>
      <p className="tnum font-display text-[34px] leading-[1.15] tracking-[-0.04em]">
        {formatIDR(coffeeHiddenBill.cost)}
      </p>
      <p className="tnum text-ui">
        {formatHours(coffeeHiddenBill.hours)} x {formatIDR(coffeeShop.hourlyRate)}
      </p>
      <ul className="mt-s3 divide-y divide-line border-y border-line text-meta">
        {parts.map((part, index) => (
          <li key={bento.bill.parts[index]} className="flex justify-between gap-s2 py-s1">
            <span>{bento.bill.parts[index]}</span>
            <span className="tnum">{formatHours(part.hours)}</span>
          </li>
        ))}
      </ul>
      <p className="mt-s2 text-micro">
        {bento.bill.sample}. {ui.estimate}
      </p>
    </div>
  );
}

function Commitment() {
  return (
    <div>
      <p className="mb-s1 text-right text-micro text-text-2">{bento.commitment.from}</p>
      <p className="ml-auto w-fit max-w-full rounded-hero bg-surface-2 px-s3 py-s2 break-words">
        <QuoteSerif>{coffeeMessages.commitment.content}</QuoteSerif>
      </p>
      <ul className="mt-s3 divide-y divide-line border-y border-line">
        {bento.commitment.options.map((option) => (
          <li key={option} className="flex items-center gap-s2 py-s2 text-ui">
            <span
              aria-hidden="true"
              className="size-[9px] rounded-pill border border-line-strong"
            />
            {option}
          </li>
        ))}
      </ul>
    </div>
  );
}

function Proof() {
  return (
    <div>
      <div className="grid gap-px bg-line sm:grid-cols-2">
        {[
          { label: bento.proof.message, text: coffeeMessages.dashboard.content },
          { label: bento.proof.clause, text: coffeeShop.contract[0]!.text },
        ].map((card) => (
          <figure key={card.label} className="min-w-0 bg-surface p-s3">
            <figcaption className="text-micro text-text-2">{card.label}</figcaption>
            <blockquote className="mt-s1 text-meta break-words">“{card.text}”</blockquote>
          </figure>
        ))}
      </div>
      <p className="mt-s2 flex justify-between gap-s2 text-meta">
        <s className="text-text-2">{bento.proof.rejected}</s>
        <span className="text-danger">{bento.proof.rejectedNote}</span>
      </p>
    </div>
  );
}

/** Three flush columns; the ledger in the middle is deliberately the largest. */
export function Bento() {
  return (
    <section
      id="temuan"
      aria-labelledby="temuan-title"
      className="mx-auto max-w-[1200px] scroll-mt-[70px] px-gutter py-s7 min-[820px]:py-s9"
    >
      <h2 id="temuan-title" className="mb-s6 text-headline">
        {bento.heading}
      </h2>
      <div className="grid border-t border-l border-line min-[820px]:grid-cols-2 min-[1100px]:grid-cols-[1fr_1.3fr_1fr]">
        <div className="flex min-w-0 flex-col max-[1099px]:order-2">
          <Tile title={bento.crossing.title} caption={bento.crossing.caption} className="flex-1">
            <Crossing />
          </Tile>
          <Tile title={bento.math.title} caption={bento.math.caption} glass>
            <ImpactMath
              initialHours={coffeeImpacts.gallery.hours}
              hourlyRate={coffeeShop.hourlyRate}
            />
          </Tile>
        </div>
        <div className="flex min-w-0 flex-col max-[1099px]:order-1 max-[1099px]:col-span-full">
          <Tile title={bento.ledger.title} caption={bento.ledger.caption} className="flex-1">
            <Ledger />
          </Tile>
        </div>
        <div className="flex min-w-0 flex-col max-[1099px]:order-3">
          <Tile
            title={bento.commitment.title}
            caption={bento.commitment.caption}
            className="flex-1"
          >
            <Commitment />
          </Tile>
          <Tile title={bento.bill.title} caption={bento.bill.caption} glass>
            <Bill />
          </Tile>
        </div>
        <Tile
          title={bento.proof.title}
          caption={bento.proof.caption}
          className="order-4 col-span-full min-[820px]:grid min-[820px]:grid-cols-[minmax(0,1fr)_minmax(0,2fr)] min-[820px]:items-end"
        >
          <Proof />
        </Tile>
      </div>
    </section>
  );
}
