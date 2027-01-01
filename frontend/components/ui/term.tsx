/** Italic foreign term. Kept out of client bundles that only need this. */
export function Term({ children }: { children: string }) {
  return (
    <i className="term" lang="en">
      {children}
    </i>
  );
}

export function Fingerprint({ value }: { value: string }) {
  return (
    <code className="font-mono text-meta" title={value} translate="no">
      {value.slice(0, 8)}
    </code>
  );
}
