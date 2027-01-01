"use client";

import ErrorPage from "@/app/error";
import { fontVariables } from "@/app/fonts";
import "@/app/globals.css";

// Replaces the root layout when the layout itself throws.
export default function GlobalError(props: { error: Error; reset: () => void }) {
  return (
    <html lang="id" className={fontVariables}>
      <body>
        <ErrorPage {...props} />
      </body>
    </html>
  );
}
