import React, { useState } from 'react';
import { api } from '../../api/client';
import { useToast } from '../../hooks/useToast';

export default function ImportItems() {
  const { addToast } = useToast();
  const [file, setFile] = useState(null);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setResult(null);
    if (!file) {
      setError('Choose a .csv file first.');
      return;
    }

    const fd = new FormData();
    fd.append('file', file);
    setBusy(true);
    try {
      const data = await api.post('/api/admin/auctions/import', fd);
      setResult(data);
      addToast(`Imported ${data.importedCount} items.`, 'success');
    } catch (err) {
      setError(err.message || 'Import failed.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Import items from CSV</h1>
          <p className="page-header__sub">
            Upload a CSV up to 2 MB using columns: title, category, type, startPrice, minIncrement, startsInMinutes, endsInMinutes, imageUrl, description.
          </p>
        </div>
      </div>

      <form onSubmit={handleSubmit} className="glass" style={{ padding: 24, display: 'flex', flexDirection: 'column', gap: 16, maxWidth: 640 }}>
        <div className="form-field">
          <label htmlFor="csv-file" className="form-field__label form-field__label--required">
            CSV file
          </label>
          <input
            id="csv-file"
            type="file"
            accept=".csv,text/csv"
            className="form-field__input"
            onChange={(e) => setFile(e.target.files?.[0] || null)}
          />
          {error && <span className="form-field__error" role="alert">{error}</span>}
        </div>

        <div>
          <button type="submit" className="btn btn--primary" disabled={busy}>
            {busy ? 'Importing…' : 'Import CSV'}
          </button>
        </div>

        {result && (
          <div style={{ padding: 12, borderRadius: 'var(--radius-sm)', background: 'var(--peach-soft)', color: 'var(--black)' }}>
            Imported {result.importedCount} auction items successfully.
          </div>
        )}
      </form>
    </div>
  );
}
