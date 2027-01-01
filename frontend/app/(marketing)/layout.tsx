import type { ReactNode } from "react";
import { SkipLink } from "@/components/shell";

// Marketing pages bring their own header, main#main and footer.
export default function MarketingLayout({ children }: { children: ReactNode }) {
  return (
    <>
      <SkipLink />
      {children}
    </>
  );
}
