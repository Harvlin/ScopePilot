import { formatDateWIB } from "@/lib/format";
import { cn } from "@/lib/cn";

export interface RevisionMarker {
  label: string;
  sentAt: string;
  quote: string;
}

/**
 * Revisions in order, with the agreed limit drawn after the `limit`-th one.
 * Reused by the findings page.
 */
export function RevisionTimeline({
  markers,
  limit,
  limitLabel,
  crossedLabel,
}: {
  markers: RevisionMarker[];
  limit: number;
  limitLabel: string;
  crossedLabel: string;
}) {
  return (
    <ol className="flex flex-col">
      {markers.map((marker, index) => {
        const over = index >= limit;
        const first = index === limit;
        return (
          <li
            key={marker.sentAt}
            className="relative pl-[20px] before:absolute before:inset-y-0 before:left-[4px] before:w-px before:bg-line"
          >
            {first ? (
              <p className="flex items-center gap-s2 py-s1 text-micro text-warn after:h-px after:flex-1 after:bg-warn">
                {limitLabel}
              </p>
            ) : null}
            <div className="relative">
              <span
                aria-hidden="true"
                className={cn(
                  "absolute top-[10px] -left-[20px] size-[9px] rounded-pill border",
                  over ? "border-warn bg-warn" : "border-line-strong bg-bg",
                )}
              />
              <div
                className={cn("min-w-0 py-s1", first && "rounded-chip border border-warn px-s2")}
              >
                <p className="flex flex-wrap justify-between gap-x-s2 text-meta font-medium">
                  <span>
                    {marker.label}
                    {first ? <span className="text-warn">, {crossedLabel}</span> : null}
                  </span>
                  <time className="font-mono text-micro font-normal text-text-2">
                    {formatDateWIB(marker.sentAt)}
                  </time>
                </p>
                {first ? <p className="text-meta break-words">“{marker.quote}”</p> : null}
              </div>
            </div>
          </li>
        );
      })}
    </ol>
  );
}
