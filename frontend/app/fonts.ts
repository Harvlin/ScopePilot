import { Geist_Mono, Inter, Plus_Jakarta_Sans } from "next/font/google";

export const jakarta = Plus_Jakarta_Sans({
  subsets: ["latin"],
  weight: ["500", "600"],
  display: "swap",
  variable: "--font-jakarta",
  fallback: ["Outfit", "system-ui", "sans-serif"],
});

export const inter = Inter({
  subsets: ["latin"],
  display: "swap",
  variable: "--font-inter",
  fallback: ["system-ui", "Segoe UI", "sans-serif"],
});

export const geistMono = Geist_Mono({
  subsets: ["latin"],
  weight: ["400", "500"],
  display: "swap",
  variable: "--font-geist-mono",
  preload: false,
  fallback: ["ui-monospace", "Consolas", "monospace"],
});

export const fontVariables = `${jakarta.variable} ${inter.variable} ${geistMono.variable}`;
