import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/brand/logo";
import { ui } from "@/content/id";

export function SkipLink() {
  return (
    <a className="skip-link" href="#main">
      {ui.skip}
    </a>
  );
}

/** Header plus main landmark, shared by the entry, app and placeholder shells. */
export function Shell({ children }: { children?: ReactNode }) {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="flex h-[60px] shrink-0 items-center border-b border-line px-gutter">
        <Link href="/" className="hit rounded-control">
          <Logo />
        </Link>
      </header>
      <main
        id="main"
        tabIndex={-1}
        className="mx-auto w-full max-w-[1200px] flex-1 px-gutter py-s7"
      >
        {children}
      </main>
    </div>
  );
}
