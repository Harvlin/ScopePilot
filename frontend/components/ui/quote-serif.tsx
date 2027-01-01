import type { ReactNode } from "react";
import { Instrument_Serif } from "next/font/google";

// Loaded only where this component is imported: the one editorial serif moment in the product.
const serif = Instrument_Serif({
  subsets: ["latin"],
  weight: "400",
  display: "swap",
  preload: false,
  fallback: ["Times New Roman", "serif"],
});

export function QuoteSerif({ children }: { children: ReactNode }) {
  return <q className={`${serif.className} text-[28px] leading-[1.15]`}>{children}</q>;
}
