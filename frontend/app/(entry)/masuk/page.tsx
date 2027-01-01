import type { Metadata } from "next";
import Link from "next/link";
import { BackendStatus } from "@/components/ui/backend-status";
import { Button } from "@/components/ui/button";

export const metadata: Metadata = { title: "Masuk", robots: { index: false } };

export default function EntryPage() {
  return (
    <div className="flex flex-col items-start gap-s4">
      <h1 className="text-headline">Demo belum bisa dibuka</h1>
      <p className="max-w-[60ch] text-base text-text-2">
        Halaman masuk dan proyek contoh sedang dibangun pada tahap berikutnya.
      </p>
      <BackendStatus />
      <Button asChild variant="secondary">
        <Link href="/">Ke beranda</Link>
      </Button>
    </div>
  );
}
