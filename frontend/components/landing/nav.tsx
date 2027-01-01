"use client";

import Link from "next/link";
import { useRef, useState } from "react";
import { Logo } from "@/components/brand/logo";
import { nav } from "@/content/landing";
import { useReducedMotion, useScrollFrame } from "@/lib/motion";
import { clamp } from "@/lib/reveal";
import { cn } from "@/lib/cn";

export function Nav() {
  const [expanded, setExpanded] = useState(false);
  const reduced = useReducedMotion();
  const statement = useRef<HTMLElement | null>(null);
  const open = expanded || reduced;

  useScrollFrame((scrollY, height) => {
    statement.current ??= document.getElementById("statement");
    if (!statement.current) return;
    // Same progress the statement reveals with; the CTA joins once it passes 40%.
    setExpanded(clamp((scrollY / height - 0.56) / 2.03) > 0.4);
  });

  return (
    <header className="nav-in fixed top-[12px] right-gutter left-gutter z-50 flex h-[54px] items-center rounded-hero border border-line bg-surface pr-[10px] pl-[18px] min-[820px]:top-[20px] min-[820px]:h-[60px]">
      <Link href="/" className="hit rounded-control">
        <Logo />
      </Link>
      <nav
        aria-label={nav.label}
        className="absolute left-1/2 flex -translate-x-1/2 gap-[20px] max-[819px]:hidden min-[1024px]:gap-[31px]"
      >
        {nav.links.map((link) => (
          <a
            key={link.href}
            href={link.href}
            className="hit rounded-[4px] text-ui font-medium [transition:opacity_var(--t-ui)] hover:opacity-60"
          >
            {link.label}
          </a>
        ))}
      </nav>
      <div className="ml-auto flex items-center">
        <Link
          href="/masuk"
          prefetch={false}
          className="hit rounded-control px-[10px] text-ui font-medium"
        >
          {nav.signIn}
        </Link>
        <div
          inert={!open}
          className={cn(
            "h-[30px] origin-right overflow-hidden rounded-control [transition:scale_.35s_var(--ease),width_.65s_var(--ease)_.22s,margin_.35s_var(--ease)]",
            open
              ? "ml-[8px] w-[104px] scale-100 min-[820px]:ml-[16px] min-[820px]:w-[142px]"
              : "-ml-[42px] w-[42px] scale-0",
          )}
        >
          <Link
            href="/masuk"
            prefetch={false}
            className="grid h-[30px] w-[104px] place-items-center rounded-control bg-white text-meta font-medium whitespace-nowrap text-cta-ink focus-visible:-outline-offset-2 min-[820px]:w-[142px]"
          >
            <span className={cn("[transition:opacity_.4s_.45s]", !open && "opacity-0")}>
              {nav.demo}
            </span>
          </Link>
        </div>
      </div>
    </header>
  );
}
