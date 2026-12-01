import React, { useState, useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { api, formatMoney, formatRupeesInText, CURRENCY } from '../api/client';
import { useToast } from '../hooks/useToast';
import StatusBadge from './StatusBadge';
import Countdown from './Countdown';
import FormField from './FormField';

export default function BidPanel({
  auction,
  user,
  pulseType,
  submitting,
  bidError,
  bidHistory = [],
  viewerCount = 0,
  sseStatus = 'connected',
  remindOnStart = false,
  onToggleRemind,
  onPlaceBid,
  onAutoBidUpdated,
  paymentSession = null,
}) {
  const { addToast } = useToast();
  const [amount, setAmount] = useState('');
  const [rolling, setRolling] = useState(false);
  const [autoBidOpen, setAutoBidOpen] = useState(false);
  const [autoBidMax, setAutoBidMax] = useState('');
  const [autoBidError, setAutoBidError] = useState('');
  const [autoBidBusy, setAutoBidBusy] = useState(false);
  const prevPriceRef = useRef(auction.currentPrice);

  useEffect(() => {
    if (!auction.minimumNextBid) return;
    if (!amount || Number(amount) < Number(auction.minimumNextBid)) {
      setAmount(String(auction.minimumNextBid));
    }
  }, [auction.minimumNextBid]);

  useEffect(() => {
    if (prevPriceRef.current !== auction.currentPrice) {
      prevPriceRef.current = auction.currentPrice;
      setRolling(true);
      const t = setTimeout(() => setRolling(false), 450);
      return () => clearTimeout(t);
    }
  }, [auction.currentPrice]);

  useEffect(() => {
    if (!autoBidOpen) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !autoBidBusy) setAutoBidOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [autoBidOpen, autoBidBusy]);

  const handleSubmit = (e) => {
    e.preventDefault();
    onPlaceBid(amount);
  };

  const openAutoBidModal = () => {
    setAutoBidError('');
    setAutoBidMax(
      auction.myAutoBid
        ? String(auction.myAutoBid)
        : String(Number(auction.minimumNextBid) + Number(auction.minIncrement) * 2)
    );
    setAutoBidOpen(true);
  };

  const handleSaveAutoBid = async (e) => {
    e.preventDefault();
    setAutoBidError('');
    const numeric = Number(autoBidMax);
    if (!autoBidMax || Number.isNaN(numeric) || numeric <= 0) {
      setAutoBidError('Enter a valid maximum amount.');
      return;
    }
    setAutoBidBusy(true);
    try {
      await api.put(`/api/me/auctions/${auction.id}/autobid`, { maxAmount: numeric });
      addToast('Auto-bid saved.', 'success');
      setAutoBidOpen(false);
      await onAutoBidUpdated?.();
    } catch (err) {
      setAutoBidError(formatRupeesInText(err.message || 'Could not save auto-bid.'));
    } finally {
      setAutoBidBusy(false);
    }
  };

  const handleCancelAutoBid = async () => {
    setAutoBidBusy(true);
    try {
      await api.delete(`/api/me/auctions/${auction.id}/autobid`);
      addToast('Auto-bid cancelled.', 'info');
      setAutoBidOpen(false);
      await onAutoBidUpdated?.();
    } catch (err) {
      setAutoBidError(err.message || 'Could not cancel auto-bid.');
    } finally {
      setAutoBidBusy(false);
    }
  };

  const priceFormatted = formatMoney(auction.currentPrice);
  const isSealedLive = auction.type === 'SEALED_BID' && auction.status === 'LIVE';
  const isUserLeading = user && auction.highestBidderId != null && Number(auction.highestBidderId) === Number(user.id);
  const hasBeenOutbid = user && !isUserLeading && bidHistory.some((bid) => Number(bid.bidderId) === Number(user.id));
  const endingSoon = auction.status === 'LIVE' && new Date(auction.endTime).getTime() - Date.now() <= 1800000;

  return (
    <aside
      className={`bid-lens${
        pulseType === 'tide' ? ' bid-lens--pulse-tide' : pulseType === 'coral' ? ' bid-lens--pulse-coral' : ''
      }`}
    >
      {/* Header row: label + starting price + status badges */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 12, gap: 8, flexWrap: 'wrap' }}>
        <div>
          <span style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)', display: 'block' }}>
            {isSealedLive ? 'Minimum sealed bid' : auction.status === 'ENDED' ? 'Final price' : 'Current bid'}
          </span>
          {auction.startPrice != null && (
            <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', marginTop: 2 }}>
              Starting price: {formatMoney(auction.startPrice)}
            </div>
          )}
        </div>
        <div style={{ display: 'inline-flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
          {sseStatus === 'reconnecting' && (
            <span className="sse-reconnecting-chip" role="status">Reconnecting…</span>
          )}
          {viewerCount > 0 && auction.status === 'LIVE' && (
            <span className="viewer-pill">{viewerCount} watching</span>
          )}
          <StatusBadge status={auction.status} endingSoon={endingSoon} type={auction.type} />
        </div>
      </div>

      {/* Winning / outbid banners */}
      {user && isUserLeading && auction.status === 'LIVE' && (
        <div className="bid-state-banner bid-state-banner--winning">You're winning this auction</div>
      )}
      {hasBeenOutbid && auction.status === 'LIVE' && (
        <div className="bid-state-banner bid-state-banner--outbid">
          <span>You've been outbid.</span>
          <button
            type="button"
            className="btn btn--secondary btn--sm"
            disabled={submitting}
            onClick={() => onPlaceBid(auction.minimumNextBid)}
          >
            Bid again · {formatMoney(auction.minimumNextBid)}
          </button>
        </div>
      )}

      {/* Animated current price */}
      <div
        className={`bid-lens__price${rolling ? ' bid-lens__price--rolling' : ''}`}
        aria-live="polite"
      >
        {priceFormatted.split('').map((ch, idx) => (
          <span key={`${idx}-${ch}`} className="bid-lens__digit">
            {ch}
          </span>
        ))}
      </div>

      {/* Countdown + bid count */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 12, paddingBottom: 16, borderBottom: '1px solid var(--hairline)' }}>
        <span style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
          {auction.status === 'SCHEDULED' ? 'Starts in ' : 'Ends in '}
          <Countdown endTime={auction.endTime} startTime={auction.startTime} status={auction.status} />
        </span>
        <span style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
          {auction.bidCount} {auction.bidCount === 1 ? 'bid' : 'bids'}
        </span>
      </div>

      {isSealedLive && auction.mySealedBid && (
        <div style={{ marginTop: 14, padding: '10px 12px', borderRadius: 'var(--radius-sm)', background: 'var(--peach-soft)', fontSize: 'var(--text-sm)' }}>
          Your current sealed bid: <strong className="tabular-nums">{formatMoney(auction.mySealedBid)}</strong>
        </div>
      )}

      {auction.status === 'ENDED' && (
        <div style={{ marginTop: 16, display: 'flex', flexDirection: 'column', gap: 12 }}>
          <div style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
            {auction.winnerName
              ? `Won by ${auction.winnerName} for ${formatMoney(auction.currentPrice)}.`
              : 'Auction ended with no bids.'}
          </div>
          {user?.role === 'USER' && auction.winnerId != null && Number(auction.winnerId) === Number(user.id) && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {paymentSession?.status === 'PAID' ? (
                <>
                  <div className="bid-state-banner bid-state-banner--winning">
                    Payment reported · {paymentSession.reference}
                  </div>
                  <Link to={`/auctions/${auction.id}/payment`} className="btn btn--secondary" style={{ width: '100%' }}>
                    View payment receipt
                  </Link>
                </>
              ) : paymentSession?.status === 'EXPIRED' ? (
                <>
                  <div className="bid-state-banner bid-state-banner--outbid">
                    <span>Payment window expired.</span>
                  </div>
                  <Link to={`/auctions/${auction.id}/payment`} className="btn btn--secondary" style={{ width: '100%' }}>
                    View payment status
                  </Link>
                </>
              ) : (
                <Link to={`/auctions/${auction.id}/payment`} className="btn btn--accent" style={{ width: '100%' }}>
                  Proceed to Payment
                </Link>
              )}
            </div>
          )}
        </div>
      )}

      {auction.status === 'SCHEDULED' && (
        <div style={{ marginTop: 16, display: 'flex', flexDirection: 'column', gap: 10 }}>
          <p style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
            Bidding opens when the countdown reaches zero.
          </p>
          <button type="button" className="btn btn--accent" disabled style={{ width: '100%' }}>
            Place bid (not open yet)
          </button>
          <button
            type="button"
            className={`btn ${remindOnStart ? 'btn--primary' : 'btn--secondary'}`}
            style={{ width: '100%' }}
            onClick={onToggleRemind}
            aria-pressed={remindOnStart}
          >
            {remindOnStart ? 'Reminder set' : 'Remind me when live'}
          </button>
        </div>
      )}

      {auction.status === 'LIVE' && !user && (
        <div style={{ marginTop: 20, display: 'flex', flexDirection: 'column', gap: 10 }}>
          <Link to="/login" className="btn btn--primary" style={{ width: '100%' }}>
            Log in to bid
          </Link>
          <Link to="/register" className="btn btn--secondary" style={{ width: '100%' }}>
            Create account
          </Link>
        </div>
      )}

      {auction.status === 'LIVE' && user?.role === 'ADMIN' && (
        <div style={{ marginTop: 16, fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
          Admin accounts cannot place bids. Manage this item from the Admin panel.
        </div>
      )}

      {auction.status === 'LIVE' && user?.role === 'USER' && (
        <form onSubmit={handleSubmit} style={{ marginTop: 18, display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="quick-bids" aria-label="Quick bid amounts">
            {[1, 2, 5].map((multiple) => {
              const value = Number(auction.minimumNextBid) + (multiple - 1) * Number(auction.minIncrement);
              return (
                <button key={multiple} type="button" className="chip" onClick={() => setAmount(String(value))}>
                  {multiple === 1 ? 'Minimum' : `+${multiple}× step`} · {formatMoney(value)}
                </button>
              );
            })}
          </div>
          <FormField
            id="bid-amount-input"
            label={`Your bid (${CURRENCY})`}
            required
            error={bidError}
            hint={`Min ${formatMoney(auction.minimumNextBid)}`}
          >
            <input
              id="bid-amount-input"
              type="number"
              step="0.01"
              min={auction.minimumNextBid}
              required
              aria-required="true"
              className={`form-field__input tabular-nums${bidError ? ' form-field__input--error' : ''}`}
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
            />
          </FormField>

          <button
            type="submit"
            className="btn btn--accent"
            disabled={submitting || isUserLeading}
            style={{ width: '100%' }}
          >
            {submitting ? 'Placing bid…' : isUserLeading ? 'You hold the lead' : 'Place bid'}
          </button>

          {auction.type === 'ENGLISH' && (
            <div className="autobid-bar">
              <div>
                <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>Auto-bid (proxy)</div>
                <strong style={{ fontSize: 'var(--text-sm)' }} className="tabular-nums">
                  {auction.myAutoBid ? `Active up to ${formatMoney(auction.myAutoBid)}` : 'Not configured'}
                </strong>
              </div>
              <button type="button" className="btn btn--secondary btn--sm" onClick={openAutoBidModal}>
                {auction.myAutoBid ? 'Edit max' : 'Set auto-bid'}
              </button>
            </div>
          )}
        </form>
      )}

      {autoBidOpen && (
        <div
          className="modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-labelledby="autobid-modal-title"
          onClick={(e) => {
            if (e.target === e.currentTarget && !autoBidBusy) setAutoBidOpen(false);
          }}
        >
          <form className="glass glass--strong modal" onSubmit={handleSaveAutoBid}>
            <h2 id="autobid-modal-title" style={{ fontSize: 'var(--text-lg)' }}>
              Automatic proxy bidding
            </h2>
            <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)', lineHeight: 1.55 }}>
              Set the highest amount you are willing to pay. BidGlass automatically bids only the minimum increment needed to keep you ahead, up to your ceiling. If two bidders choose the same ceiling, the earlier auto-bid wins.
            </p>
            <FormField
              id="autobid-max-input"
              label={`Maximum bid (${CURRENCY})`}
              required
              error={autoBidError}
              hint={`Current minimum: ${formatMoney(auction.minimumNextBid)}`}
            >
              <input
                id="autobid-max-input"
                type="number"
                step="0.01"
                min={isUserLeading ? auction.currentPrice : auction.minimumNextBid}
                required
                aria-required="true"
                className={`form-field__input tabular-nums${autoBidError ? ' form-field__input--error' : ''}`}
                value={autoBidMax}
                onChange={(e) => setAutoBidMax(e.target.value)}
              />
            </FormField>
            <div style={{ display: 'flex', justifyContent: 'space-between', gap: 10, flexWrap: 'wrap' }}>
              {auction.myAutoBid ? (
                <button
                  type="button"
                  className="btn btn--danger btn--sm"
                  disabled={autoBidBusy}
                  onClick={handleCancelAutoBid}
                >
                  Cancel auto-bid
                </button>
              ) : (
                <span />
              )}
              <div style={{ display: 'flex', gap: 10 }}>
                <button
                  type="button"
                  className="btn btn--secondary"
                  disabled={autoBidBusy}
                  onClick={() => setAutoBidOpen(false)}
                >
                  Cancel
                </button>
                <button type="submit" className="btn btn--primary" disabled={autoBidBusy}>
                  {autoBidBusy ? 'Saving…' : 'Save auto-bid'}
                </button>
              </div>
            </div>
          </form>
        </div>
      )}
    </aside>
  );
}
