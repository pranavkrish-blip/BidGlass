import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useToast } from '../hooks/useToast';
import EmptyState from '../components/EmptyState';

export default function Notifications() {
  const { addToast } = useToast();
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);

  const load = async () => {
    try {
      const data = await api.get('/api/me/notifications?page=0&size=50');
      setItems(data.content || []);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const handleMarkRead = async (id) => {
    await api.post(`/api/me/notifications/${id}/read`);
    setItems((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
  };

  const handleMarkAllRead = async () => {
    await api.post('/api/me/notifications/read-all');
    setItems((prev) => prev.map((n) => ({ ...n, read: true })));
    addToast('All notifications marked as read.', 'success');
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Notifications</h1>
          <p className="page-header__sub">Outbid alerts, auction results, and new listings.</p>
        </div>
        {items.some((n) => !n.read) && (
          <button type="button" className="btn btn--secondary" onClick={handleMarkAllRead}>
            Mark all as read
          </button>
        )}
      </div>

      {loading ? (
        <div className="skeleton" style={{ height: 220 }} />
      ) : items.length === 0 ? (
        <EmptyState
          title="No notifications yet."
          description="You will see outbid alerts and auction outcomes here."
          actionLabel="Browse auctions"
          actionTo="/"
        />
      ) : (
        <div className="glass" style={{ padding: 12, display: 'flex', flexDirection: 'column', gap: 6 }}>
          {items.map((n) => (
            <div
              key={n.id}
              className="bell__item"
              style={{ background: n.read ? 'transparent' : 'var(--peach-soft)' }}
            >
              {!n.read && <span className="bell__dot" />}
              <div style={{ flex: 1 }}>
                <div>{n.message}</div>
                <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', marginTop: 4 }}>
                  {new Date(n.createdAt).toLocaleString()}
                  {n.auctionId && (
                    <>
                      {' · '}
                      <Link to={`/auctions/${n.auctionId}`}>View auction</Link>
                    </>
                  )}
                </div>
              </div>
              {!n.read && (
                <button type="button" className="btn btn--ghost btn--sm" onClick={() => handleMarkRead(n.id)}>
                  Mark read
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
