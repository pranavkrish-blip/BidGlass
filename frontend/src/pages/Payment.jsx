import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api, formatMoney } from '../api/client';
import { useToast } from '../hooks/useToast';

function formatCountdown(seconds) {
  const safe = Math.max(0, Math.floor(seconds));
  const mins = String(Math.floor(safe / 60)).padStart(2, '0');
  const secs = String(safe % 60).padStart(2, '0');
  return `${mins}:${secs}`;
}

export default function Payment() {
  const { id } = useParams();
  const { addToast } = useToast();

  const [session, setSession] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [confirmError, setConfirmError] = useState('');
  const [confirming, setConfirming] = useState(false);
  const [remainingSeconds, setRemainingSeconds] = useState(0);
  const [clockOffsetMs, setClockOffsetMs] = useState(0);
  const [qrFailed, setQrFailed] = useState(false);

  const syncSession = useCallback((data) => {
    setSession(data);
    if (data?.serverTime && data?.deadline) {
      const serverNowMs = Date.parse(data.serverTime);
      const clientNowMs = Date.now();
      const offset = Number.isNaN(serverNowMs) ? 0 : serverNowMs - clientNowMs;
      setClockOffsetMs(offset);
      const deadlineMs = Date.parse(data.deadline);
      const secs = Number.isNaN(deadlineMs)
        ? Number(data.remainingSeconds || 0)
        : Math.max(0, Math.ceil((deadlineMs - (clientNowMs + offset)) / 1000));
      setRemainingSeconds(secs);
    } else {
      setRemainingSeconds(Number(data?.remainingSeconds || 0));
    }
  }, []);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    api
      .post(`/api/auctions/${id}/payment/start`)
      .then((data) => {
        if (active) syncSession(data);
      })
      .catch((err) => {
        if (active) setError(err?.message || 'Unable to load payment session.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [id, syncSession]);

  useEffect(() => {
    if (!session || session.status !== 'PENDING' || !session.deadline) return undefined;
    const deadlineMs = Date.parse(session.deadline);
    if (Number.isNaN(deadlineMs)) return undefined;

    const tick = () => {
      const estimatedServerNow = Date.now() + clockOffsetMs;
      const secs = Math.max(0, Math.ceil((deadlineMs - estimatedServerNow) / 1000));
      setRemainingSeconds(secs);
    };
    tick();
    const timer = setInterval(tick, 1000);
    return () => clearInterval(timer);
  }, [session, clockOffsetMs]);

  const effectiveStatus = useMemo(() => {
    if (!session) return null;
    if (session.status === 'PENDING' && remainingSeconds <= 0) return 'EXPIRED';
    return session.status;
  }, [session, remainingSeconds]);

  const upiPaymentLink = useMemo(() => {
    if (!session) return '';
    const params = new URLSearchParams({
      pa: 'pranavkrishnavp06@okicici',
      pn: 'Pranav krishna',
      am: Number(session.amount).toFixed(2),
      cu: 'INR',
      tn: `BidGlass ${session.reference}`,
    });
    return `upi://pay?${params.toString()}`;
  }, [session]);

  const handleConfirmPaid = async () => {
    setConfirmError('');
    setConfirming(true);
    try {
      const updated = await api.post(`/api/auctions/${id}/payment/confirm`);
      syncSession(updated);
      addToast('Payment report saved. The UPI transfer is not verified by BidGlass.', 'success');
    } catch (err) {
      setConfirmError(err?.message || 'Could not confirm payment.');
      addToast(err?.message || 'Could not confirm payment.', 'error');
      // Refresh session state from server so EXPIRED / PAID status stays accurate.
      api
        .get(`/api/auctions/${id}/payment`)
        .then((latest) => syncSession(latest))
        .catch(() => {});
    } finally {
      setConfirming(false);
    }
  };

  if (loading) {
    return <div className="skeleton" style={{ height: 380 }} />;
  }

  if (error || !session) {
    return (
      <div className="glass empty-state" style={{ maxWidth: 560, margin: '32px auto' }}>
        <h2>Payment unavailable</h2>
        <p style={{ color: 'var(--text-dim)' }}>{error || 'Payment session not found.'}</p>
        <Link to={`/auctions/${id}`} className="btn btn--primary">
          Back to auction
        </Link>
      </div>
    );
  }

  return (
    <div style={{ maxWidth: 760, margin: '0 auto' }}>
      <div style={{ marginBottom: 16 }}>
        <Link to={`/auctions/${id}`} style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
          ← Back to auction
        </Link>
      </div>

      <div className="glass" style={{ padding: 'var(--space-6)' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 12, flexWrap: 'wrap', marginBottom: 20 }}>
          <div>
            <span className="section-kicker">Winner checkout · UPI payment</span>
            <h1 style={{ fontSize: 'var(--text-xl)', marginTop: 4 }}>{session.auctionTitle}</h1>
            <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)', marginTop: 4 }}>
              Reference: <strong className="tabular-nums">{session.reference}</strong> · Winner: <strong>{session.winnerName}</strong>
            </p>
          </div>
          <span
            className={`badge ${
              effectiveStatus === 'PAID'
                ? 'badge--live'
                : effectiveStatus === 'EXPIRED'
                  ? 'badge--ended'
                  : 'badge--ending'
            }`}
          >
            {effectiveStatus === 'PAID' ? 'REPORTED' : effectiveStatus}
          </span>
        </div>

        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))',
            gap: 'var(--space-5)',
            alignItems: 'center',
          }}
        >
          {/* Left column: user's supplied UPI QR code */}
          <div
            className="glass glass--strong"
            style={{
              padding: 16,
              textAlign: 'center',
              borderRadius: 'var(--radius-md)',
            }}
          >
            {!qrFailed ? (
              <img
                src="/payment-upi-qr.png"
                alt="UPI payment QR code for Pranav krishna"
                onError={() => setQrFailed(true)}
                style={{
                  width: '100%',
                  maxWidth: 320,
                  borderRadius: 'var(--radius-sm)',
                  margin: '0 auto',
                  display: 'block',
                }}
              />
            ) : (
              <div
                style={{
                  padding: '36px 20px',
                  borderRadius: 'var(--radius-sm)',
                  border: '1px dashed var(--hairline)',
                  background: 'rgba(255,255,255,0.6)',
                }}
              >
                <div style={{ fontWeight: 700, fontSize: 'var(--text-lg)' }}>UPI QR unavailable</div>
                <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)', marginTop: 8 }}>
                  Use UPI ID pranavkrishnavp06@okicici and pay {formatMoney(session.amount)}.
                </p>
              </div>
            )}
            <p style={{ fontSize: 'var(--text-sm)', fontWeight: 700, marginTop: 10 }}>
              Payee: Pranav krishna
            </p>
            <p style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', marginTop: 4 }}>
              UPI ID: pranavkrishnavp06@okicici
            </p>
          </div>

          {/* Right column: amount, countdown, and confirm action */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
            <div style={{ padding: 16, borderRadius: 'var(--radius-sm)', border: '1px solid var(--hairline)' }}>
              <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>Exact winning amount to pay</div>
              <div style={{ fontSize: 'var(--text-2xl, 1.8rem)', fontWeight: 700, marginTop: 4 }} className="tabular-nums">
                {formatMoney(session.amount)}
              </div>
            </div>

            {effectiveStatus === 'PENDING' && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                <a href={upiPaymentLink} className="btn btn--secondary" style={{ width: '100%', textAlign: 'center' }}>
                  Open UPI app · {formatMoney(session.amount)}
                </a>
                <p style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', margin: 0 }}>
                  Scan the QR or open a UPI app. Verify the payee and pay exactly the amount above; if the QR does not fill it in, enter it yourself.
                </p>
              </div>
            )}

            {effectiveStatus === 'PENDING' && (
              <div
                role="timer"
                aria-live="polite"
                style={{
                  padding: 16,
                  borderRadius: 'var(--radius-sm)',
                  background: 'var(--peach-soft)',
                }}
              >
                <div style={{ fontSize: 'var(--text-xs)', color: 'var(--peach-ink)', fontWeight: 700 }}>
                  Time remaining to pay and report
                </div>
                <div style={{ fontSize: '1.75rem', fontWeight: 700, marginTop: 4 }} className="tabular-nums">
                  {formatCountdown(remainingSeconds)}
                </div>
                <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', marginTop: 4 }}>
                  Server deadline: {new Date(session.deadline).toLocaleTimeString()}
                </div>
              </div>
            )}

            {effectiveStatus === 'PAID' && (
              <div
                role="status"
                style={{
                  padding: 16,
                  borderRadius: 'var(--radius-sm)',
                  border: '1px solid var(--hairline)',
                  background: 'rgba(22, 163, 74, 0.1)',
                }}
              >
                <strong style={{ display: 'block', marginBottom: 4 }}>Payment reported</strong>
                <p style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)', margin: 0 }}>
                  You reported paying at {session.paidAt ? new Date(session.paidAt).toLocaleString() : 'just now'}. BidGlass cannot verify the UPI transfer. Reference:{' '}
                  <span className="tabular-nums">{session.reference}</span>
                </p>
              </div>
            )}

            {effectiveStatus === 'EXPIRED' && (
              <div
                role="alert"
                style={{
                  padding: 16,
                  borderRadius: 'var(--radius-sm)',
                  border: '1px solid rgba(220, 38, 38, 0.35)',
                  background: 'rgba(220, 38, 38, 0.08)',
                }}
              >
                <strong style={{ display: 'block', marginBottom: 4 }}>Payment window expired</strong>
                <p style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)', margin: 0 }}>
                  The 4-minute payment window has elapsed. Payment reporting is disabled.
                </p>
              </div>
            )}

            {confirmError && effectiveStatus !== 'EXPIRED' && (
              <div role="alert" style={{ color: '#b91c1c', fontSize: 'var(--text-sm)', fontWeight: 600 }}>
                {confirmError}
              </div>
            )}

            {effectiveStatus === 'PENDING' && (
              <button
                type="button"
                className="btn btn--accent"
                disabled={confirming || remainingSeconds <= 0}
                onClick={handleConfirmPaid}
                style={{ width: '100%' }}
              >
                {confirming ? 'Recording…' : `I’ve paid ${formatMoney(session.amount)}`}
              </button>
            )}

            <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
              <Link to="/my-bids" className="btn btn--secondary" style={{ flex: 1, textAlign: 'center' }}>
                My bids
              </Link>
              <Link to="/" className="btn btn--secondary" style={{ flex: 1, textAlign: 'center' }}>
                Browse auctions
              </Link>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
