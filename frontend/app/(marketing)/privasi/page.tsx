import type { Metadata } from "next";
import { SoonPage } from "@/components/soon-page";

export const metadata: Metadata = { title: "Privasi", robots: { index: false } };

export default function PrivacyPage() {
  return (
    <SoonPage description="Halaman privasi akan menjelaskan data apa yang disimpan. Data demo bersifat sintetis dan teksnya dikirim ke penyedia model bahasa." />
  );
}
