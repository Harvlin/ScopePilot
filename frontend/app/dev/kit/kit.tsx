"use client";

import { useState, useSyncExternalStore, type ReactNode } from "react";
import { findingGlyphs, tierGlyphs } from "@/components/brand/glyphs";
import { Logo } from "@/components/brand/logo";
import { BackendStatusView } from "@/components/ui/backend-status";
import { ArrowDot, Button } from "@/components/ui/button";
import { Checkbox, RadioGroup, Select, Switch } from "@/components/ui/choices";
import { CopyButton } from "@/components/ui/copy-button";
import {
  KeyValue,
  Kbd,
  Meter,
  StatusDot,
  StatusPill,
  Table,
  Td,
  Th,
  TypeTag,
} from "@/components/ui/data";
import { Field, Input, Textarea } from "@/components/ui/field";
import { Dt, Hours, Money } from "@/components/ui/format";
import {
  Accordion,
  AccordionItem,
  Dialog,
  DialogContent,
  DialogTrigger,
  Popover,
  PopoverContent,
  PopoverTrigger,
  SheetContent,
  Tab,
  TabList,
  TabPanel,
  Tabs,
  Tooltip,
} from "@/components/ui/overlays";
import { QuoteSerif } from "@/components/ui/quote-serif";
import { EmptyState, ErrorState, SkeletonList } from "@/components/ui/states";
import { Fingerprint, Term } from "@/components/ui/term";
import { toast } from "@/components/ui/toast";
import { ui } from "@/content/id";
import type { FindingType } from "@/lib/api/adapters";
import { ApiError } from "@/lib/api/errors";
import { contrastRatio } from "@/lib/contrast";

const findingTypes = Object.keys(ui.findingType) as FindingType[];
const tiers = ["T0", "T1", "T2"] as const;
const colours = [
  "bg",
  "surface",
  "surface-2",
  "text",
  "text-2",
  "text-3",
  "accent",
  "ok",
  "warn",
  "danger",
  "line-strong",
  "primary",
] as const;
const foregrounds = ["text", "text-2", "text-3", "accent", "ok", "warn", "danger"] as const;
const backgrounds = ["bg", "surface", "surface-2"] as const;
const typeScale = [
  ["text-display font-display font-medium", "Display: batas kesepakatan"],
  ["text-headline font-display font-medium", "Headline: tagihan tersembunyi"],
  ["text-title font-display font-medium", "Title: titik lewat batas"],
  ["text-lead", "Lead: setiap temuan punya bukti."],
  ["text-base", "Body 16: angkanya dihitung kode, bukan ditebak model."],
  ["text-ui", "UI 14: Kesepakatan, Temuan, Paket tindakan."],
  ["text-meta text-text-2", "Meta 13: diperbarui 31 Des 2026."],
  ["text-micro text-text-2", "Micro 12: estimasi, bukan nasihat hukum."],
  ["text-meta font-mono", "match_clauses 210 ms"],
] as const;

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="border-t border-line py-s7">
      <h2 className="mb-s5 text-title">{title}</h2>
      {children}
    </section>
  );
}

/** Each sample is shown on the page background and on a surface. */
function Surfaces({ children }: { children: ReactNode }) {
  return (
    <div className="grid border border-line lg:grid-cols-2">
      <div className="flex min-w-0 flex-col items-start gap-s3 bg-bg p-s4">{children}</div>
      <div className="flex min-w-0 flex-col items-start gap-s3 border-t border-line bg-surface p-s4 lg:border-t-0 lg:border-l">
        {children}
      </div>
    </div>
  );
}

const Row = ({ children }: { children: ReactNode }) => (
  <div className="flex w-full min-w-0 flex-wrap items-center gap-s3">{children}</div>
);

