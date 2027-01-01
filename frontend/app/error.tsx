"use client";

import { Button } from "@/components/ui/button";
import { ui } from "@/content/id";

export default function ErrorPage({ reset }: { error: Error; reset: () => void }) {
  return (
    <main id="main" className="mx-auto max-w-[1200px] px-gutter py-s7" role="alert">
      <h1 className="text-headline">{ui.errorTitle}</h1>
      <p className="mt-s3 max-w-[60ch] text-base text-text-2">{ui.errorBody}</p>
      <Button className="mt-s5" onClick={reset}>
        {ui.retry}
      </Button>
    </main>
  );
}
