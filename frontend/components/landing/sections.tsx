import Link from "next/link";
import { tierGlyphs } from "@/components/brand/glyphs";
import { Logo } from "@/components/brand/logo";
import { LazySimulator } from "@/components/landing/lazy";
import { RichText } from "@/components/landing/split-text";
import { BackendStatus } from "@/components/ui/backend-status";
import { ArrowDot, Button } from "@/components/ui/button";
import { approval, closing, footer, limits, nav, workflow } from "@/content/landing";
import { ui } from "@/content/id";

const section = "mx-auto max-w-[1200px] scroll-mt-[70px] px-gutter py-s7 min-[820px]:py-s9";

export function Approval() {
  return (
    <section id="persetujuan" aria-labelledby="persetujuan-title" className={section}>
      <div className="grid gap-s6 min-[1024px]:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        <div className="min-w-0">
          <h2 id="persetujuan-title" className="max-w-[12em] text-headline">
            {approval.heading}
          </h2>
          <p className="mt-s3 max-w-[34em] text-base text-text-2">
            <RichText value={approval.text} />
          </p>
        </div>
        <LazySimulator />
      </div>
      <div className="mt-s7 grid border-t border-line min-[820px]:grid-cols-3">
        {(["T0", "T1", "T2"] as const).map((tier) => {
          const Icon = tierGlyphs[tier];
          return (
            <div
              key={tier}
              className="min-w-0 border-line py-s4 max-[819px]:border-b min-[820px]:border-l min-[820px]:px-s4 min-[820px]:first:border-l-0 min-[820px]:first:pl-0"
            >
              <h3 className="flex items-center gap-s2 text-lead">
                <span className={tier === "T2" ? "text-warn" : "text-text-2"}>
                  <Icon size={24} />
                </span>
                {ui.tier[tier]}
              </h3>
              <ul className="mt-s2 flex flex-col gap-s1">
                {approval.tiers[tier].map((tool) => (
                  <li key={tool}>
                    <code className="font-mono text-meta break-all text-text-2" translate="no">
                      {tool}
                    </code>
                  </li>
                ))}
              </ul>
            </div>
          );
        })}
      </div>
    </section>
  );
}

export function Workflow() {
  return (
    <section id="alur" aria-labelledby="alur-title" className={section}>
      <h2 id="alur-title" className="mb-s6 text-headline">
        {workflow.heading}
      </h2>
      <ol className="grid border-line max-[819px]:border-l min-[820px]:grid-cols-5 min-[820px]:border-t">
        {workflow.steps.map((step, index) => (
          <li
            key={step.title}
            className="relative min-w-0 max-[819px]:pb-s5 max-[819px]:pl-s4 min-[820px]:pt-s4 min-[820px]:pr-s3"
          >
            <span
              aria-hidden="true"
              className="absolute size-[7px] rounded-pill bg-accent max-[819px]:top-[7px] max-[819px]:-left-[4px] min-[820px]:-top-[4px] min-[820px]:left-0"
            />
            <p className="tnum font-mono text-meta text-text-2" aria-hidden="true">
              {index + 1}
            </p>
            <h3 className="mt-s1 text-lead">{step.title}</h3>
            <p className="mt-s1 text-ui text-text-2">{step.text}</p>
          </li>
        ))}
      </ol>
    </section>
  );
}

export function Limits() {
  return (
    <section aria-labelledby="batasan-title" className={section}>
      <h2 id="batasan-title" className="mb-s6 max-w-[16em] text-headline">
        {limits.heading}
      </h2>
      <ul className="grid gap-x-s6 min-[820px]:grid-cols-2">
        {limits.items.map((item, index) => (
          <li key={index} className="border-t border-line py-s3 text-base">
            <RichText value={item} />
          </li>
        ))}
      </ul>
    </section>
  );
}

export function Closing() {
  return (
    <section aria-labelledby="coba-title" className={section}>
      <h2 id="coba-title" className="text-display">
        {closing.heading}
      </h2>
      <p className="mt-s3 text-lead text-text-2">{closing.text}</p>
      <div className="mt-s5 flex flex-wrap gap-s3">
        <Button asChild size="lg">
          <Link href="/masuk" prefetch={false}>
            {closing.primary}
            <ArrowDot />
          </Link>
        </Button>
        <Button asChild size="lg" variant="secondary">
          <Link href="/transparansi" prefetch={false}>
            {closing.secondary}
          </Link>
        </Button>
      </div>
    </section>
  );
}

function FooterLink({ href, children }: { href: string; children: string }) {
  const external = href.startsWith("http");
  const className = "hit inline-block rounded-[4px] py-s1 text-meta hover:underline";
  return (
    <li>
      {external ? (
        <a href={href} className={className} target="_blank" rel="noopener noreferrer">
          {children}
        </a>
      ) : (
        <Link href={href} prefetch={false} className={className}>
          {children}
        </Link>
      )}
    </li>
  );
}

export function Footer() {
  const repository = process.env.NEXT_PUBLIC_REPO_URL;
  return (
    <footer className="border-t border-line">
      <div className="mx-auto max-w-[1200px] px-gutter pt-s7 pb-[max(30px,env(safe-area-inset-bottom))]">
        <div className="flex flex-wrap items-start justify-between gap-s6">
          <Logo />
          <div className="flex flex-wrap gap-s7">
            <nav aria-label={footer.product}>
              <h2 className="mb-s2 text-meta text-text-2">{footer.product}</h2>
              <ul>
                {nav.links.map((link) => (
                  <FooterLink key={link.href} href={`/${link.href}`}>
                    {link.label}
                  </FooterLink>
                ))}
              </ul>
            </nav>
            <nav aria-label={footer.sources}>
              <h2 className="mb-s2 text-meta text-text-2">{footer.sources}</h2>
              <ul>
                {repository ? <FooterLink href={repository}>{footer.repository}</FooterLink> : null}
                <FooterLink href="/transparansi">{footer.transparency}</FooterLink>
                <FooterLink href="/privasi">{footer.privacy}</FooterLink>
              </ul>
            </nav>
          </div>
        </div>
        <div className="mt-s6 flex flex-wrap items-center justify-between gap-s3 border-t border-line pt-s4">
          <p className="text-micro text-text-2">{footer.credit}</p>
          <BackendStatus />
        </div>
      </div>
    </footer>
  );
}
