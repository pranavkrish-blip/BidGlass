import React, { useEffect, useState } from 'react';
import { api } from '../../api/client';
import { useToast } from '../../hooks/useToast';

export default function Diagnostics() {
  const { addToast } = useToast();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  const load = async (triggerGc = false) => {
    setLoading(true);
    try {
      const res = await api.get(`/api/admin/diagnostics?gc=${triggerGc}`);
      setData(res);
      if (triggerGc) addToast('System.gc() hint sent to JVM.', 'info');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load(false);
  }, []);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">JVM diagnostics</h1>
          <p className="page-header__sub">Live Runtime heap metrics, GC MXBeans, and active thread counts.</p>
        </div>
        <div style={{ display: 'flex', gap: 10 }}>
          <button type="button" className="btn btn--secondary" onClick={() => load(false)}>
            Refresh
          </button>
          <button type="button" className="btn btn--primary" onClick={() => load(true)}>
            Suggest System.gc()
          </button>
        </div>
      </div>

      {loading && !data ? (
        <div className="skeleton" style={{ height: 220 }} />
      ) : (
        <>
          <div className="stats-grid">
            <div className="glass stat-card">
              <div className="stat-card__label">Heap used</div>
              <div className="stat-card__value tabular-nums">{data?.heapUsedMb} MB</div>
            </div>
            <div className="glass stat-card">
              <div className="stat-card__label">Heap total / max</div>
              <div className="stat-card__value tabular-nums">{data?.heapTotalMb} / {data?.heapMaxMb} MB</div>
            </div>
            <div className="glass stat-card">
              <div className="stat-card__label">Active threads</div>
              <div className="stat-card__value tabular-nums">{data?.activeThreads}</div>
            </div>
            <div className="glass stat-card">
              <div className="stat-card__label">Java version</div>
              <div className="stat-card__value tabular-nums">{data?.javaVersion}</div>
            </div>
          </div>

          <div className="glass" style={{ padding: 20 }}>
            <h2 style={{ fontSize: 'var(--text-lg)', marginBottom: 8 }}>Garbage Collectors</h2>
            <p style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', marginBottom: 14 }}>
              {data?.gcNote}
            </p>
            <table className="glass-table">
              <thead>
                <tr>
                  <th>Collector</th>
                  <th>Collections</th>
                  <th>Total GC time (ms)</th>
                </tr>
              </thead>
              <tbody>
                {data?.collectors?.map((c, idx) => (
                  <tr key={idx}>
                    <td>{c.name}</td>
                    <td className="tabular-nums">{c.collectionCount}</td>
                    <td className="tabular-nums">{c.collectionTimeMs}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </div>
  );
}
