import React from 'react';
import { useToast } from '../hooks/useToast';

export default function ToastHost() {
  const { toasts, dismissToast } = useToast();

  return (
    <div className="toast-stack" aria-live="polite" aria-atomic="false">
      {toasts.map((t) => (
        <div key={t.id} className={`glass glass--strong toast toast--${t.type}`} role="status">
          <span style={{ fontSize: 'var(--text-sm)' }}>{t.message}</span>
          <button
            type="button"
            className="btn btn--ghost btn--sm"
            onClick={() => dismissToast(t.id)}
            aria-label="Dismiss notification"
            style={{ padding: '4px 8px', minHeight: 30 }}
          >
            ×
          </button>
        </div>
      ))}
    </div>
  );
}
