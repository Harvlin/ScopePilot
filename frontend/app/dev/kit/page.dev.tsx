import type { Metadata } from "next";
import { Providers } from "@/components/providers";
import { SkipLink } from "@/components/shell";
import { Kit } from "./kit";

export const metadata: Metadata = { title: "Dev kit", robots: { index: false } };

export default function KitPage() {
  return (
    <Providers>
      <SkipLink />
      <main id="main" className="mx-auto max-w-[1200px] px-gutter py-s7">
        <Kit />
      </main>
    </Providers>
  );
}
