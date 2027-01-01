"use client";

import { useState } from "react";
import { Button } from "@/components/ui/button";
import { toast } from "@/components/ui/toast";
import { ui } from "@/content/id";

export function CopyButton({ value, label = ui.copy }: { value: string; label?: string }) {
  const [copied, setCopied] = useState(false);

  async function copy() {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
      toast({ title: ui.copied });
      setTimeout(() => setCopied(false), 2000);
    } catch {
      toast({ title: ui.copyFailed, tone: "error" });
    }
  }

  return (
    <Button variant="secondary" onClick={copy}>
      {copied ? ui.copied : label}
    </Button>
  );
}
