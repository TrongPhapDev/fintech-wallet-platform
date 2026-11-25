import { useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore } from 'react';
import { hasPendingRequests, subscribeToRequests } from '../services/requestLoading';

export default function RequestLoading({ children }) {
  const pending = useSyncExternalStore(subscribeToRequests, hasPendingRequests);
  const [showOverlay, setShowOverlay] = useState(false);
  const contentRef = useRef(null);
  const visible = pending && showOverlay;

  useEffect(() => {
    if (!pending) {
      setShowOverlay(false);
      return;
    }
    // Avoid flashing the overlay for requests that finish almost immediately.
    const timer = window.setTimeout(() => setShowOverlay(true), 150);
    return () => window.clearTimeout(timer);
  }, [pending]);

  useLayoutEffect(() => {
    if (!visible) return;
    const content = contentRef.current;
    const focused = document.activeElement;
    content.inert = true;
    return () => {
      content.inert = false;
      if (document.activeElement === document.body && content.contains(focused)) {
        focused.focus({ preventScroll: true });
      }
    };
  }, [visible]);

  return (
    <>
      <div ref={contentRef} aria-busy={visible}>{children}</div>
      <div role="status" className={visible ? 'request-loading' : undefined}>
        {visible && (
          <>
            <span className="request-loading-spinner" aria-hidden="true" />
            <span className="request-loading-label">Please wait…</span>
          </>
        )}
      </div>
    </>
  );
}
