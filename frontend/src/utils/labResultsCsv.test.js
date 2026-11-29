import { describe, expect, it } from 'vitest';
import { labResultsToCsv } from './labResultsCsv';

describe('labResultsToCsv', () => {
  it('emits header and all benchmark variants with metadata', () => {
    const csv = labResultsToCsv([{ title: 'Collections', capturedAt: '2026-11-28T12:00:00Z', result: { experiment: 'collections', n: 100, runs: 5, jvm: { version: '17', heapMaxMb: 512 }, rows: [{ variant: 'ArrayList', meanMs: 1.2 }] } }]);
    expect(csv).toContain('experiment,variant,meanMs');
    expect(csv).toContain('Collections,ArrayList,1.2');
    expect(csv).toContain('17,512,100,5,2026-11-28T12:00:00Z');
  });
  it('quotes cells containing commas, quotes, or line breaks', () => {
    const csv = labResultsToCsv([{ title: 'Lab', result: { rows: [{ variant: 'a, "b"', extra: 'line1\nline2' }] } }]);
    expect(csv).toContain('"a, ""b"""');
    expect(csv).toContain('"line1\nline2"');
  });
  it('returns a header when no results are available', () => {
    expect(labResultsToCsv([]).split('\r\n')).toHaveLength(1);
  });
});
