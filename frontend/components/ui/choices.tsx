"use client";

import type { ComponentProps, ReactNode } from "react";
import {
  Checkbox as RadixCheckbox,
  RadioGroup as RadixRadio,
  Select as RadixSelect,
  Switch as RadixSwitch,
} from "radix-ui";
import { Check, ChevronDown } from "lucide-react";
import { controlClasses, useControlProps } from "@/components/ui/field";
import { cn } from "@/lib/cn";

export function Select({
  options,
  placeholder,
  ...props
}: ComponentProps<typeof RadixSelect.Root> & {
  options: Array<{ value: string; label: string; disabled?: boolean }>;
  placeholder?: string;
}) {
  const control = useControlProps();
  return (
    <RadixSelect.Root {...props}>
      <RadixSelect.Trigger
        {...control}
        className={cn(
          controlClasses,
          "hit flex h-[40px] items-center justify-between gap-s2 data-placeholder:text-text-2",
        )}
      >
        <span className="truncate">
          <RadixSelect.Value placeholder={placeholder} />
        </span>
        <RadixSelect.Icon>
          <ChevronDown size={16} strokeWidth={1.5} aria-hidden="true" />
        </RadixSelect.Icon>
      </RadixSelect.Trigger>
      <RadixSelect.Portal>
        <RadixSelect.Content
          position="popper"
          sideOffset={5}
          className="float-in z-70 max-h-(--radix-select-content-available-height) min-w-(--radix-select-trigger-width) overflow-hidden rounded-float border border-line bg-surface shadow-float"
        >
          <RadixSelect.Viewport className="p-s1">
            {options.map((option) => (
              <RadixSelect.Item
                key={option.value}
                value={option.value}
                disabled={option.disabled}
                className="flex min-h-[36px] cursor-pointer items-center justify-between gap-s3 rounded-control px-s2 text-ui outline-none select-none data-disabled:text-text-3 data-highlighted:bg-surface-2 pointer-coarse:min-h-[44px]"
              >
                <RadixSelect.ItemText>{option.label}</RadixSelect.ItemText>
                <RadixSelect.ItemIndicator>
                  <Check size={14} strokeWidth={1.5} className="text-accent" aria-hidden="true" />
                </RadixSelect.ItemIndicator>
              </RadixSelect.Item>
            ))}
          </RadixSelect.Viewport>
        </RadixSelect.Content>
      </RadixSelect.Portal>
    </RadixSelect.Root>
  );
}

function ChoiceLabel({ disabled, children }: { disabled?: boolean; children: ReactNode }) {
  return (
    // Tells assistive tech and contrast checkers that the dimmed text belongs to a disabled control.
    <span aria-disabled={disabled || undefined} className="min-w-0 text-ui break-words">
      {children}
    </span>
  );
}

// The label wraps control and text, so there is one hit target with no dead zone.
const choiceRow =
  "flex min-h-[30px] cursor-pointer items-center gap-s2 has-disabled:cursor-not-allowed has-disabled:opacity-40 pointer-coarse:min-h-[44px]";

export function Checkbox({
  children,
  ...props
}: ComponentProps<typeof RadixCheckbox.Root> & { children: ReactNode }) {
  return (
    <label className={choiceRow}>
      <RadixCheckbox.Root
        {...props}
        className="grid size-[18px] shrink-0 place-items-center rounded-[4px] border border-line-strong bg-surface-2 data-[state=checked]:border-accent data-[state=checked]:bg-accent data-[state=checked]:text-accent-ink"
      >
        <RadixCheckbox.Indicator>
          <Check size={13} strokeWidth={2.5} aria-hidden="true" />
        </RadixCheckbox.Indicator>
      </RadixCheckbox.Root>
      <ChoiceLabel disabled={props.disabled}>{children}</ChoiceLabel>
    </label>
  );
}

export function Switch({
  children,
  ...props
}: ComponentProps<typeof RadixSwitch.Root> & { children: ReactNode }) {
  return (
    <label className={choiceRow}>
      <RadixSwitch.Root
        {...props}
        className="group h-[20px] w-[36px] shrink-0 rounded-pill border border-line-strong bg-surface-2 [transition:background-color_var(--t-ui),border-color_var(--t-ui)] data-[state=checked]:border-accent data-[state=checked]:bg-accent"
      >
        <RadixSwitch.Thumb className="block size-[14px] translate-x-[2px] rounded-pill bg-text [transition:translate_var(--t-ui)] group-data-[state=checked]:bg-accent-ink data-[state=checked]:translate-x-[18px]" />
      </RadixSwitch.Root>
      <ChoiceLabel>{children}</ChoiceLabel>
    </label>
  );
}

export function RadioGroup({
  options,
  className,
  ...props
}: ComponentProps<typeof RadixRadio.Root> & {
  options: Array<{ value: string; label: ReactNode; disabled?: boolean }>;
}) {
  return (
    <RadixRadio.Root {...props} className={cn("flex flex-col gap-s1", className)}>
      {options.map((option) => (
        <label key={option.value} className={choiceRow}>
          <RadixRadio.Item
            value={option.value}
            disabled={option.disabled}
            className="grid size-[18px] shrink-0 place-items-center rounded-pill border border-line-strong bg-surface-2 data-[state=checked]:border-accent"
          >
            <RadixRadio.Indicator className="block size-[8px] rounded-pill bg-accent" />
          </RadixRadio.Item>
          <ChoiceLabel>{option.label}</ChoiceLabel>
        </label>
      ))}
    </RadixRadio.Root>
  );
}
