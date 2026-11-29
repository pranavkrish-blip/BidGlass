import React, { useEffect, useState } from 'react';
import AuctionCard from '../components/AuctionCard';
import EmptyState from '../components/EmptyState';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../hooks/useToast';

export default function Watchlist() {
  const { user } = useAuth();
  const { addToast } = useToast();
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    const load = async () => {
      setLoading(true);
      try {
        if (user?.role === 'USER') {
          const watches = await api.get('/api/me/watchlist');
          if (active) {
            setItems((watches || []).map((w) => ({ ...w.auction, remindOnStart: w.remindOnStart })));
          }
          return;
        }
        let ids = [];
        try { ids = JSON.parse(localStorage.getItem('bidglass.watchlist') || '[]'); } catch { ids = []; }
        const results = await Promise.all(ids.map((id) => api.get(`/api/auctions/${id}`).catch(() => null)));
        if (active) setItems(results.filter(Boolean));
      } catch {
        if (active) setItems([]);
      } finally {
        if (active) setLoading(false);
      }
    };
    load();
    return () => { active = false; };
  }, [user?.id, user?.role]);

  const handleRemove = async (auctionId) => {
    if (user?.role === 'USER') {
      await api.delete(`/api/me/watchlist/${auctionId}`);
    } else {
      try {
        const ids = JSON.parse(localStorage.getItem('bidglass.watchlist') || '[]');
        localStorage.setItem('bidglass.watchlist', JSON.stringify(ids.filter((id) => id !== auctionId)));
      } catch {
        // ignore
      }
    }
    setItems((prev) => prev.filter((item) => item.id !== auctionId));
    addToast('Removed from your watchlist.', 'info');
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Your watchlist</h1>
          <p className="page-header__sub">Items you are tracking, with 5-minute ending alerts when signed in.</p>
        </div>
      </div>
      {loading ? (
        <div className="skeleton" style={{ height: 240 }} />
      ) : items.length ? (
        <div className="auction-grid">
          {items.map((auction) => (
            <div key={auction.id} style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              <AuctionCard auction={auction} />
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '0 4px' }}>
                {auction.remindOnStart && (
                  <span className="badge badge--live">Start reminder on</span>
                )}
                <button
                  type="button"
                  className="btn btn--ghost btn--sm"
                  style={{ marginLeft: 'auto' }}
                  onClick={() => handleRemove(auction.id)}
                >
                  Remove
                </button>
              </div>
            </div>
          ))}
        </div>
      ) : (
        <EmptyState
          title="Your watchlist is empty."
          description="Open an auction and select Watch to save it here."
          actionLabel="Browse auctions"
          actionTo="/"
        />
      )}
    </div>
  );
}
