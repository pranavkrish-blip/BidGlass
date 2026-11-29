import React from 'react';
import { Link } from 'react-router-dom';

export default function EmptyState({ title, description, actionLabel, actionTo, onAction }) {
  return (
    <div className="glass empty-state">
      <h2 style={{ fontSize: 'var(--text-lg)' }}>{title}</h2>
      {description && (
        <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)' }}>{description}</p>
      )}
      {actionLabel && actionTo && (
        <Link to={actionTo} className="btn btn--primary">
          {actionLabel}
        </Link>
      )}
      {actionLabel && onAction && (
        <button type="button" className="btn btn--primary" onClick={onAction}>
          {actionLabel}
        </button>
      )}
    </div>
  );
}
