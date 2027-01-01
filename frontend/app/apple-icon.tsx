import { ImageResponse } from "next/og";
import { MARK_DOT, MARK_RING_PATH } from "@/components/brand/logo";

export const size = { width: 180, height: 180 };
export const contentType = "image/png";

export default function AppleIcon() {
  return new ImageResponse(
    <div
      style={{
        width: "100%",
        height: "100%",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        background: "#000000",
      }}
    >
      <svg width="132" height="132" viewBox="0 0 24 24">
        <path
          d={MARK_RING_PATH}
          fill="none"
          stroke="#ffffff"
          strokeWidth="2"
          strokeLinecap="round"
        />
        <circle {...MARK_DOT} fill="#0099ff" />
      </svg>
    </div>,
    size,
  );
}