function Colours() {
  // Read the live custom properties, so the table can never drift from tokens.css.
  const raw = useSyncExternalStore(
    () => () => {},
    () => {
      const styles = getComputedStyle(document.documentElement);
      return colours.map((name) => styles.getPropertyValue(`--${name}`).trim()).join("|");
    },
    () => "",
  );
  const values: Record<string, string> = Object.fromEntries(
    raw.split("|").map((value, index) => [colours[index], value]),
  );

  return (
    <>
      <ul className="grid grid-cols-2 border-t border-l border-line sm:grid-cols-4 lg:grid-cols-6">
        {colours.map((name) => (
          <li key={name} className="border-r border-b border-line p-s2">
            <span
              className="block h-[50px] border border-line"
              style={{ background: `var(--${name})` }}
            />
            <span className="mt-s1 block text-meta">{name}</span>
            <code className="font-mono text-micro text-text-2">{values[name]}</code>
          </li>
        ))}
      </ul>
      <div className="mt-s5">
        <Table caption="Rasio kontras teks terhadap latar">
          <thead>
            <tr>
              <Th>Teks</Th>
              {backgrounds.map((bg) => (
                <Th key={bg}>di {bg}</Th>
              ))}
            </tr>
          </thead>
          <tbody>
            {foregrounds.map((fg) => (
              <tr key={fg}>
                <Td>{fg}</Td>
                {backgrounds.map((bg) => {
                  const ratio =
                    values[fg] && values[bg] ? contrastRatio(values[fg], values[bg]) : 0;
                  const verdict =
                    ratio >= 4.5 ? "AA" : ratio >= 3 ? "hanya 18px+" : "hanya dekoratif";
                  return <Td key={bg}>{ratio ? `${ratio.toFixed(2)} : 1, ${verdict}` : "…"}</Td>;
                })}
              </tr>
            ))}
          </tbody>
        </Table>
      </div>
    </>
  );
}

function Curve({ name, points }: { name: string; points: [number, number, number, number] }) {
  const [x1, y1, x2, y2] = points;
  return (
    <figure>
      <svg viewBox="-4 -4 108 108" className="h-[140px] w-[140px] border border-line">
        <title>{`Kurva ${name}`}</title>
        <path
          d={`M0 100 C ${x1 * 100} ${100 - y1 * 100}, ${x2 * 100} ${100 - y2 * 100}, 100 0`}
          fill="none"
          stroke="var(--accent)"
          strokeWidth="1.5"
        />
      </svg>
      <figcaption className="mt-s1 font-mono text-micro text-text-2">
        {name} ({points.join(", ")})
      </figcaption>
    </figure>
  );
}

