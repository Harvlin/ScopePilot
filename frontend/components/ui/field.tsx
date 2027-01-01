"use client";

import { createContext, use, useId, type ComponentProps, type ReactNode } from "react";
import { cn } from "@/lib/cn";

interface FieldContextValue {
  id: string;
  hintId: string;
  errorId: string;
  error: string | undefined;
  hasHint: boolean;
}

const FieldContext = createContext<FieldContextValue | null>(null);

export function useField() {
  return use(FieldContext);
}

/** Wires a visible label, hint and error to whichever control sits inside. */
export function Field({
  label,
  hint,
  error,
  children,
  className,
}: {
  label: ReactNode;
  hint?: ReactNode;
  error?: string;
  children: ReactNode;
  className?: string;
}) {
  const id = useId();
  const value = {
    id,
    hintId: `${id}-hint`,
    errorId: `${id}-error`,
    error,
    hasHint: Boolean(hint),
  };
  return (
    <FieldContext value={value}>
      <div className={cn("flex w-full min-w-0 flex-col gap-s1", className)}>
        <label htmlFor={id} className="text-meta font-medium text-text">
          {label}
        </label>
        {children}
        {hint ? (
          <p id={value.hintId} className="text-micro text-text-2">
            {hint}
          </p>
        ) : null}
        {error ? (
          <p id={value.errorId} className="text-micro text-danger" role="alert">
            {error}
          </p>
        ) : null}
      </div>
    </FieldContext>
  );
}

export function useControlProps() {
  const field = useField();
  if (!field) return {};
  const describedBy = [field.hasHint && field.hintId, field.error && field.errorId]
    .filter(Boolean)
    .join(" ");
  return {
    id: field.id,
    "aria-describedby": describedBy || undefined,
    "aria-invalid": field.error ? true : undefined,
  };
}

export const controlClasses = cn(
  "w-full rounded-control border border-line bg-surface-2 px-[12px] text-ui text-text",
  "[transition:border-color_var(--t-ui)] hover:not-disabled:border-line-strong focus-visible:border-line-strong",
  "aria-invalid:border-danger disabled:cursor-not-allowed disabled:opacity-40",
  "read-only:text-text-2 placeholder:text-text-2",
);

export function Input({ className, ...props }: ComponentProps<"input">) {
  const control = useControlProps();
  return <input className={cn(controlClasses, "h-[40px]", className)} {...control} {...props} />;
}

export function Textarea({ className, ...props }: ComponentProps<"textarea">) {
  const control = useControlProps();
  return (
    <textarea
      className={cn(controlClasses, "min-h-[100px] resize-y py-s2 break-words", className)}
      {...control}
      {...props}
    />
  );
}
