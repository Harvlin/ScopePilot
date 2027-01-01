import type { SVGProps } from "react";
import type { ActionTier, FindingType } from "@/lib/api/adapters";

export interface GlyphProps extends Omit<SVGProps<SVGSVGElement>, "children"> {
  size?: 16 | 24;
}

// Drawn on a 24 grid. Stroke is compensated so it renders at 1.5px at both sizes.
function Glyph({ size = 16, children, ...props }: GlyphProps & { children: React.ReactNode }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={36 / size}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
      {...props}
    >
      {children}
    </svg>
  );
}

/** The agreed boundary, with a block sitting outside its corner. */
export const OutOfScopeGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <path d="M13 6H4v14h14v-9" />
    <rect x="15" y="3" width="6" height="6" fill="currentColor" />
  </Glyph>
);

/** Two counted strokes, the limit, then one past it. */
export const RevisionGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <path d="M4 7v10M9 7v10" />
    <path d="M14 3v18" strokeDasharray="2 3" />
    <path d="M19 7v10" />
    <circle cx="19" cy="4" r="1.5" fill="currentColor" />
  </Glyph>
);

export const LatePaymentGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <path d="M5 21V3h12v7" />
    <path d="M8 8h6M8 12h3" />
    <circle cx="16" cy="17" r="5" />
    <path d="M16 15v2.5h2" />
  </Glyph>
);

export const DeadlineGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <path d="M13 20H4V5h16v6M4 10h16M8 3v4M16 3v4" />
    <path d="M11 16h10M18 13l3 3-3 3" />
  </Glyph>
);

/** A chat bubble that already said yes. */
export const CommitmentGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <path d="M4 5h16v11H10l-5 4v-4H4z" />
    <path d="M9 10.5l2.2 2.2L15.5 8.5" />
  </Glyph>
);

export const AmbiguousGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <circle cx="12" cy="12" r="9" strokeDasharray="3.5 3.6" />
    <path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .8-1 1.7" />
    <path d="M12 17h.01" />
  </Glyph>
);

export const TierAutoGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <circle cx="12" cy="12" r="7" />
    <circle cx="12" cy="12" r="1.5" fill="currentColor" />
  </Glyph>
);

export const TierLoggedGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <circle cx="7" cy="12" r="4" />
    <path d="M14 8h7M14 12h7M14 16h4" />
  </Glyph>
);

/** A closed gate. */
export const TierApprovalGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <path d="M4 4v16M20 4v16" />
    <path d="M4 10h16M4 14h16" />
    <circle cx="12" cy="12" r="2" fill="currentColor" />
  </Glyph>
);

/** Approximately, not a ruling. */
export const EstimateGlyph = (props: GlyphProps) => (
  <Glyph {...props}>
    <path d="M4 10c2.5-3 5.5-3 8 0s5.5 3 8 0M4 16c2.5-3 5.5-3 8 0s5.5 3 8 0" />
  </Glyph>
);

export const findingGlyphs: Record<FindingType, (props: GlyphProps) => React.JSX.Element> = {
  OUT_OF_SCOPE: OutOfScopeGlyph,
  REVISION_OVERAGE: RevisionGlyph,
  LATE_PAYMENT: LatePaymentGlyph,
  DEADLINE_SHIFT: DeadlineGlyph,
  IMPLICIT_COMMITMENT: CommitmentGlyph,
  AMBIGUOUS: AmbiguousGlyph,
};

export const tierGlyphs: Record<ActionTier, (props: GlyphProps) => React.JSX.Element> = {
  T0: TierAutoGlyph,
  T1: TierLoggedGlyph,
  T2: TierApprovalGlyph,
};
