import { useSlowHint } from "../../hooks/useSlowHint.js";

export function Spinner({ size = 20 }) {
  return <span className="spinner" style={{ width: size, height: size }} aria-hidden="true" />;
}

/**
 * Full-area loader. If loading takes more than a few seconds (a free-tier
 * backend waking up after being idle), it says so instead of looking stuck.
 */
export function PageLoader({ label = "Loading…" }) {
  const slow = useSlowHint(true);
  return (
    <div className="page-loader" role="status" aria-live="polite">
      <Spinner size={28} />
      <span>{slow ? "Waking up the server. The first load can take up to a minute…" : label}</span>
    </div>
  );
}
