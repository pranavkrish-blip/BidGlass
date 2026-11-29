const CSV_COLUMNS = ['experiment', 'variant', 'meanMs', 'stdDevMs', 'minMs', 'maxMs', 'extra', 'jvmVersion', 'heapMaxMb', 'sampleSize', 'runs', 'capturedAt'];

function escapeCsv(value) {
  const text = value == null ? '' : String(value);
  return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
}

export function labResultsToCsv(results) {
  const rows = (results || []).flatMap((entry) => (entry.result?.rows || []).map((row) => ({
    experiment: entry.title || entry.result.experiment || entry.id,
    ...row,
    jvmVersion: entry.result.jvm?.version,
    heapMaxMb: entry.result.jvm?.heapMaxMb,
    sampleSize: entry.result.n,
    runs: entry.result.runs,
    capturedAt: entry.capturedAt,
  })));
  return [CSV_COLUMNS.join(','), ...rows.map((row) => CSV_COLUMNS.map((column) => escapeCsv(row[column])).join(','))].join('\r\n');
}
