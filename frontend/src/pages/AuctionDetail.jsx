import React, { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useSSE } from '../hooks/useSSE';
import { useToast } from '../hooks/useToast';
import BidPanel from '../components/BidPanel';
import BidHistory from '../components/BidHistory';
import AuctionGallery from '../components/AuctionGallery';
import AuctionCard from '../components/AuctionCard';

export default function AuctionDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const { addToast } = useToast();

  const [auction, setAuction] = useState(null);
  const [bidData, setBidData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [bidError, setBidError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [pulseType, setPulseType] = useState(null);
  const [watching, setWatching] = useState(false);
  const [remindOnStart, setRemindOnStart] = useState(false);
  const [viewerCount, setViewerCount] = useState(0);
  const [related, setRelated] = useState([]);
  const [winMoment, setWinMoment] = useState(false);
  const [paymentSession, setPaymentSession] = useState(null);

  const loadAll = useCallback(async () => {
    try {
      const [detail, bids] = await Promise.all([
        api.get(`/api/auctions/${id}`),
        api.get(`/api/auctions/${id}/bids`),
      ]);
      setAuction(detail);
      setBidData(bids);
      if (user?.role === 'USER') {
        setWatching(Boolean(detail.watching));
        setRemindOnStart(Boolean(detail.remindOnStart));
      }
      setError('');
      return detail;
    } catch (err) {
      setError(err.message || 'Could not load auction.');
    } finally {
      setLoading(false);
    }
  }, [id, user?.role]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  useEffect(() => {
    if (!auction) return;
    try {
      const recent = JSON.parse(localStorage.getItem('bidglass.recentlyViewed') || '[]');
      localStorage.setItem('bidglass.recentlyViewed', JSON.stringify([auction.id, ...recent.filter((itemId) => itemId !== auction.id)].slice(0, 8)));
      if (!user || user.role !== 'USER') {
        const watched = JSON.parse(localStorage.getItem('bidglass.watchlist') || '[]');
        setWatching(watched.includes(auction.id));
      }
    } catch {
      if (!user || user.role !== 'USER') setWatching(false);
    }
  }, [auction?.id, user]);

  useEffect(() => {
    if (!auction || auction.status !== 'ENDED' || user?.role !== 'USER' || Number(auction.winnerId) !== Number(user.id)) {
      setPaymentSession(null);
      return;
    }
    let active = true;
    api.get(`/api/auctions/${id}/payment`)
      .then((session) => { if (active) setPaymentSession(session); })
      .catch(() => { if (active) setPaymentSession(null); });
    return () => { active = false; };
  }, [id, auction?.status, auction?.winnerId, user?.id, user?.role]);

  useEffect(() => {
    if (!auction) return;
    let active = true;
    api.get(`/api/auctions/${id}/related`)
      .then((items) => { if (active) setRelated(items || []); })
      .catch(() => { if (active) setRelated([]); });
    return () => { active = false; };
  }, [id, auction?.id]);

  const triggerPulse = (kind) => {
    setPulseType(kind);
    setTimeout(() => setPulseType(null), 900);
  };

  const sseStatus = useSSE(
    `/api/auctions/${id}/stream`,
    {
      CONNECTED: (ev) => {
        if (typeof ev?.viewers === 'number') setViewerCount(ev.viewers);
      },
      VIEWERS: (ev) => {
        if (typeof ev?.viewers === 'number') setViewerCount(ev.viewers);
      },
      BID_PLACED: (ev) => {
        if (!ev) return;
        const wasLeading = user && auction?.highestBidderId === user.id;
        const outbidNow = wasLeading && ev.highestBidderId && ev.highestBidderId !== user.id;
        triggerPulse(outbidNow ? 'coral' : 'tide');
        loadAll();
      },
      EXTENDED: (ev) => {
        if (ev?.endTime) {
          setAuction((prev) => (prev ? { ...prev, endTime: ev.endTime } : prev));
          addToast('Anti-snipe active: auction extended by 2 minutes.', 'info');
        }
      },
      CLOSED: (event) => {
        loadAll();
        if (user && Number(event?.winnerId) === Number(user.id)) {
          setWinMoment(true);
          setTimeout(() => setWinMoment(false), 1400);
          addToast('You won this auction!', 'success');
        }
        addToast('This auction has closed.', 'info');
      },
    },
    Boolean(id)
  );

  const handlePlaceBid = async (amountValue) => {
    setBidError('');
    const numeric = Number(amountValue);
    if (!amountValue || Number.isNaN(numeric) || numeric <= 0) {
      setBidError('Enter a valid bid amount.');
      return;
    }

    setSubmitting(true);
    try {
      await api.post(`/api/auctions/${id}/bids`, { amount: numeric });
      addToast('Bid placed.', 'success');
      triggerPulse('tide');
      await loadAll();
    } catch (err) {
      let friendly = err?.fieldErrors?.[0]?.message || err?.message || 'Bid rejected.';
      if (err?.status === 401) {
        friendly = 'Please log in with a bidder account to place a bid.';
      } else if (err?.status === 403) {
        friendly = err.message && !err.message.startsWith('Request failed')
          ? err.message
          : 'This account is not authorized to place bids.';
      } else if (err instanceof TypeError || friendly === 'Failed to fetch') {
        friendly = 'Unable to reach the server. Please check your connection and try again.';
      }
      setBidError(friendly);
      triggerPulse('coral');
    } finally {
      setSubmitting(false);
    }
  };

  const toggleWatch = async () => {
    if (user?.role === 'USER') {
      try {
        if (watching) {
          await api.delete(`/api/me/watchlist/${auction.id}`);
          setWatching(false);
          setRemindOnStart(false);
          addToast('Removed from your watchlist.', 'info');
        } else {
          const res = await api.post(`/api/me/watchlist/${auction.id}`);
          setWatching(true);
          setRemindOnStart(Boolean(res?.remindOnStart));
          addToast('Added to your watchlist.', 'success');
        }
      } catch (err) {
        addToast(err.message || 'Could not update watchlist.', 'error');
      }
      return;
    }

    try {
      const watched = JSON.parse(localStorage.getItem('bidglass.watchlist') || '[]');
      const next = watching ? watched.filter((itemId) => itemId !== auction.id) : [auction.id, ...watched.filter((itemId) => itemId !== auction.id)];
      localStorage.setItem('bidglass.watchlist', JSON.stringify(next));
      setWatching(!watching);
      addToast(watching ? 'Removed from your watchlist.' : 'Added to your watchlist.', 'success');
    } catch {
      addToast('Your browser could not save the watchlist.', 'error');
    }
  };

  const toggleRemind = async () => {
    if (!user) {
      addToast('Log in to receive a reminder when this auction goes live.', 'info');
      navigate('/login');
      return;
    }
    if (user.role !== 'USER') {
      addToast('Switch to a bidder account to set reminders.', 'info');
      return;
    }
    try {
      if (remindOnStart) {
        await api.delete(`/api/me/watchlist/${auction.id}`);
        setWatching(false);
        setRemindOnStart(false);
        addToast('Start reminder removed.', 'info');
      } else {
        await api.post(`/api/me/watchlist/${auction.id}?remind=true`);
        setWatching(true);
        setRemindOnStart(true);
        addToast('We will notify you when bidding starts.', 'success');
      }
    } catch (err) {
      addToast(err.message || 'Could not update reminder.', 'error');
    }
  };

  const shareAuction = async () => {
    const url = window.location.href;
    try {
      if (navigator.share) await navigator.share({ title: auction.title, url });
      else {
        await navigator.clipboard.writeText(url);
        addToast('Link copied.', 'success');
      }
    } catch (err) {
      if (err.name !== 'AbortError') addToast('Could not share this link.', 'error');
    }
  };

  if (loading) {
    return <div className="skeleton" style={{ height: 420 }} />;
  }

  if (error || !auction) {
    return (
      <div className="glass empty-state">
        <h2>Auction unavailable</h2>
        <p style={{ color: 'var(--text-dim)' }}>{error || 'This item could not be found.'}</p>
        <Link to="/" className="btn btn--primary">
          Back to auctions
        </Link>
      </div>
    );
  }

  return (
    <div>
      <div style={{ marginBottom: 16 }}>
        <Link to="/" style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
          ← Back to auctions
        </Link>
      </div>

      <div className="detail-layout">
        <div>
          <AuctionGallery auction={auction} />

          <div className="glass detail-section">
            <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', marginBottom: 6 }}>
              {auction.category} • {auction.type === 'SEALED_BID' ? 'Sealed bid' : 'English auction'}
            </div>
            <h1 style={{ fontSize: 'var(--text-xl)', marginBottom: 12 }}>{auction.title}</h1>
            <div className="auction-detail-actions">
              <button type="button" className={`btn ${watching ? 'btn--accent' : 'btn--secondary'}`} onClick={toggleWatch} aria-pressed={watching}>
                {watching ? '♥ Watching' : '♡ Watch'}
              </button>
              <button type="button" className="btn btn--secondary" onClick={shareAuction}>Share auction</button>
            </div>
            <p style={{ color: 'var(--text-dim)', lineHeight: 1.65 }}>{auction.description}</p>
            {auction.status === 'ENDED' && (
              <p className="auction-result">
                {auction.winnerName
                  ? `Sold for ${new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' }).format(Number(auction.currentPrice))} to ${auction.winnerName.split(' ')[0]} ${auction.winnerName.split(' ').pop()?.charAt(0)}.`
                  : 'Unsold · no bids were placed.'}
              </p>
            )}
          </div>

          <BidHistory bidData={bidData} auctionType={auction.type} auctionStatus={auction.status} />

          {related.length > 0 && (
            <section className="related-section">
              <div className="ending-strip__heading">
                <div>
                  <span className="section-kicker">Same category</span>
                  <h2>You might also like</h2>
                </div>
              </div>
              <div className="auction-grid">
                {related.map((item) => <AuctionCard key={item.id} auction={item} />)}
              </div>
            </section>
          )}
        </div>

        <BidPanel
          auction={auction}
          user={user}
          pulseType={pulseType}
          submitting={submitting}
          bidError={bidError}
          bidHistory={bidData?.bids || []}
          viewerCount={viewerCount}
          sseStatus={sseStatus}
          remindOnStart={remindOnStart}
          onToggleRemind={toggleRemind}
          onPlaceBid={handlePlaceBid}
          onAutoBidUpdated={loadAll}
          paymentSession={paymentSession}
        />
      </div>
      {winMoment && (
        <div className="win-moment" aria-hidden="true">
          {Array.from({ length: 18 }, (_, index) => <i key={index} style={{ '--confetti-index': index }} />)}
        </div>
      )}
    </div>
  );
}
