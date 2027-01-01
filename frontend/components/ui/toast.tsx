"use client";

import { useEffect, useState, type ReactNode } from "react";
import { X } from "lucide-react";
import { create } from "zustand";
import { ui } from "@/content/id";
import { cn } from "@/lib/cn";

export interface ToastInput {
  title: string;
  description?: string;
  tone?: "ok" | "error";
  action?: { label: string; onClick: () => void };
}

interface ToastItem extends ToastInput {
  id: number;
}

const DISMISS_MS = 5000;
let nextId = 0;

const useToasts = create<{ items: ToastItem[] }>(() => ({ items: [] }));

export function toast(input: ToastInput): number {
  nextId += 1;
  const item = { ...input, id: nextId };
  useToasts.setState((state) => ({ items: [...state.items.slice(-2), item] }));
  return item.id;
}

export function dismissToast(id: number) {
  useToasts.setState((state) => ({ items: state.items.filter((item) => item.id !== id) }));
}

function Toast({ item }: { item: ToastItem }) {
  const [paused, setPaused] = useState(false);
  const persistent = item.tone === "error";

  useEffect(() => {
    if (persistent || paused) return;
    const timer = setTimeout(() => dismissToast(item.id), DISMISS_MS);
    return () => clearTimeout(timer);
  }, [item.id, persistent, paused]);

  return (
    <li
      className="float-in pointer-events-auto flex items-start gap-s3 rounded-float border border-line bg-surface p-s3 shadow-float"
      onPointerEnter={() => setPaused(true)}
      onPointerLeave={() => setPaused(false)}
      onFocus={() => setPaused(true)}
      onBlur={() => setPaused(false)}
    >
      <span
        aria-hidden="true"
        className={cn(
          "mt-[7px] size-[7px] shrink-0 rounded-pill",
          item.tone === "error" ? "bg-danger" : "bg-ok",
        )}
      />
      <div className="min-w-0 flex-1">
        <p className="text-ui font-medium break-words">{item.title}</p>
        {item.description ? (
          <p className="text-meta break-words text-text-2">{item.description}</p>
        ) : null}
      </div>
      {item.action ? (
        <button
          type="button"
          className="hit shrink-0 text-meta font-medium text-accent"
          onClick={() => {
            item.action!.onClick();
            dismissToast(item.id);
          }}
        >
          {item.action.label}
        </button>
      ) : null}
      <button
        type="button"
        className="hit shrink-0 text-text-2 hover:text-text"
        aria-label={ui.close}
        onClick={() => dismissToast(item.id)}
      >
        <X size={16} strokeWidth={1.5} aria-hidden="true" />
      </button>
    </li>
  );
}

export function Toaster(): ReactNode {
  const items = useToasts((state) => state.items);
  return (
    <section
      aria-label={ui.notifications}
      className="pointer-events-none fixed inset-x-[10px] bottom-[max(10px,env(safe-area-inset-bottom))] z-80 sm:left-auto sm:w-[360px]"
    >
      <ol aria-live="polite" className="flex flex-col gap-s2">
        {items.map((item) => (
          <Toast key={item.id} item={item} />
        ))}
      </ol>
    </section>
  );
}
