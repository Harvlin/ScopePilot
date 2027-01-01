/** A string with foreign terms marked, rendered through <Term>. */
export type Rich = Array<string | { term: string }>;

export const nav = {
  links: [
    { href: "#replay", label: "Cara kerja" },
    { href: "#temuan", label: "Temuan" },
    { href: "#persetujuan", label: "Persetujuan" },
  ],
  signIn: "Masuk",
  demo: "Buka demo",
  label: "Utama",
};

export const hero = {
  headline: ["Ketahui kapan permintaan klien", "sudah di luar kesepakatan."],
  support:
    "Setiap temuan lengkap dengan kutipan chat dan pasal kontrak. Angkanya dihitung kode, bukan ditebak model.",
  audience: "Untuk freelancer web dan desain yang bekerja lewat WhatsApp.",
  primary: "Buka demo",
  secondary: "Lihat cara kerja",
  gridLabel: "Yang diperiksa ScopePilot",
  approval: "Persetujuan wajib",
  legal: "Bukan nasihat hukum",
};

export const statement: Array<Rich> = [
  [{ term: "Scope creep" }, " jarang datang dari satu permintaan besar."],
  ["Ia datang dari puluhan “boleh, sekalian ya” kecil,"],
  ["dan sering kali kamu sendiri yang mengiyakan."],
];

export const split = {
  heading: "Agen yang membaca seluruh chat, bukan satu pesan.",
  rowTitle: "Freelancer web dan desain",
  rowText:
    "Unggah kontrak dan ekspor chat WhatsApp. ScopePilot menyelidiki sendiri: menghitung revisi yang terpakai, menemukan pesan pertama yang melewati batas, dan menjumlahkan pekerjaan gratis yang sudah terlanjur diberikan.",
  caption: "Rekaman sesi pada data demo sintetis.",
};

export const replay = {
  region: "Rekaman investigasi",
  plan: "Rencana: baca kontrak dan chat, periksa kandidat, hitung dampak, susun draf.",
  budget: "Anggaran agen",
  calls: (used: number, max: number) => `${used} dari ${max} panggilan`,
  pause: "Jeda",
  play: "Lanjut",
  restart: "Ulangi",
  steps: "Langkah investigasi",
  args: "Argumen",
  result: "Hasil",
  reason: "Alasan",
  answerLabel: "Jawabanmu",
  failed: "Gagal",
  waiting: "Langkah pertama belum berjalan.",
};

export const bento = {
  heading: "Yang dihasilkan agen",
  ledger: {
    title: "Kesepakatan",
    caption:
      "Kontrak jadi catatan terstruktur yang kamu konfirmasi. Kalau batas revisi tidak tertulis, agen bertanya, bukan menebak.",
    missing: "Batas revisi tidak ditemukan",
    ask: "Agen bertanya: berapa putaran revisi yang kalian sepakati?",
    page: (page: number) => `hal. ${page}`,
    types: {
      DELIVERABLE: "Lingkup",
      PRICE: "Harga",
      PAYMENT: "Pembayaran",
      MILESTONE: "Termin",
      DEADLINE: "Tenggat",
      REVISION_LIMIT: "Batas revisi",
    } as Record<string, string>,
  },
  crossing: {
    title: "Titik lewat batas",
    caption: "Revisi ketiga melewati batas dua revisi. Pesannya ditandai lengkap dengan waktunya.",
    limit: "Batas 2 revisi",
    revision: (n: number) => `Revisi ${n}`,
    crossed: "melewati batas",
  },
  bill: {
    title: "Tagihan tersembunyi",
    caption: "Jumlah semua pekerjaan di luar kesepakatan, dalam jam dan rupiah.",
    sample: "Contoh dari data demo sintetis",
    parts: ["Dashboard admin", "Dua revisi tambahan", "Section galeri"],
  },
  commitment: {
    title: "Komitmen implisit",
    caption:
      "Kadang yang mengiyakan adalah kamu. ScopePilot menandainya dan menawarkan tiga jalan keluar.",
    from: "Pesanmu",
    options: ["Gratiskan dan catat", "Negosiasikan", "Luruskan dengan sopan"],
  },
  proof: {
    title: "Bukti di setiap temuan",
    caption: "Temuan tanpa kutipan pesan dan pasal ditolak sebelum sampai ke layarmu.",
    message: "Pesan",
    clause: "Pasal",
    rejected: "Temuan tanpa bukti",
    rejectedNote: "Ditolak",
  },
  math: {
    title: "Hitungan oleh kode",
    caption:
      "Jam, biaya, dan geseran tenggat dihitung kode dari tarifmu. Asumsinya tampil dan bisa diedit.",
    hours: "Jam untuk section galeri",
    shift: (days: string) => `Tenggat bergeser ${days}, dengan 6 jam kerja per hari.`,
  },
};

