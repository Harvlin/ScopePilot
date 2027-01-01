import type { CSSProperties } from "react";
import { hero } from "@/content/landing";

const lines = hero.headline.map((line) => line.split(" "));
const allWords = lines.flat();
const charCount = allWords.join("").length;
/** Index of the first character of each word, counted across both lines. */
const wordStarts = allWords.map((_, index) => allWords.slice(0, index).join("").length);

/**
 * Halden's intro reveal as CSS keyframes with the same per-character timing as `paint`,
 * so it starts at first paint instead of waiting for hydration.
 */
export function HeroHeadline() {
  let word = 0;
  const rendered = lines.map((words, line) => (
    <span key={line}>
      {words.map((text) => {
        const start = wordStarts[word++]!;
        return (
          <span key={start}>
            <span className="inline-block whitespace-nowrap">
              {Array.from(text, (char, position) => (
                <span
                  key={position}
                  data-ch=""
                  style={{ "--i": start + position } as CSSProperties}
                >
                  {char}
                </span>
              ))}
            </span>{" "}
          </span>
        );
      })}
      {line < lines.length - 1 ? <br className="max-[819px]:hidden" /> : null}
    </span>
  ));

  return (
    <h1
      aria-label={hero.headline.join(" ")}
      style={{ "--chars": charCount } as CSSProperties}
      className="hero-reveal text-[clamp(32px,7.4vw,60px)] leading-[1.04] tracking-[-0.04em] min-[820px]:text-[clamp(38px,4.65vw,70px)] min-[820px]:whitespace-nowrap"
    >
      <span aria-hidden="true">{rendered}</span>
    </h1>
  );
}
