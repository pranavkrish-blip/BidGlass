import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import { useToast } from '../../hooks/useToast';

export default function Dashboard() {
  const { addToast } = useToast();
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(true);
  const [demoBusy, setDemoBusy] = useState(false);

  const loadDashboard = () =>
    api.get('/api/admin/dashboard').then((d) => setStats(d));

  useEffect(() => {
    loadDashboard().finally(() => setLoading(false));
  }, []);

  const toggleDemoBots = async () => {
    setDemoBusy(true);
    try {
      const running = Boolean(stats?.demoBotsRunning);
      const endpoint = running ? '/api/admin/demo/stop' : '/api/admin/demo/start';
      const res = await api.post(endpoint);
      setStats((prev) => (prev ? { ...prev, demoBotsRunning: Boolean(res?.running) } : prev));
      addToast(running ? 'Demo bidders stopped.' : 'Demo bidders started.', 'info');
    } catch (err) {
      addToast(err.message || 'Could not update demo bidders.', 'error');
    } finally {
      setDemoBusy(false);
    }
  };

  if (loading) return <div className="skeleton" style={{ height: 260 }} />;

  return (
    <div>
      <div className="page-header">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
            <h1 className="page-header__title">Admin dashboard</h1>
            {stats?.demoMode && <span className="demo-chip">Demo data</span>}
          </div>
          <p className="page-header__sub">Live platform counts and recent auction activity.</p>
        </div>
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
          {stats?.demoMode && (
            <button
              type="button"
              className={`btn ${stats?.demoBotsRunning ? 'btn--danger' : 'btn--secondary'}`}
              disabled={demoBusy}
              onClick={toggleDemoBots}
            >
              {demoBusy
                ? 'Updating…'
                : stats?.demoBotsRunning
                ? 'Stop demo bots'
                : 'Start demo bots'}
            </button>
          )}
          <Link to="/admin/auctions/new" className="btn btn--primary">
            Add item
          </Link>
        </div>
      </div>

      <div className="stats-grid">
        <div className="glass stat-card">
          <div className="stat-card__label">Live auctions</div>
          <div className="stat-card__value tabular-nums">{stats?.liveCount ?? 0}</div>
        </div>
        <div className="glass stat-card">
          <div className="stat-card__label">Scheduled</div>
          <div className="stat-card__value tabular-nums">{stats?.scheduledCount ?? 0}</div>
        </div>
        <div className="glass stat-card">
          <div className="stat-card__label">Ended</div>
          <div className="stat-card__value tabular-nums">{stats?.endedCount ?? 0}</div>
        </div>
        <div className="glass stat-card">
          <div className="stat-card__label">Total bids</div>
          <div className="stat-card__value tabular-nums">{stats?.totalBids ?? 0}</div>
        </div>
        <div className="glass stat-card">
          <div className="stat-card__label">Users</div>
          <div className="stat-card__value tabular-nums">{stats?.totalUsers ?? 0}</div>
        </div>
      </div>

      <div className="glass" style={{ padding: 20 }}>
        <h2 style={{ fontSize: 'var(--text-lg)', marginBottom: 12 }}>Recent activity feed</h2>
        {!stats?.recentActivity?.length ? (
          <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)' }}>
            No live events recorded yet during this server session.
          </p>
        ) : (
          <ul style={{ margin: 0, paddingLeft: 18, color: 'var(--text-dim)', fontSize: 'var(--text-sm)' }}>
            {stats.recentActivity.map((ev, idx) => (
              <li key={idx} style={{ marginBottom: 6 }}>
                {typeof ev === 'string' ? (
                  ev
                ) : (
                  <>
                    <span>{ev.message}</span>
                    {ev.createdAt && (
                      <span style={{ color: 'var(--text-muted)', marginLeft: 8 }}>
                        ({new Date(ev.createdAt).toLocaleTimeString()})
                      </span>
                    )}
                  </>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
