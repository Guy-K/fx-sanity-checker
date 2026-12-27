interface LoadingProps {
  label: string;
  /** About as many lines as the content will have, so the page moves little when it arrives. */
  lines: number;
}

/** Says what is loading and keeps its place. */
export function Loading({ label, lines }: LoadingProps) {
  return (
    <div className="loading">
      <p className="hint">{label}</p>
      <div className="skeleton" style={{ height: `${lines * 2.5}rem` }} aria-hidden="true" />
    </div>
  );
}
