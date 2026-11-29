import React, { useState } from 'react';
import { api } from '../../api/client';
import { useToast } from '../../hooks/useToast';
import { labResultsToCsv } from '../../utils/labResultsCsv';

const EXPERIMENTS = [
  { id: 'collections', title: 'Collections benchmark', desc: 'ArrayList vs LinkedList, HashSet vs TreeSet, HashMap vs TreeMap', endpoint: '/api/admin/lab/collections?n=20000' },
  { id: 'strings', title: 'String vs StringBuilder & CSV split', desc: 'Loop concatenation vs StringBuilder, split vs StringTokenizer vs manual scan', endpoint: '/api/admin/lab/strings?n=5000' },
  { id: 'io', title: 'BufferedInputStream vs FileInputStream', desc: 'Unbuffered byte-by-byte I/O vs 1 KB, 8 KB, 64 KB buffers', endpoint: '/api/admin/lab/io?bytes=131072' },
  { id: 'memory', title: 'Primitive int[] vs Integer[] heap', desc: 'Memory footprint and autoboxing overhead', endpoint: '/api/admin/lab/memory?n=200000' },
  { id: 'race', title: 'Race condition demo', desc: 'Unsafe unsynchronized counter vs synchronized counter', endpoint: '/api/admin/lab/race?threads=16&increments=10000' },
  { id: 'simulate', title: 'Concurrent bot bid simulator', desc: 'MIN / NORM / MAX priority threads joining on one auction', endpoint: '/api/admin/lab/simulate?bots=12' },
];

export default function BenchmarkLab() {
  const { addToast } = useToast();
  const [runningId, setRunningId] = useState(null);
  const [results, setResults] = useState({});
  const [activeId, setActiveId] = useState(null);
  const result = activeId ? results[activeId]?.result : null;

  const runExperiment = async (exp) => {
    setRunningId(exp.id);
    try {
      const data = await api.post(exp.endpoint);
      const entry = { id: exp.id, title: exp.title, capturedAt: new Date().toISOString(), result: data };
      setResults((current) => ({ ...current, [exp.id]: entry }));
      setActiveId(exp.id);
      addToast(`${exp.title} completed.`, 'success');
    } catch (err) {
      addToast(err.message || 'Experiment failed.', 'error');
    } finally {
      setRunningId(null);
    }
  };

  const downloadResults = () => {
    const csv = labResultsToCsv(Object.values(results));
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'bidglass-benchmark-results.csv';
    link.click();
    URL.revokeObjectURL(url);
  };

  const maxMean = result?.rows?.reduce((m, r) => Math.max(m, r.meanMs || 0), 0) || 1;

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Benchmark lab</h1>
          <p className="page-header__sub">
            Run Core Java performance &amp; concurrency experiments. Results depend on hardware and JIT warm-up.
          </p>
        </div>
        <button type="button" className="btn btn--secondary btn--sm" disabled={!Object.keys(results).length} onClick={downloadResults}>
          Export results CSV ({Object.keys(results).length})
        </button>
      </div>

      <div className="stats-grid">
        {EXPERIMENTS.map((exp) => (
          <div key={exp.id} className="glass" style={{ padding: 18, display: 'flex', flexDirection: 'column', gap: 10 }}>
            <h2 style={{ fontSize: 'var(--text-base)' }}>{exp.title}</h2>
            <p style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)', flex: 1 }}>{exp.desc}</p>
            <button
              type="button"
              className="btn btn--primary btn--sm"
              disabled={Boolean(runningId)}
              onClick={() => runExperiment(exp)}
            >
              {runningId === exp.id ? 'Running…' : results[exp.id] ? 'Run again' : 'Run experiment'}
            </button>
          </div>
        ))}
      </div>

      {result && (
        <div className="glass" style={{ padding: 24 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: 8, marginBottom: 16 }}>
            <h2 style={{ fontSize: 'var(--text-lg)' }}>
              Experiment: {result.experiment} (n={result.n?.toLocaleString()}, runs={result.runs})
            </h2>
            <span style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>
              JVM {result.jvm?.version} · Max heap {result.jvm?.heapMaxMb} MB
            </span>
          </div>

          <div className="table-scroll">
            <table className="glass-table">
              <thead>
                <tr>
                  <th>Variant</th>
                  <th>Mean (ms)</th>
                  <th>StdDev (ms)</th>
                  <th>Min / Max (ms)</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {result.rows?.map((r, i) => (
                  <tr key={i}>
                    <td style={{ fontWeight: 600 }}>{r.variant}</td>
                    <td className="tabular-nums">{r.meanMs}</td>
                    <td className="tabular-nums">{r.stdDevMs}</td>
                    <td className="tabular-nums">{r.minMs} / {r.maxMs}</td>
                    <td style={{ color: 'var(--text-dim)', fontSize: 'var(--text-xs)' }}>{r.extra}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="lab-chart" aria-label="Timing bar chart">
            {result.rows?.map((r, i) => {
              const pct = maxMean > 0 ? Math.max(4, Math.round((r.meanMs / maxMean) * 100)) : 4;
              return (
                <div key={i} className="lab-bar-row">
                  <span style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>{r.variant}</span>
                  <div className="lab-bar-track">
                    <div className="lab-bar-fill" style={{ width: `${pct}%` }} />
                  </div>
                  <span className="tabular-nums" style={{ textAlign: 'right', fontSize: 'var(--text-xs)' }}>
                    {r.meanMs} ms
                  </span>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
