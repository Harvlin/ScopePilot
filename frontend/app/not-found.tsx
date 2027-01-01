import Link from "next/link";
import { Shell, SkipLink } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { ui } from "@/content/id";

export default function NotFound() {
  return (
    <>
      <SkipLink />
      <Shell>
        <h1 className="text-headline">{ui.notFoundTitle}</h1>
        <p className="mt-s3 max-w-[60ch] text-base text-text-2">{ui.notFoundBody}</p>
        <Button asChild className="mt-s5">
          <Link href="/">{ui.home}</Link>
        </Button>
      </Shell>
    </>
  );
}
