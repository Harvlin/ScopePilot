"use client";

import { useEffect, useRef, useState } from "react";
import { tierGlyphs } from "@/components/brand/glyphs";
import { Button } from "@/components/ui/button";
import { Meter } from "@/components/ui/data";
import { replay } from "@/content/landing";
import { ui } from "@/content/id";
import { toolTier } from "@/lib/agent-tools";
import { formatDuration } from "@/lib/format";
import { useReducedMotion } from "@/lib/motion";
import { cn } from "@/lib/cn";
import { coffeeShop } from "@/fixtures";
import { ANSWER, afterQuestion, beforeQuestion } from "@/fixtures/run-script";

const STEPS = [...beforeQuestion, ...afterQuestion];
const QUESTION_INDEX = beforeQuestion.length - 1;
const STEP_MS = 1250;
const ANSWER_MS = 2600;
const MAX_CALLS = 25;

function formatArg(value: unknown): string {
  if (Array.isArray(value)) return value.join(", ");
  return typeof value === "object" ? JSON.stringify(value) : String(value);
}

export default function TraceReplay() {
  const reduced = useReducedMotion();
  const root = useRef<HTMLDivElement>(null);
  const rail = useRef<HTMLOListElement>(null);
  const [count, setCount] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [selected, setSelected] = useState<number | null>(null);
  const autoplayed = useRef(false);

  const shown = reduced ? STEPS.length : count;
  const running = playing && !reduced && shown < STEPS.length;
  const activeIndex = selected ?? shown - 1;
  const active = STEPS[activeIndex];

  // Autoplay once, when most of the console is on screen.
  useEffect(() => {
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry!.intersectionRatio < 0.6 || autoplayed.current) return;
        autoplayed.current = true;
        setPlaying(true);
      },
      { threshold: 0.6 },
    );
    observer.observe(root.current!);
    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    if (!running) return;
    const delay = shown === QUESTION_INDEX + 1 ? ANSWER_MS : shown === 0 ? 400 : STEP_MS;
    const timer = setTimeout(() => setCount(shown + 1), delay);
    return () => clearTimeout(timer);
  }, [running, shown]);

  // Follow the newest step inside the rail only; the page never moves.
  useEffect(() => {
    if (selected === null && rail.current) rail.current.scrollTop = rail.current.scrollHeight;
  }, [shown, selected]);

  const phase = STEPS[Math.max(0, shown - 1)]!.phase;
  const latest = shown > 0 ? STEPS[shown - 1]! : null;

  return (
    <div
      ref={root}
      role="region"
      aria-label={replay.region}
      className="flex min-w-0 flex-col border border-line bg-bg"
    >
      <div className="border-b border-line p-s3">
        <div className="mb-s2 flex flex-wrap items-baseline justify-between gap-s2">
          <p className="min-w-0 truncate text-ui font-medium">{coffeeShop.name}</p>
          <p className="text-micro text-text-2">{ui.phase[phase]}</p>
        </div>
        <Meter
          value={shown}
          max={MAX_CALLS}
          label={replay.budget}
          valueText={replay.calls(shown, MAX_CALLS)}
        />
      </div>

      <p className="border-b border-line px-s3 py-s2 text-meta text-text-2">{replay.plan}</p>

      <ol
        ref={rail}
        aria-label={replay.steps}
        // Scrollable region: it must be reachable by keyboard even with no steps yet.
        // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
        tabIndex={0}
        className="h-[250px] overflow-y-auto overscroll-contain py-s1"
      >
        {shown === 0 ? (
          <li className="px-s3 py-s2 text-meta text-text-2">{replay.waiting}</li>
        ) : null}
        {STEPS.slice(0, shown).map((step, index) => {
          const tier = toolTier(step.tool);
          const TierIcon = tierGlyphs[tier];
          return (
            <li
              key={index}
              className="fade-in relative before:absolute before:inset-y-0 before:left-[18px] before:w-px before:bg-line"
            >
              <button
                type="button"
                aria-pressed={index === activeIndex}
                onClick={() => {
                  setSelected(index);
                  setPlaying(false);
                }}
                className={cn(
                  "flex w-full min-w-0 items-start gap-s2 px-s3 py-s1 text-left -outline-offset-2 hover:bg-surface-2",
                  index === activeIndex && "bg-surface-2",
                )}
              >
                <span
                  aria-hidden="true"
                  className={cn(
                    "relative mt-[6px] size-[7px] shrink-0 rounded-pill",
                    step.failed ? "bg-danger" : tier === "T2" ? "bg-warn" : "bg-accent",
                  )}
                />
                <span className="min-w-0 flex-1">
                  <span className="flex flex-wrap items-center gap-x-s2">
                    <code className="font-mono text-meta" translate="no">
                      {step.tool}
                    </code>
                    <span className="inline-flex items-center gap-[4px] text-micro text-text-2">
                      <TierIcon />
                      {tier}
                      <span className="sr-only">: {ui.tier[tier]}</span>
                    </span>
                    {step.failed ? (
                      <span className="text-micro text-danger">{replay.failed}</span>
                    ) : null}
                  </span>
                  <span className="block truncate text-micro text-text-2">
                    {step.resultSummary}
                  </span>
                </span>
                <span className="tnum shrink-0 font-mono text-micro text-text-2">
                  {formatDuration(step.durationMs)}
                </span>
              </button>
              {index === QUESTION_INDEX && shown > QUESTION_INDEX + 1 ? (
                <p className="relative mr-s3 ml-[30px] rounded-chip border border-accent px-s2 py-s1 text-meta">
                  <span className="text-text-2">{replay.answerLabel}: </span>
                  {ANSWER}
                </p>
              ) : null}
            </li>
          );
        })}
      </ol>

      <div className="h-[190px] overflow-y-auto overscroll-contain border-t border-line p-s3 text-meta">
        {active ? (
          <dl className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-s3 gap-y-s1">
            <dt className="text-text-2">{replay.result}</dt>
            <dd className="break-words">{active.resultSummary}</dd>
            <dt className="text-text-2">{replay.reason}</dt>
            <dd className="break-words">{active.reasoning}</dd>
            <dt className="text-text-2">{replay.args}</dt>
            <dd className="font-mono text-micro break-words">
              {Object.entries(active.args).map(([key, value]) => (
                <span key={key} className="block">
                  {key}: {formatArg(value)}
                </span>
              ))}
            </dd>
          </dl>
        ) : (
          <p className="font-mono text-text-2">
            <span aria-hidden="true" className="cursor-blink">
              ▍
            </span>
          </p>
        )}
      </div>

      <div className="flex gap-s2 border-t border-line p-s2">
        <Button
          variant="secondary"
          disabled={reduced || shown >= STEPS.length}
          onClick={() => {
            autoplayed.current = true;
            setSelected(null);
            setPlaying(!running);
          }}
        >
          {running ? replay.pause : replay.play}
        </Button>
        <Button
          variant="ghost"
          disabled={reduced}
          onClick={() => {
            autoplayed.current = true;
            setSelected(null);
            setCount(0);
            setPlaying(true);
          }}
        >
          {replay.restart}
        </Button>
      </div>

      <p className="sr-only" aria-live="polite">
        {running && latest ? `${latest.tool}: ${latest.resultSummary}` : ""}
      </p>
    </div>
  );
}