export function Kit() {
  const [checked, setChecked] = useState(true);
  return (
    <>
      <header className="flex flex-wrap items-end justify-between gap-s4 pb-s6">
        <div>
          <Logo />
          <h1 className="mt-s3 text-headline">Komponen dan token</h1>
        </div>
        <p className="text-meta text-text-2">Hanya untuk pengembangan. Data demo sintetis.</p>
      </header>

      <Section title="Warna dan kontras">
        <Colours />
      </Section>

      <Section title="Skala huruf">
        <div className="flex flex-col gap-s4">
          {typeScale.map(([className, sample]) => (
            <p key={sample} className={className}>
              {sample}
            </p>
          ))}
          <p>
            <QuoteSerif>oke bisa kok sekalian</QuoteSerif>
          </p>
        </div>
      </Section>

      <Section title="Gerak">
        <div className="flex flex-wrap gap-s5">
          <Curve name="--ease" points={[0.22, 0.7, 0.2, 1]} />
          <Curve name="--t-ui" points={[0.42, 0, 0.58, 1]} />
        </div>
      </Section>

      <Section title="Tombol">
        <Surfaces>
          <Row>
            <Button>Setujui</Button>
            <Button variant="secondary">Tolak draf</Button>
            <Button variant="utility">Salin kode</Button>
            <Button variant="accent">Jalankan investigasi</Button>
            <Button variant="ghost">Lewati</Button>
            <Button variant="danger">Hapus proyek</Button>
          </Row>
          <Row>
            <Button disabled>Nonaktif</Button>
            <Button loading>Menyetujui</Button>
            <Button variant="secondary" loading>
              Menyimpan
            </Button>
          </Row>
          <Row>
            <Button size="lg">
              Buka demo
              <ArrowDot />
            </Button>
            <Button>
              Masuk
              <ArrowDot />
            </Button>
          </Row>
        </Surfaces>
      </Section>

      <Section title="Formulir">
        <Surfaces>
          <Field label="Nama proyek" hint="Dipakai pada judul change order.">
            <Input name="project" autoComplete="off" defaultValue="Landing Page Toko Kopi" />
          </Field>
          <Field label="Tarif per jam" error="Isi angka lebih dari 0.">
            <Input name="rate" inputMode="numeric" autoComplete="off" defaultValue="0" />
          </Field>
          <Field label="Kode ruang kerja">
            <Input name="code" disabled defaultValue="SP-XXXXX" />
          </Field>
          <Field label="Balasan untuk klien">
            <Textarea
              name="draft"
              defaultValue="Permintaan ini belum termasuk dalam kesepakatan kita."
            />
          </Field>
          <Field label="Nada balasan">
            <Select
              defaultValue="NEUTRAL"
              options={[
                { value: "WARM", label: "Hangat" },
                { value: "NEUTRAL", label: "Netral" },
                { value: "FIRM", label: "Tegas" },
              ]}
            />
          </Field>
          <Checkbox checked={checked} onCheckedChange={(value) => setChecked(value === true)}>
            Sertakan kutipan chat
          </Checkbox>
          <Checkbox disabled>Kirim salinan (belum tersedia)</Checkbox>
          <Switch defaultChecked>Ingatkan sebelum jatuh tempo</Switch>
          <Switch>Tampilkan pesan sistem</Switch>
          <RadioGroup
            aria-label="Strategi"
            defaultValue="nego"
            options={[
              { value: "free", label: "Gratiskan dan catat" },
              { value: "nego", label: "Negosiasikan" },
              { value: "reset", label: "Luruskan dengan sopan" },
            ]}
          />
        </Surfaces>
      </Section>

      <Section title="Tag, status, dan glyph">
        <Surfaces>
          <Row>
            {findingTypes.map((type) => (
              <TypeTag key={type} type={type} selected={type === "IMPLICIT_COMMITMENT"} />
            ))}
          </Row>
          <Row>
            {findingTypes.map((type) => {
              const Icon = findingGlyphs[type];
              return <Icon key={type} size={24} />;
            })}
          </Row>
          <Row>
            {tiers.map((tier) => {
              const Icon = tierGlyphs[tier];
              return (
                <span key={tier} className="inline-flex items-center gap-s1 text-meta">
                  <Icon />
                  {ui.tier[tier]}
                </span>
              );
            })}
          </Row>
          <Row>
            <StatusPill>Draf</StatusPill>
            <StatusPill tone="accent">Disetujui</StatusPill>
            <StatusPill tone="ok">Dijalankan</StatusPill>
            <StatusPill tone="warn">Menunggu</StatusPill>
            <StatusPill tone="danger">Gagal</StatusPill>
          </Row>
          <Row>
            <StatusDot tone="ok">Lunas</StatusDot>
            <StatusDot tone="warn">Jatuh tempo besok</StatusDot>
            <StatusDot tone="danger">Terlambat 11 hari</StatusDot>
          </Row>
          <BackendStatusView status="waking" elapsedSeconds={12} />
          <BackendStatusView status="ready" elapsedSeconds={3} />
          <BackendStatusView status="down" elapsedSeconds={60} onRetry={() => {}} />
        </Surfaces>
      </Section>

      <Section title="Data">
        <Surfaces>
          <div className="w-full">
            <Meter value={15} max={25} label="Anggaran agen" valueText="15 dari 25 panggilan" />
          </div>
          <div className="w-full">
            <Table caption="Termin pembayaran">
              <thead>
                <tr>
                  <Th>Termin</Th>
                  <Th className="text-right">Nilai</Th>
                  <Th>Status</Th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <Td>Termin 1</Td>
                  <Td className="text-right">
                    <Money value={5_000_000} />
                  </Td>
                  <Td>
                    <StatusDot tone="ok">Lunas</StatusDot>
                  </Td>
                </tr>
                <tr>
                  <Td>Termin 2</Td>
                  <Td className="text-right">
                    <Money value={5_000_000} />
                  </Td>
                  <Td>
                    <StatusDot tone="danger">Belum dibayar</StatusDot>
                  </Td>
                </tr>
              </tbody>
            </Table>
          </div>
          <div className="w-full">
            <KeyValue
              items={[
                { label: "Tambahan jam", value: <Hours value={22} /> },
                { label: "Tambahan biaya", value: <Money value={3_300_000} /> },
                { label: "Tenggat", value: <Dt value="2027-01-15T17:00:00" /> },
                { label: "Sidik draf", value: <Fingerprint value="9f2c4a11b07de3" /> },
                { label: "Istilah", value: <Term>scope creep</Term> },
                { label: "Tombol", value: <Kbd>Esc</Kbd> },
              ]}
            />
          </div>
          <CopyButton value="SP-DEMO" />
        </Surfaces>
      </Section>

      <Section title="Lapisan melayang">
        <Surfaces>
          <Row>
            <Tooltip content="Dihitung: 22 jam x Rp150.000">
              <Button variant="secondary">Tooltip</Button>
            </Tooltip>
            <Popover>
              <PopoverTrigger asChild>
                <Button variant="secondary">Popover</Button>
              </PopoverTrigger>
              <PopoverContent>
                <p className="text-ui">
                  Asumsi: <Hours value={6} /> kerja per hari.
                </p>
              </PopoverContent>
            </Popover>
            <Dialog>
              <DialogTrigger asChild>
                <Button variant="secondary">Dialog</Button>
              </DialogTrigger>
              <DialogContent title="Hapus proyek?" description="Temuan dan draf ikut terhapus.">
                <Button variant="danger">Hapus proyek</Button>
              </DialogContent>
            </Dialog>
            <Dialog>
              <DialogTrigger asChild>
                <Button variant="secondary">Lembar bawah</Button>
              </DialogTrigger>
              <SheetContent title="Pilih strategi">
                <Button>Negosiasikan</Button>
              </SheetContent>
            </Dialog>
          </Row>
          <Row>
            <Button variant="utility" onClick={() => toast({ title: "Disetujui" })}>
              Toast sukses
            </Button>
            <Button
              variant="utility"
              onClick={() =>
                toast({
                  title: "Draf ditolak",
                  action: { label: ui.undo, onClick: () => toast({ title: "Dikembalikan" }) },
                })
              }
            >
              Toast dengan aksi
            </Button>
            <Button
              variant="utility"
              onClick={() => toast({ title: "Gagal mengirim email", tone: "error" })}
            >
              Toast galat
            </Button>
          </Row>
          <div className="w-full">
            <Tabs defaultValue="open">
              <TabList aria-label="Filter temuan">
                <Tab value="open">Terbuka</Tab>
                <Tab value="done">Selesai</Tab>
                <Tab value="off" disabled>
                  Diabaikan
                </Tab>
              </TabList>
              <TabPanel value="open">Empat temuan terbuka.</TabPanel>
              <TabPanel value="done">Belum ada temuan yang selesai.</TabPanel>
            </Tabs>
          </div>
          <div className="w-full">
            <Accordion type="single" collapsible>
              <AccordionItem value="a" title="Mengapa butuh persetujuan?">
                Tindakan yang keluar dari sistem atau mengikat harga tidak berjalan sendiri.
              </AccordionItem>
            </Accordion>
          </div>
        </Surfaces>
      </Section>

      <Section title="Memuat, kosong, dan galat">
        <div className="grid gap-s5 lg:grid-cols-3">
          <SkeletonList rows={3} />
          <EmptyState
            title="Belum ada temuan"
            description="Jalankan investigasi untuk memeriksa chat terhadap kesepakatan."
            action={<Button variant="accent">Jalankan investigasi</Button>}
          />
          <ErrorState
            title="Temuan gagal dimuat"
            error={new ApiError({ status: 500, code: "Internal Server Error" })}
            onRetry={() => toast({ title: ui.retry })}
          />
        </div>
      </Section>
    </>
  );
}
