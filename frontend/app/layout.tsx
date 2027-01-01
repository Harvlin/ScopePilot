import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { fontVariables } from "@/app/fonts";
import "@/app/globals.css";
import { SITE_URL } from "@/lib/site";

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  openGraph: { type: "website", locale: "id_ID", siteName: "ScopePilot" },
  twitter: { card: "summary_large_image" },
  title: {
    default: "ScopePilot: tahu kapan permintaan klien di luar kesepakatan",
    template: "%s | ScopePilot",
  },
  description:
    "Unggah kontrak dan ekspor chat WhatsApp. ScopePilot menemukan permintaan di luar kesepakatan, revisi berlebih, dan pembayaran terlambat, lengkap dengan bukti.",
  applicationName: "ScopePilot",
};

export const viewport: Viewport = {
  themeColor: "#000000",
  colorScheme: "dark",
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="id" className={fontVariables}>
      <body className="bg-bg font-body text-text">
        {children}
        <div className="grain" aria-hidden="true" />
      </body>
    </html>
  );
}
