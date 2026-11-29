import { useEffect, useRef, useState } from 'react';
import { apiUrl } from '../api/client';

/**
 * Subscribe to a Server-Sent Events endpoint with automatic exponential-backoff reconnect.
 * Returns connection state: 'idle' | 'connected' | 'reconnecting'.
 */
export function useSSE(url, handlers, enabled = true) {
  const handlersRef = useRef(handlers);
  handlersRef.current = handlers;
  const [status, setStatus] = useState(enabled && url ? 'reconnecting' : 'idle');

  useEffect(() => {
    if (!enabled || !url) {
      setStatus('idle');
      return;
    }

    let es = null;
    let closed = false;
    let retryMs = 1000;
    let retryTimer = null;

    const connect = () => {
      if (closed) return;
      es = new EventSource(apiUrl(url), { withCredentials: true });

      es.onopen = () => {
        retryMs = 1000;
        if (!closed) setStatus('connected');
      };

      const eventNames = Object.keys(handlersRef.current || {});
      eventNames.forEach((name) => {
        es.addEventListener(name, (event) => {
          try {
            const data = event.data ? JSON.parse(event.data) : null;
            handlersRef.current?.[name]?.(data);
          } catch {
            // ignore non-JSON keepalive
          }
        });
      });

      es.onerror = () => {
        if (es) {
          es.close();
          es = null;
        }
        if (!closed) {
          setStatus('reconnecting');
          const delay = retryMs;
          retryMs = Math.min(30000, retryMs * 2);
          retryTimer = setTimeout(connect, delay);
        }
      };
    };

    connect();

    return () => {
      closed = true;
      if (retryTimer) clearTimeout(retryTimer);
      if (es) es.close();
      setStatus('idle');
    };
  }, [url, enabled]);

  return status;
}
