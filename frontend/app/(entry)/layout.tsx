import type { ReactNode } from "react";
import { Providers } from "@/components/providers";
import { Shell, SkipLink } from "@/components/shell";

export default function EntryLayout({ children }: { children: ReactNode }) {
  return (
    <Providers>
      <SkipLink />
      <Shell>{children}</Shell>
    </Providers>
  );
}
