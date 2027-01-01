import type { Metadata } from "next";
import { Bento } from "@/components/landing/bento";
import { GlowBowl } from "@/components/landing/glow-bowl";
import { Hero } from "@/components/landing/hero";
import { LazyReplay } from "@/components/landing/lazy";
import { Nav } from "@/components/landing/nav";
import { Approval, Closing, Footer, Limits, Workflow } from "@/components/landing/sections";
import { Split } from "@/components/landing/split";
import { Statement } from "@/components/landing/statement";

export const metadata: Metadata = { alternates: { canonical: "/" } };

const structuredData = {
  "@context": "https://schema.org",
  "@type": "SoftwareApplication",
  name: "ScopePilot",
  applicationCategory: "BusinessApplication",
  operatingSystem: "Web",
  inLanguage: "id",
  description:
    "Memeriksa kontrak dan chat WhatsApp untuk menemukan permintaan di luar kesepakatan, lengkap dengan bukti.",
};

export default function LandingPage() {
  return (
    <>
      <script type="application/ld+json">{JSON.stringify(structuredData)}</script>
      <noscript>
        <style>{".reveal [data-ch]{color:#fff!important}"}</style>
      </noscript>
      <GlowBowl />
      <Nav />
      <main id="main" tabIndex={-1}>
        <div className="relative z-10">
          <Hero />
          <Statement />
        </div>
        <Split>
          <LazyReplay />
        </Split>
        <div className="relative z-10 bg-bg">
          <Bento />
          <Approval />
          <Workflow />
          <Limits />
          <Closing />
        </div>
      </main>
      <div className="relative z-10 bg-bg">
        <Footer />
      </div>
    </>
  );
}
