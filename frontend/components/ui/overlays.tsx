"use client";

import type { ComponentProps, ReactNode } from "react";
import {
  Accordion as RadixAccordion,
  Dialog as RadixDialog,
  Popover as RadixPopover,
  Tabs as RadixTabs,
  Tooltip as RadixTooltip,
} from "radix-ui";
import { Plus, X } from "lucide-react";
import { ui } from "@/content/id";
import { cn } from "@/lib/cn";

const floating = "rounded-float border border-line bg-surface shadow-float";

/* Tabs */
export const Tabs = RadixTabs.Root;

export function TabList({ className, ...props }: ComponentProps<typeof RadixTabs.List>) {
  return (
    <RadixTabs.List
      className={cn("flex gap-s4 overflow-x-auto border-b border-line", className)}
      {...props}
    />
  );
}

export function Tab({ className, ...props }: ComponentProps<typeof RadixTabs.Trigger>) {
  return (
    <RadixTabs.Trigger
      className={cn(
        "-mb-px h-[40px] shrink-0 border-b border-transparent text-ui text-text-2 [transition:color_var(--t-ui),border-color_var(--t-ui)] hover:not-disabled:text-text disabled:opacity-40 data-[state=active]:border-accent data-[state=active]:text-text pointer-coarse:h-[44px]",
        className,
      )}
      {...props}
    />
  );
}

export function TabPanel({ className, ...props }: ComponentProps<typeof RadixTabs.Content>) {
  return <RadixTabs.Content className={cn("py-s4", className)} {...props} />;
}

/* Tooltip */
export const TooltipProvider = RadixTooltip.Provider;

export function Tooltip({ content, children }: { content: ReactNode; children: ReactNode }) {
  return (
    <RadixTooltip.Root>
      <RadixTooltip.Trigger asChild>{children}</RadixTooltip.Trigger>
      <RadixTooltip.Portal>
        <RadixTooltip.Content
          sideOffset={6}
          className={cn(floating, "float-in z-70 max-w-[260px] px-s2 py-s1 text-micro")}
        >
          {content}
        </RadixTooltip.Content>
      </RadixTooltip.Portal>
    </RadixTooltip.Root>
  );
}

/* Popover */
export const Popover = RadixPopover.Root;
export const PopoverTrigger = RadixPopover.Trigger;

export function PopoverContent({
  className,
  ...props
}: ComponentProps<typeof RadixPopover.Content>) {
  return (
    <RadixPopover.Portal>
      <RadixPopover.Content
        sideOffset={8}
        collisionPadding={10}
        className={cn(floating, "float-in z-70 w-[280px] p-s3", className)}
        {...props}
      />
    </RadixPopover.Portal>
  );
}

/* Dialog and Sheet share Radix Dialog; only placement differs. */
export const Dialog = RadixDialog.Root;
export const DialogTrigger = RadixDialog.Trigger;
export const DialogClose = RadixDialog.Close;

interface PanelProps extends Omit<ComponentProps<typeof RadixDialog.Content>, "title"> {
  title: ReactNode;
  description?: ReactNode;
}

function Panel({ title, description, children, className, ...props }: PanelProps) {
  return (
    <RadixDialog.Portal>
      <RadixDialog.Overlay className="fade-in fixed inset-0 z-65 bg-black/70" />
      <RadixDialog.Content
        className={cn(floating, "fixed z-70 overflow-y-auto overscroll-contain p-s4", className)}
        {...(description ? {} : { "aria-describedby": undefined })}
        {...props}
      >
        <div className="flex items-start justify-between gap-s3">
          <RadixDialog.Title className="font-display text-title font-medium text-balance">
            {title}
          </RadixDialog.Title>
          <RadixDialog.Close
            className="hit grid size-[30px] shrink-0 place-items-center rounded-control text-text-2 hover:text-text"
            aria-label={ui.close}
          >
            <X size={18} strokeWidth={1.5} aria-hidden="true" />
          </RadixDialog.Close>
        </div>
        {description ? (
          <RadixDialog.Description className="mt-s1 text-ui text-text-2">
            {description}
          </RadixDialog.Description>
        ) : null}
        <div className="mt-s4">{children}</div>
      </RadixDialog.Content>
    </RadixDialog.Portal>
  );
}

export function DialogContent({ className, ...props }: PanelProps) {
  return (
    <Panel
      className={cn(
        "float-in top-1/2 left-1/2 max-h-[85dvh] w-[min(480px,calc(100vw-30px))] -translate-x-1/2 -translate-y-1/2",
        className,
      )}
      {...props}
    />
  );
}

export function SheetContent({ className, ...props }: PanelProps) {
  return (
    <Panel
      className={cn(
        "sheet-in inset-x-0 bottom-0 max-h-[85dvh] rounded-b-none pb-[max(20px,env(safe-area-inset-bottom))]",
        className,
      )}
      {...props}
    />
  );
}

/* Accordion */
export const Accordion = RadixAccordion.Root;

export function AccordionItem({
  value,
  title,
  children,
}: {
  value: string;
  title: ReactNode;
  children: ReactNode;
}) {
  return (
    <RadixAccordion.Item value={value} className="border-b border-line">
      <RadixAccordion.Header className="flex">
        <RadixAccordion.Trigger className="group flex min-h-[44px] flex-1 items-center justify-between gap-s3 py-s2 text-left text-ui font-medium">
          {title}
          <Plus
            size={16}
            strokeWidth={1.5}
            aria-hidden="true"
            className="shrink-0 text-text-2 [transition:rotate_var(--t-ui)] group-data-[state=open]:rotate-45"
          />
        </RadixAccordion.Trigger>
      </RadixAccordion.Header>
      <RadixAccordion.Content className="fade-in pb-s3 text-ui text-text-2">
        {children}
      </RadixAccordion.Content>
    </RadixAccordion.Item>
  );
}
