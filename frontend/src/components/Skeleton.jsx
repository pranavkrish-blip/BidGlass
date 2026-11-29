import React from 'react';

export default function Skeleton({ count = 6 }) {
  return (
    <div className="auction-grid" aria-busy="true" aria-label="Loading items">
      {Array.from({ length: count }).map((_, idx) => (
        <div key={idx} className="glass card">
          <div className="skeleton" style={{ height: 210, borderRadius: 0 }} />
          <div className="card__body">
            <div className="skeleton" style={{ height: 22, width: '75%' }} />
            <div className="skeleton" style={{ height: 28, width: '45%' }} />
            <div className="skeleton" style={{ height: 18, width: '60%' }} />
          </div>
        </div>
      ))}
    </div>
  );
}
