import { useEffect, useState } from "react";

/** Returns true once `active` has stayed true for longer than `delayMs`. */
export function useSlowHint(active, delayMs = 5000) {
  const [slow, setSlow] = useState(false);
  useEffect(() => {
    if (!active) {
      setSlow(false);
      return undefined;
    }
    const timer = window.setTimeout(() => setSlow(true), delayMs);
    return () => window.clearTimeout(timer);
  }, [active, delayMs]);
  return slow;
}