export const approval = {
  heading: "Tidak ada yang keluar tanpa klik darimu.",
  text: [
    "Agen boleh membaca, menghitung, dan menyusun draf. Mengirim pesan, mengikat harga atau tenggat, dan memfinalisasi ",
    { term: "change order" },
    " menunggu persetujuanmu. Persetujuan terkunci pada isi draf: ubah satu kata dan kamu perlu menyetujui lagi.",
  ] as Rich,
  tiers: {
    T0: ["parse_document", "read_chat_window", "match_clauses", "estimate_impact"],
    T1: ["update_ledger", "draft_change_order", "draft_message", "schedule_reminder"],
    T2: ["finalize_change_order", "send_email"],
  },
  simulator: {
    label: "Draf change order",
    draft:
      "Tambahan dashboard admin sederhana untuk Toko Kopi: 12 jam, Rp1.800.000. Tenggat bergeser 2 hari.",
    approve: "Setujui",
    idle: "Belum disetujui",
    locked: "Persetujuan terkunci pada isi ini",
    stale: "Persetujuan tidak berlaku, setujui lagi",
    note: "Simulasi di browser. Gerbang sesungguhnya berjalan di server.",
    unsupported: "Browser ini tidak bisa menghitung sidik draf.",
  },
};

export const workflow = {
  heading: "Alur kerja",
  steps: [
    { title: "Unggah kontrak", text: "PDF berisi teks atau teks yang ditempel." },
    {
      title: "Konfirmasi kesepakatan",
      text: "Periksa lingkup, batas revisi, termin, dan tenggat.",
    },
    { title: "Impor chat WhatsApp", text: "Ekspor chat dari Android atau iOS tanpa media." },
    { title: "Jalankan investigasi", text: "Agen memeriksa chat dan bertanya kalau ragu." },
    { title: "Setujui tindakan", text: "Baca draf, ubah bila perlu, lalu setujui satu per satu." },
  ],
};

export const limits = {
  heading: "Yang belum bisa dilakukan ScopePilot.",
  items: [
    ["Tidak membaca ", { term: "voice note" }, ", panggilan, dan gambar."],
    ["PDF hasil pindai belum didukung."],
    ["Ekspor chat bisa tidak tersedia pada chat yang dibatasi WhatsApp."],
    ["Hasilnya estimasi, bukan nasihat hukum."],
    ["Data demo bersifat sintetis dan teksnya dikirim ke penyedia model bahasa."],
  ] as Rich[],
};

export const closing = {
  heading: "Coba pada proyek contoh.",
  text: "Tiga proyek sintetis sudah disiapkan. Tanpa akun.",
  primary: "Buka demo",
  secondary: "Baca transparansi",
};

export const footer = {
  product: "Produk",
  sources: "Sumber",
  repository: "Repositori",
  transparency: "Transparansi",
  privacy: "Privasi",
  credit: "Dibuat untuk Tech League 2026, GDGoC IPB University.",
};
