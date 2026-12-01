import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { api, formatRupeesInText } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useSSE } from '../hooks/useSSE';
import { useToast } from '../hooks/useToast';

const NotificationContext = createContext(null);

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

export function NotificationProvider({ children }) {
  const { user } = useAuth();
  const { addToast } = useToast();
  const [items, setItems] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [badgePop, setBadgePop] = useState(false);
  const [lastNotification, setLastNotification] = useState(null);
  const [soundOn, setSoundOn] = useState(() => {
    try { return localStorage.getItem('bidglass.sound') === '1'; } catch { return false; }
  });
  const prevCountRef = useRef(0);
  const itemsRef = useRef([]);
  itemsRef.current = items;

  const isBidder = Boolean(user && user.role === 'USER');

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

  const refreshNotifications = useCallback(async () => {
    if (!isBidder) {
      setItems([]);
      setUnreadCount(0);
      return;
    }
    try {
      const data = await api.get('/api/me/notifications?page=0&size=12');
      setItems(data?.content || []);
      setUnreadCount(Number(data?.unreadCount || 0));
    } catch {
      // ignore transient failures
    }
  }, [isBidder]);

  useEffect(() => {
    setLastNotification(null);
    refreshNotifications();
  }, [user?.id, refreshNotifications]);

  useSSE(
    '/api/me/notifications/stream',
    {
      NOTIFICATION: (notif) => {
        if (!notif) return;
        setItems((prev) => [notif, ...prev.filter((n) => n.id !== notif.id)].slice(0, 12));
        setUnreadCount((c) => c + (notif.read ? 0 : 1));
        setLastNotification(notif);
        if (soundOn) playChime();
        addToast(formatRupeesInText(notif.message), notif.type === 'OUTBID' ? 'error' : 'info');
      },
    },
    isBidder
  );

  const toggleSound = useCallback(() => {
    setSoundOn((prev) => {
      const next = !prev;
      try { localStorage.setItem('bidglass.sound', next ? '1' : '0'); } catch { /* ignore */ }
      return next;
    });
  }, []);

  const markRead = useCallback(async (id, wasAlreadyRead = false) => {
    await api.post(`/api/me/notifications/${id}/read`);
    const existing = itemsRef.current.find((n) => n.id === id);
    const shouldDecrement = existing ? !existing.read : !wasAlreadyRead;
    setItems((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
    if (shouldDecrement) {
      setUnreadCount((c) => Math.max(0, c - 1));
    }
  }, []);

  const markAllRead = useCallback(async () => {
    await api.post('/api/me/notifications/read-all');
    setItems((prev) => prev.map((n) => ({ ...n, read: true })));
    setUnreadCount(0);
  }, []);

  const syncUnreadCount = useCallback((count) => {
    if (typeof count === 'number' && !Number.isNaN(count)) {
      setUnreadCount(Math.max(0, count));
    }
  }, []);

  return (
    <NotificationContext.Provider
      value={{
        items,
        unreadCount,
        badgePop,
        soundOn,
        lastNotification,
        toggleSound,
        refreshNotifications,
        markRead,
        markAllRead,
        syncUnreadCount,
      }}
    >
      {children}
    </NotificationContext.Provider>
  );
}

export function useNotifications() {
  return useContext(NotificationContext);
}
