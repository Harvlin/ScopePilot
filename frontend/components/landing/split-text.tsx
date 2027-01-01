import type { Rich } from "@/content/landing";
import { Term } from "@/components/ui/term";

export function RichText({ value }: { value: Rich }) {
  return value.map((part, index) =>
    typeof part === "string" ? part : <Term key={index}>{part.term}</Term>,
  );
}

export const plainText = (value: Rich) =>
  value.map((part) => (typeof part === "string" ? part : part.term)).join("");

function Words({ text, italic }: { text: string; italic?: boolean }) {
  return text.split(/(\s+)/).map((token, index) => {
    if (!token) return null;
    if (/^\s+$/.test(token)) return " ";
    // Words never break mid-way.
    return (
      <span key={index} className={`inline-block whitespace-nowrap ${italic ? "term" : ""}`}>
        {Array.from(token, (char, position) => (
          <span key={position} data-ch="">
            {char}
          </span>
        ))}
      </span>
    );
  });
}

/**
 * Character spans for `paint`. Hidden from assistive tech: give the parent an
 * accessible copy of the text.
 */
export function SplitText({ lines }: { lines: Rich[] }) {
  return (
    <span aria-hidden="true">
      {lines.map((line, index) => (
        <span key={index}>
          {line.map((part, position) =>
            typeof part === "string" ? (
              <Words key={position} text={part} />
            ) : (
              <span key={position} lang="en">
                <Words text={part.term} italic />
              </span>
            ),
          )}
          {index < lines.length - 1 ? (
            <>
              {" "}
              <br className="max-[819px]:hidden" />
            </>
          ) : null}
        </span>
      ))}
    </span>
  );
}
