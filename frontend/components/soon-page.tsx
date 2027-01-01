import Link from "next/link";
import { Shell, SkipLink } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { ui } from "@/content/id";

/** Honest stand-in for routes scheduled for a later phase, so no link dead-ends. */
export function SoonPage({ description }: { description: string }) {
  return (
    <>
      <SkipLink />
      <Shell>
        <h1 className="text-headline">{ui.soonTitle}</h1>
        <p className="mt-s3 max-w-[60ch] text-base text-text-2">{description}</p>
        <Button asChild variant="secondary" className="mt-s5">
          <Link href="/">{ui.home}</Link>
        </Button>
      </Shell>
    </>
  );
}
