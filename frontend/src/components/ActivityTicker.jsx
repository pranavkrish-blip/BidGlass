import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, formatRupeesInText } from '../api/client';
import { useSSE } from '../hooks/useSSE';

function relativeTime(value) {
  const seconds = Math.max(0, Math.floor((Date.now() - new Date(value).getTime()) / 1000));
  if (seconds < 5) return 'just now';
  if (seconds < 60) return `${seconds}s ago`;
  return `${Math.floor(seconds / 60)}m ago`;
}

export default function ActivityTicker() {
  const [events, setEvents] = useState([]);

  useEffect(() => {
    let active = true;
    api.get('/api/activity/recent')
      .then((items) => { if (active) setEvents(items || []); })
      .catch(() => {});
    return () => { active = false; };
  }, []);

  const sseStatus = useSSE('/api/activity/stream', {
    ACTIVITY: (event) => {
      if (!event) return;
      setEvents((current) => [event, ...current.filter((item) => item.createdAt !== event.createdAt)].slice(0, 8));
    },
    HIDE_AUCTION: (event) => {
      if (event?.auctionId == null) return;
      setEvents((current) => current.filter((item) => item.auctionId !== event.auctionId));
    },
  });

  const latest = events[0];
  return (
    <section className="activity-ticker" aria-label="Live auction activity" aria-live="polite">
      <span className="activity-ticker__live"><i /> Live activity</span>
      {sseStatus === 'reconnecting' && <span className="sse-reconnecting-chip">Reconnecting…</span>}
      {latest ? (
        <>
          <span key={latest.createdAt} className="activity-ticker__message">{formatRupeesInText(latest.message)}</span>
          <span className="activity-ticker__time">{relativeTime(latest.createdAt)}</span>
          {latest.auctionId && <Link to={`/auctions/${latest.auctionId}`}>View auction</Link>}
        </>
      ) : <span className="activity-ticker__message">New bids and auction results will appear here.</span>}
    </section>
  );
}
