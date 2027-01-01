import type { Metadata } from "next";
import { SoonPage } from "@/components/soon-page";

export const metadata: Metadata = { title: "Transparansi", robots: { index: false } };

export default function TransparencyPage() {
  return (
    <SoonPage description="Halaman transparansi akan menjelaskan cara agen bekerja, batasannya, dan hasil evaluasi pada data sintetis." />
  );
}
