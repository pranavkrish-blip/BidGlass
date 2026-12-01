import React, { useEffect, useState } from 'react';
import { api, formatMoney } from '../api/client';
import EmptyState from '../components/EmptyState';

export default function Leaderboard() {
  const [entries, setEntries] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    api.get('/api/leaderboard')
      .then((data) => { if (active) setEntries(data || []); })
      .catch(() => { if (active) setEntries([]); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  const topThree = entries.slice(0, 3);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Top bidders</h1>
          <p className="page-header__sub">Collectors ranked by auctions won and total spend.</p>
        </div>
      </div>

      {loading ? (
        <div className="skeleton" style={{ height: 260 }} />
      ) : entries.length === 0 ? (
        <EmptyState
          title="No completed wins yet."
          description="Place bids on live auctions to appear on the leaderboard."
          actionLabel="Browse auctions"
          actionTo="/"
        />
      ) : (
        <>
          <div className="stats-grid leaderboard-podium">
            {topThree.map((entry, index) => (
              <div key={entry.userId} className="glass stat-card">
                <div className="stat-card__label">#{index + 1} · {entry.auctionsWon} {entry.auctionsWon === 1 ? 'win' : 'wins'}</div>
                <div className="stat-card__value" style={{ fontSize: 'var(--text-lg)' }}>{entry.name}</div>
                <div style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)', marginTop: 4 }} className="tabular-nums">
                  {formatMoney(entry.totalSpent)} spent · {entry.totalBids} {entry.totalBids === 1 ? 'bid' : 'bids'}
                </div>
              </div>
            ))}
          </div>

          <div className="glass" style={{ padding: 16 }}>
            <div className="table-scroll">
              <table className="glass-table">
                <thead>
                  <tr>
                    <th>Rank</th>
                    <th>Bidder</th>
                    <th>Auctions won</th>
                    <th>Total spent</th>
                    <th>Total bids</th>
                  </tr>
                </thead>
                <tbody>
                  {entries.map((entry, idx) => (
                    <tr key={entry.userId}>
                      <td className="tabular-nums" style={{ fontWeight: 700 }}>#{idx + 1}</td>
                      <td>{entry.name}</td>
                      <td className="tabular-nums">{entry.auctionsWon}</td>
                      <td className="tabular-nums" style={{ fontWeight: 600 }}>{formatMoney(entry.totalSpent)}</td>
                      <td className="tabular-nums">{entry.totalBids}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
