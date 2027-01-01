import type { ComponentProps } from "react";
import { Slot } from "radix-ui";
import { ui } from "@/content/id";
import { cn } from "@/lib/cn";

const variants = {
  primary: "bg-primary text-black rounded-hero hover:not-disabled:opacity-[0.64]",
  secondary: "bg-bg text-text border border-line rounded-hero hover:not-disabled:opacity-[0.64]",
  utility: "bg-white text-black rounded-control hover:not-disabled:opacity-[0.8]",
  accent: "bg-accent text-accent-ink rounded-hero hover:not-disabled:opacity-[0.8]",
  ghost: "bg-transparent text-text rounded-control hover:not-disabled:bg-surface-2",
  danger:
    "border border-danger bg-transparent text-danger rounded-control hover:not-disabled:bg-surface-2",
} as const;

const sizes = {
  md: "h-[34px] px-[15px] text-ui has-[.arrow-dot]:pr-[40px]",
  lg: "btn-lg h-[62px] px-[28px] text-[17px] has-[.arrow-dot]:pr-[62px]",
} as const;

export interface ButtonProps extends ComponentProps<"button"> {
  variant?: keyof typeof variants;
  size?: keyof typeof sizes;
  loading?: boolean;
  /** Render the single child (a link, usually) with button styling. */
  asChild?: boolean;
}

export function Button({
  variant = "primary",
  size = "md",
  loading = false,
  asChild = false,
  className,
  children,
  disabled,
  type = "button",
  ...props
}: ButtonProps) {
  const classes = cn(
    "btn hit relative inline-flex shrink-0 items-center justify-center gap-[8px] font-medium whitespace-nowrap select-none",
    "[transition:opacity_var(--t-ui),background-color_var(--t-ui),border-color_var(--t-ui)]",
    "disabled:cursor-not-allowed disabled:opacity-40 aria-busy:cursor-progress aria-busy:opacity-100",
    variants[variant],
    variant === "utility" ? "h-[30px] px-[10px] text-meta" : sizes[size],
    className,
  );

  if (asChild) {
    return (
      <Slot.Root className={classes} {...props}>
        {children}
      </Slot.Root>
    );
  }

  return (
    <button
      type={type}
      className={classes}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      {...props}
    >
      {loading ? (
        <>
          <span className="invisible inline-flex items-center gap-[8px]">{children}</span>
          <span className="absolute inset-0 grid place-items-center">
            <Spinner />
          </span>
          <span className="sr-only">{ui.loading}</span>
        </>
      ) : (
        children
      )}
    </button>
  );
}

/** A hairline arc: two thirds of a track, so it reads as progress rather than a generic wheel. */
export function Spinner({ size = 16 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 16 16" fill="none" aria-hidden="true">
      <circle cx="8" cy="8" r="6.5" stroke="currentColor" strokeOpacity="0.25" />
      <path
        className="spinner origin-center"
        d="M8 1.5a6.5 6.5 0 0 1 5.6 9.8"
        stroke="var(--accent)"
        strokeWidth="1.5"
        strokeLinecap="round"
      />
    </svg>
  );
}

/** Compose inside a Button: <Button>Buka demo<ArrowDot /></Button>. */
export function ArrowDot() {
  return (
    <span className="arrow-dot" aria-hidden="true">
      <svg viewBox="0 0 12 12" fill="none">
        <path
          d="M4.5 2.5 8 6l-3.5 3.5"
          stroke="currentColor"
          strokeWidth="1.6"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    </span>
  );
}
