import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useSSE } from '../hooks/useSSE';
import { useToast } from '../hooks/useToast';

const TYPE_META = {
  OUTBID: { label: 'Outbid', icon: '⚡' },
  ENDING_SOON: { label: 'Ending soon', icon: '⏱' },
  WON: { label: 'Won', icon: '★' },
  LOST: { label: 'Closed', icon: '•' },
  NEW_ITEM: { label: 'New & reminders', icon: '✦' },
  AUCTION_CLOSED: { label: 'Auction closed', icon: '✓' },
};

function playChime() {
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.setValueAtTime(660, ctx.currentTime);
    osc.frequency.exponentialRampToValueAtTime(880, ctx.currentTime + 0.12);
    gain.gain.setValueAtTime(0.06, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.22);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.24);
  } catch {
    // ignore Web Audio blocks
  }
}

export default function NotificationBell() {
  const { user } = useAuth();
  const { addToast } = useToast();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [badgePop, setBadgePop] = useState(false);
  const [soundOn, setSoundOn] = useState(() => {
    try { return localStorage.getItem('bidglass.sound') === '1'; } catch { return false; }
  });
  const bellRef = useRef(null);
  const prevCountRef = useRef(0);

  useEffect(() => {
    if (unreadCount > prevCountRef.current) {
      setBadgePop(true);
      const timer = setTimeout(() => setBadgePop(false), 500);
      prevCountRef.current = unreadCount;
      return () => clearTimeout(timer);
    }
    prevCountRef.current = unreadCount;
    return undefined;
  }, [unreadCount]);

  useEffect(() => {
    if (!open) return undefined;
    const onPointerDown = (e) => {
      if (bellRef.current && !bellRef.current.contains(e.target)) setOpen(false);
    };
    const onKeyDown = (e) => {
      if (e.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const loadNotifications = async () => {
    if (!user || user.role !== 'USER') return;
    try {
      const data = await api.get('/api/me/notifications?page=0&size=12');
      setItems(data.content || []);
      setUnreadCount(data.unreadCount || 0);
    } catch {
      // ignore on transient failure
    }
  };

  useEffect(() => {
    loadNotifications();
  }, [user?.id]);

  useSSE(
    '/api/me/notifications/stream',
    {
      NOTIFICATION: (notif) => {
        if (!notif) return;
        setItems((prev) => [notif, ...prev].slice(0, 12));
        setUnreadCount((c) => c + 1);
        if (soundOn) playChime();
        addToast(notif.message, notif.type === 'OUTBID' ? 'error' : 'info');
      },
    },
    Boolean(user && user.role === 'USER')
  );

  const toggleSound = () => {
    const next = !soundOn;
    setSoundOn(next);
    try { localStorage.setItem('bidglass.sound', next ? '1' : '0'); } catch { /* ignore */ }
  };

  const handleMarkRead = async (id) => {
    try {
      await api.post(`/api/me/notifications/${id}/read`);
      setItems((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
      setUnreadCount((c) => Math.max(0, c - 1));
    } catch {
      // ignore
    }
  };

  const handleMarkAllRead = async () => {
    try {
      await api.post('/api/me/notifications/read-all');
      setItems((prev) => prev.map((n) => ({ ...n, read: true })));
      setUnreadCount(0);
    } catch {
      // ignore
    }
  };

  const grouped = useMemo(() => {
    const groups = new Map();
    for (const item of items) {
      const key = item.type || 'NEW_ITEM';
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push(item);
    }
    return Array.from(groups.entries());
  }, [items]);

  if (!user || user.role !== 'USER') return null;

  return (
    <div className="bell" ref={bellRef}>
      <button
        type="button"
        className="btn btn--ghost btn--sm"
        aria-label={`Notifications (${unreadCount} unread)`}
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
        style={{ position: 'relative', minWidth: 44, minHeight: 44 }}
      >
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
          <path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9" />
          <path d="M13.73 21a2 2 0 0 1-3.46 0" />
        </svg>
        {unreadCount > 0 && (
          <span className={`bell__badge${badgePop ? ' bell__badge--pop' : ''}`}>
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div className="glass glass--strong bell__dropdown">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '4px 8px 10px', gap: 6, flexWrap: 'wrap' }}>
            <strong style={{ fontSize: 'var(--text-sm)' }}>Notifications</strong>
            <div style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
              <button
                type="button"
                className="btn btn--ghost btn--sm bell__sound-toggle"
                onClick={toggleSound}
                aria-pressed={soundOn}
                title="Toggle alert chime"
              >
                {soundOn ? 'Sound: On' : 'Sound: Off'}
              </button>
              {unreadCount > 0 && (
                <button type="button" className="btn btn--ghost btn--sm" onClick={handleMarkAllRead}>
                  Mark all read
                </button>
              )}
            </div>
          </div>

          {items.length === 0 ? (
            <p style={{ padding: 12, color: 'var(--text-dim)', fontSize: 'var(--text-sm)' }}>
              You're all caught up.
            </p>
          ) : (
            grouped.map(([type, groupItems]) => {
              const meta = TYPE_META[type] || { label: type, icon: '•' };
              return (
                <div key={type} className="bell__group">
                  <div className="bell__group-title">
                    <span aria-hidden="true">{meta.icon}</span> {meta.label}
                  </div>
                  {groupItems.map((n) => (
                    <button
                      type="button"
                      key={n.id}
                      className="bell__item"
                      style={{ width: '100%', textAlign: 'left', border: 0, background: 'transparent', cursor: 'pointer' }}
                      onClick={() => {
                        if (!n.read) handleMarkRead(n.id);
                        setOpen(false);
                        if (n.auctionId) navigate(`/auctions/${n.auctionId}`);
                      }}
                    >
                      {!n.read && <span className="bell__dot" />}
                      <div style={{ flex: 1 }}>
                        <div style={{ fontSize: 'var(--text-sm)', color: n.read ? 'var(--text-dim)' : 'var(--text)' }}>
                          {n.message}
                        </div>
                        <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-muted)', marginTop: 2 }}>
                          {new Date(n.createdAt).toLocaleTimeString()}
                        </div>
                      </div>
                    </button>
                  ))}
                </div>
              );
            })
          )}

          <div style={{ borderTop: '1px solid var(--hairline)', marginTop: 6, paddingTop: 8, textAlign: 'center' }}>
            <Link to="/notifications" onClick={() => setOpen(false)} style={{ fontSize: 'var(--text-xs)' }}>
              View all notifications
            </Link>
          </div>
        </div>
      )}
    </div>
  );
}
