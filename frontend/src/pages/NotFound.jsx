import React from 'react';
import { Link } from 'react-router-dom';

export default function NotFound() {
  return (
    <div className="glass empty-state">
      <h1 style={{ fontSize: 'var(--text-2xl)' }}>404</h1>
      <p style={{ color: 'var(--text-dim)' }}>That page could not be found.</p>
      <Link to="/" className="btn btn--primary">
        Back to auctions
      </Link>
    </div>
  );
}
