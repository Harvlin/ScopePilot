export interface FieldError {
  field: string;
  message: string;
}

// The backend answers in English (see docs/frontend/BACKEND_GAPS.md), so the UI speaks by status.
function messageFor(status: number): string {
  if (status === 0) return "Tidak bisa menghubungi layanan. Periksa koneksi, lalu coba lagi.";
  if (status === 400) return "Ada isian yang belum sesuai. Periksa lagi, lalu kirim ulang.";
  if (status === 403) return "Persetujuan tidak berlaku untuk tindakan ini. Setujui lagi.";
  if (status === 404) return "Data tidak ditemukan di ruang kerja ini.";
  if (status === 409) return "Data sudah berubah. Muat ulang, lalu coba lagi.";
  if (status === 422) return "Bukti belum lengkap, jadi data ini ditolak.";
  if (status === 429) return "Terlalu banyak permintaan. Tunggu sebentar, lalu coba lagi.";
  return "Layanan gagal memproses permintaan. Coba lagi.";
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: FieldError[];
  readonly retryAfter: number | undefined;
  /** The server's own wording, kept for support copies. */
  readonly detail: string | undefined;

  constructor(init: {
    status: number;
    code: string;
    fieldErrors?: FieldError[];
    retryAfter?: number;
    detail?: string;
  }) {
    super(messageFor(init.status));
    this.name = "ApiError";
    this.status = init.status;
    this.code = init.code;
    this.fieldErrors = init.fieldErrors ?? [];
    this.retryAfter = init.retryAfter;
    this.detail = init.detail;
  }

  get retryable(): boolean {
    return this.status === 0 || this.status === 429 || this.status >= 500;
  }

  static network(cause: unknown): ApiError {
    return new ApiError({
      status: 0,
      code: "network",
      detail: cause instanceof Error ? cause.message : String(cause),
    });
  }

  /** Parses the backend body {timestamp,status,error,message,path,errors[]}. */
  static fromResponse(response: Response, body: unknown): ApiError {
    const record = (body && typeof body === "object" ? body : {}) as Record<string, unknown>;
    const retryAfter = Number(response.headers.get("Retry-After"));
    return new ApiError({
      status: response.status,
      code: typeof record.error === "string" ? record.error : response.statusText || "error",
      detail: typeof record.message === "string" ? record.message : undefined,
      fieldErrors: Array.isArray(record.errors) ? (record.errors as FieldError[]) : [],
      retryAfter: retryAfter > 0 ? retryAfter : undefined,
    });
  }

  toSupportText(): string {
    return [`status: ${this.status}`, `code: ${this.code}`, `detail: ${this.detail ?? "-"}`].join(
      "\n",
    );
  }
}
