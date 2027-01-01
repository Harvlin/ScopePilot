import { ImageResponse } from "next/og";
import { MARK_DOT, MARK_RING_PATH } from "@/components/brand/logo";

export const size = { width: 1200, height: 630 };
export const contentType = "image/png";
export const alt = "Ketahui kapan permintaan klien sudah di luar kesepakatan. ScopePilot.";

export default function OpenGraphImage() {
  return new ImageResponse(
    <div
      style={{
        width: "100%",
        height: "100%",
        display: "flex",
        flexDirection: "column",
        justifyContent: "space-between",
        padding: 80,
        color: "#ffffff",
        backgroundColor: "#000000",
        backgroundImage:
          "radial-gradient(ellipse 900px 520px at 50% -10%, rgb(0,54,89) 0%, rgb(0,15,26) 55%, rgb(0,0,0) 100%)",
      }}
    >
      <div style={{ display: "flex", alignItems: "center", gap: 18, fontSize: 36 }}>
        <svg width="52" height="52" viewBox="0 0 24 24">
          <path
            d={MARK_RING_PATH}
            fill="none"
            stroke="#ffffff"
            strokeWidth="2"
            strokeLinecap="round"
          />
          <circle {...MARK_DOT} fill="#0099ff" />
        </svg>
        ScopePilot
      </div>
      <div style={{ fontSize: 72, lineHeight: 1.08, letterSpacing: -2.5, maxWidth: 940 }}>
        Ketahui kapan permintaan klien sudah di luar kesepakatan.
      </div>
    </div>,
    size,
  );
}
