import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, formatMoney, API_BASE } from '../../api/client';
import { useToast } from '../../hooks/useToast';
import ConfirmModal from '../../components/ConfirmModal';
import StatusBadge from '../../components/StatusBadge';

export default function ManageAuctions() {
  const { addToast } = useToast();
  const [auctions, setAuctions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [confirmState, setConfirmState] = useState(null);
  const [busy, setBusy] = useState(false);

  const load = async () => {
    setLoading(true);
    try {
      const page = await api.get('/api/auctions?status=ALL&includeHidden=true&page=0&size=100');
      setAuctions(page.content || []);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const handleVisibility = async (auction) => {
    try {
      const hiddenFromPublic = !auction.hiddenFromPublic;
      await api.post(`/api/admin/auctions/${auction.id}/visibility`, { hiddenFromPublic });
      addToast(hiddenFromPublic ? 'Ended auction hidden from public listings.' : 'Ended auction shown in public listings.', 'success');
      await load();
    } catch (err) {
      addToast(err.message || 'Visibility update failed.', 'error');
    }
  };

  const handleConfirm = async () => {
    if (!confirmState) return;
    setBusy(true);
    try {
      if (confirmState.action === 'delete') {
        await api.del(`/api/admin/auctions/${confirmState.auction.id}`);
        addToast('Item deleted.', 'success');
      } else {
        await api.post(`/api/admin/auctions/${confirmState.auction.id}/close`);
        addToast('Auction closed.', 'success');
      }
      setConfirmState(null);
      await load();
    } catch (err) {
      addToast(err.message || 'Action failed.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Manage auctions</h1>
          <p className="page-header__sub">Edit listings, hide ended auctions from public browsing, or delete items with zero bids.</p>
        </div>
        <div style={{ display: 'flex', gap: 10 }}>
          <a href={`${API_BASE}/api/admin/auctions/export`} className="btn btn--secondary" download>
            Export CSV
          </a>
          <Link to="/admin/auctions/new" className="btn btn--primary">
            Add item
          </Link>
        </div>
      </div>

      {loading ? (
        <div className="skeleton" style={{ height: 280 }} />
      ) : (
        <div className="glass" style={{ padding: 12 }}>
          <div className="table-scroll">
            <table className="glass-table">
              <thead>
                <tr>
                  <th>Title</th>
                  <th>Type</th>
                  <th>Status</th>
                  <th>Price</th>
                  <th>Bids</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {auctions.map((a) => (
                  <tr key={a.id}>
                    <td>
                      <Link to={`/auctions/${a.id}`} style={{ fontWeight: 600 }}>
                        {a.title}
                      </Link>
                      <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>{a.category}</div>
                      {a.hiddenFromPublic && <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>Hidden from website</div>}
                    </td>
                    <td>{a.type === 'SEALED_BID' ? 'Sealed' : 'English'}</td>
                    <td>
                      <StatusBadge status={a.status} endingSoon={a.endingSoon} type={a.type} />
                    </td>
                    <td className="tabular-nums">{formatMoney(a.currentPrice)}</td>
                    <td className="tabular-nums">{a.bidCount}</td>
                    <td>
                      <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                        <Link to={`/admin/auctions/${a.id}/edit`} className="btn btn--secondary btn--sm">
                          Edit
                        </Link>
                        {a.status === 'LIVE' && (
                          <button
                            type="button"
                            className="btn btn--secondary btn--sm"
                            onClick={() => setConfirmState({ action: 'close', auction: a })}
                          >
                            Close auction
                          </button>
                        )}
                        {a.status === 'ENDED' && (
                          <button
                            type="button"
                            className="btn btn--secondary btn--sm"
                            onClick={() => handleVisibility(a)}
                          >
                            {a.hiddenFromPublic ? 'Show on website' : 'Hide from website'}
                          </button>
                        )}
                        {a.bidCount === 0 && (
                          <button
                            type="button"
                            className="btn btn--danger btn--sm"
                            onClick={() => setConfirmState({ action: 'delete', auction: a })}
                          >
                            Delete
                          </button>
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

      <ConfirmModal
        open={Boolean(confirmState)}
        title={confirmState?.action === 'delete' ? 'Delete this item?' : 'Close this auction early?'}
        body={
          confirmState?.action === 'delete'
            ? `"${confirmState?.auction?.title}" will be permanently removed.`
            : `"${confirmState?.auction?.title}" will close immediately and pick a winner.`
        }
        confirmLabel={confirmState?.action === 'delete' ? 'Delete' : 'Close auction'}
        busy={busy}
        onConfirm={handleConfirm}
        onCancel={() => setConfirmState(null)}
      />
    </div>
  );
}


