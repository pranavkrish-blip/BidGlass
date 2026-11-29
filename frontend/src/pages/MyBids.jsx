import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, formatMoney } from '../api/client';
import EmptyState from '../components/EmptyState';
import Countdown from '../components/Countdown';

const STATE_BADGE = {
  Winning: 'badge badge--live',
  Won: 'badge badge--live',
  Outbid: 'badge badge--ending',
  Lost: 'badge badge--ended',
  Submitted: 'badge badge--sealed',
};

export default function MyBids() {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    api
      .get('/api/me/bids')
      .then((data) => setRows(data || []))
      .catch(() => setRows([]))
      .finally(() => setLoading(false));
  }, []);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">My bids</h1>
          <p className="page-header__sub">Track active offers, outbid alerts, and won items.</p>
        </div>
      </div>

      {loading ? (
        <div className="skeleton" style={{ height: 220 }} />
      ) : rows.length === 0 ? (
        <EmptyState
          title="No bids yet."
          description="Place your first bid on any live auction to track it here."
          actionLabel="Browse auctions"
          actionTo="/"
        />
      ) : (
        <div className="glass" style={{ padding: 12 }}>
          <div className="table-scroll">
            <table className="glass-table">
              <thead>
                <tr>
                  <th>Auction</th>
                  <th>Your highest bid</th>
                  <th>Current price</th>
                  <th>Time left</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((r) => (
                  <tr key={r.auctionId}>
                    <td>
                      <Link to={`/auctions/${r.auctionId}`} style={{ fontWeight: 600 }}>
                        {r.title}
                      </Link>
                      <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>{r.category}</div>
                    </td>
                    <td className="tabular-nums">{formatMoney(r.myHighestBid)}</td>
                    <td className="tabular-nums">
                      {r.type === 'SEALED_BID' && r.status === 'LIVE' ? 'Hidden' : formatMoney(r.currentPrice)}
                    </td>
                    <td>
                      <Countdown endTime={r.endTime} status={r.status} />
                    </td>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        <span className={STATE_BADGE[r.bidState] || 'badge badge--ended'}>{r.bidState}</span>
                        {r.bidState === 'Won' && (
                          <Link to={`/auctions/${r.auctionId}/payment`} className="btn btn--accent btn--sm">
                            Pay / Receipt
                          </Link>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
