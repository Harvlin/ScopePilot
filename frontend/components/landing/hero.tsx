import Link from "next/link";
import type { CSSProperties } from "react";
import {
  EstimateGlyph,
  TierApprovalGlyph,
  findingGlyphs,
  type GlyphProps,
} from "@/components/brand/glyphs";
import { HeroHeadline } from "@/components/landing/hero-headline";
import { ArrowDot, Button } from "@/components/ui/button";
import { hero } from "@/content/landing";
import { ui } from "@/content/id";
import type { FindingType } from "@/lib/api/adapters";

const cells: Array<{ label: string; Icon: (props: GlyphProps) => React.JSX.Element }> = [
  ...(Object.keys(ui.findingType) as FindingType[]).map((type) => ({
    label: ui.findingType[type],
    Icon: findingGlyphs[type],
  })),
  { label: hero.approval, Icon: TierApprovalGlyph },
  { label: hero.legal, Icon: EstimateGlyph },
];

// Halden's fade-up delays, in seconds.
const delays = [1.25, 1.32, 1.39, 1.46, 1.42, 1.49, 1.56, 1.63];
const delay = (seconds: number) => ({ "--d": `${seconds}s` }) as CSSProperties;

export function Hero() {
  return (
    <section className="relative flex min-h-[max(640px,100svh)] flex-col px-gutter pt-[max(96px,17svh)] pb-s4 min-[820px]:block min-[820px]:p-0">
      <div className="min-[820px]:absolute min-[820px]:top-[21.5svh] min-[820px]:left-gutter">
        <HeroHeadline />
      </div>
      <p
        className="fade-up mt-s4 max-w-[30em] text-base text-text-2 min-[820px]:absolute min-[820px]:top-[52svh] min-[820px]:left-gutter min-[820px]:mt-0 min-[820px]:max-w-[min(30em,38vw)] min-[820px]:text-lead"
        style={delay(1.15)}
      >
        {hero.support}
      </p>
      <div
        className="fade-up mt-s5 flex flex-wrap gap-s3 min-[820px]:absolute min-[820px]:bottom-[7.5svh] min-[820px]:left-gutter min-[820px]:mt-0"
        style={delay(1.3)}
      >
        <Button asChild size="lg">
          <Link href="/masuk" prefetch={false}>
            {hero.primary}
            <ArrowDot />
          </Link>
        </Button>
        <Button asChild size="lg" variant="secondary">
          <a href="#replay">{hero.secondary}</a>
        </Button>
      </div>

      <div className="mt-auto pt-s5 min-[820px]:absolute min-[820px]:top-[52svh] min-[820px]:right-0 min-[820px]:bottom-0 min-[820px]:flex min-[820px]:w-[46%] min-[820px]:flex-col min-[820px]:pt-0 min-[1024px]:w-1/2">
        <p
          className="fade-up mb-s3 text-meta text-text-2 min-[820px]:pr-gutter min-[820px]:text-right"
          style={delay(1.15)}
        >
          {hero.audience}
        </p>
        <ul
          aria-label={hero.gridLabel}
          className="grid flex-1 grid-cols-4 grid-rows-2 min-[820px]:min-h-0"
        >
          {cells.map(({ label, Icon }, index) => (
            <li
              key={label}
              className={`fade-up flex min-h-[76px] min-w-0 flex-col items-center justify-center gap-s2 border-l border-line px-s1 text-center text-[11px] leading-[1.3] min-[820px]:text-meta ${index >= 4 ? "border-t" : ""}`}
              style={delay(delays[index]!)}
            >
              <Icon size={24} />
              {label}
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
