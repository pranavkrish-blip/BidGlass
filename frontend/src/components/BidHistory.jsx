import React from 'react';
import { formatMoney } from '../api/client';

function PriceSparkline({ points = [] }) {
  if (!points || points.length < 2) return null;

  const width = 460;
  const height = 74;
  const padX = 8;
  const padY = 10;
  const values = points.map((p) => Number(p.amount));
  const minVal = Math.min(...values);
  const maxVal = Math.max(...values);
  const range = maxVal - minVal || 1;

  const coords = values.map((val, index) => {
    const x = padX + (index / (values.length - 1)) * (width - padX * 2);
    const y = height - padY - ((val - minVal) / range) * (height - padY * 2);
    return `${x.toFixed(1)},${y.toFixed(1)}`;
  });

  const linePoints = coords.join(' ');
  const lastCoord = coords[coords.length - 1];
  const [lastX, lastY] = lastCoord.split(',');
  const areaPath = `M ${padX},${height - padY} L ${coords.join(' L ')} L ${lastX},${height - padY} Z`;

  return (
    <div className="sparkline-card" aria-label={`Price progression across ${points.length} bids`}>
      <div className="sparkline-card__header">
        <span>Price history</span>
        <span className="tabular-nums">
          {formatMoney(minVal)} → {formatMoney(maxVal)}
        </span>
      </div>
      <svg viewBox={`0 0 ${width} ${height}`} className="sparkline-svg" role="img" aria-hidden="true">
        <defs>
          <linearGradient id="bidglass-spark-fill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#FFB58A" stopOpacity="0.42" />
            <stop offset="100%" stopColor="#FFB58A" stopOpacity="0.02" />
          </linearGradient>
        </defs>
        <path d={areaPath} fill="url(#bidglass-spark-fill)" />
        <polyline fill="none" stroke="#111111" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" points={linePoints} />
        <circle cx={lastX} cy={lastY} r="4" fill="#FFB58A" stroke="#111111" strokeWidth="1.5" />
      </svg>
    </div>
  );
}

export default function BidHistory({ bidData, auctionType, auctionStatus }) {
  if (!bidData) return null;

  if (!bidData.bidsVisible) {
    return (
      <div className="glass detail-section">
        <h2>Bid history</h2>
        <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)' }}>
          {auctionType === 'SEALED_BID' && auctionStatus !== 'ENDED'
            ? `This is a sealed-bid auction. ${bidData.count} ${bidData.count === 1 ? 'bid has' : 'bids have'} been submitted; amounts stay hidden until the auction closes.`
            : 'No bids placed yet.'}
        </p>
      </div>
    );
  }

  return (
    <div className="glass detail-section">
      <h2>Bid history ({bidData.count})</h2>
      <PriceSparkline points={bidData.priceSeries} />
      {bidData.bids.length === 0 ? (
        <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)' }}>
          {auctionStatus === 'ENDED' || auctionStatus === 'CANCELLED'
            ? 'No bids were placed on this auction.'
            : 'No bids yet. Be the first to bid.'}
        </p>
      ) : (
        <div className="table-scroll">
          <table className="glass-table">
            <thead>
              <tr>
                <th>Bidder</th>
                <th>Amount</th>
                <th>Time</th>
              </tr>
            </thead>
            <tbody>
              {bidData.bids.map((b, idx) => (
                <tr key={b.id || idx}>
                  <td>{b.bidderName}</td>
                  <td className="tabular-nums" style={{ fontWeight: 600 }}>
                    {formatMoney(b.amount)}
                  </td>
                  <td style={{ color: 'var(--text-dim)' }}>
                    {new Date(b.placedAt).toLocaleString()}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
