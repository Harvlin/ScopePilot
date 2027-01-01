"use client";

import { useState } from "react";
import { Button } from "@/components/ui/button";
import { StatusDot } from "@/components/ui/data";
import { Field, Textarea } from "@/components/ui/field";
import { Fingerprint } from "@/components/ui/term";
import { approval } from "@/content/landing";

const copy = approval.simulator;

export default function ApprovalSimulator() {
  const [draft, setDraft] = useState(copy.draft);
  const [hash, setHash] = useState<string | null>(null);
  const [stale, setStale] = useState(false);
  const [failed, setFailed] = useState(false);
  const locked = hash !== null && !stale;

  async function approve() {
    try {
      const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(draft));
      setHash(Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join(""));
      setStale(false);
    } catch {
      setFailed(true);
    }
  }

  return (
    <div className="flex min-w-0 flex-col gap-s3">
      <Field label={copy.label} error={failed ? copy.unsupported : undefined}>
        <Textarea
          name="change-order"
          value={draft}
          autoComplete="off"
          onChange={(event) => {
            setDraft(event.target.value);
            // Like the server: any edit voids the approval, even if typed back.
            if (hash) setStale(true);
          }}
        />
      </Field>
      <div className="flex flex-wrap items-center gap-s3">
        <Button onClick={approve} disabled={locked || !draft.trim()}>
          {copy.approve}
        </Button>
        <span role="status" className="flex flex-wrap items-center gap-s2">
          <StatusDot tone={locked ? "ok" : stale ? "warn" : "neutral"}>
            {locked ? copy.locked : stale ? copy.stale : copy.idle}
          </StatusDot>
          {locked ? <Fingerprint value={hash} /> : null}
        </span>
      </div>
      <p className="text-micro text-text-2">{copy.note}</p>
    </div>
  );
}
