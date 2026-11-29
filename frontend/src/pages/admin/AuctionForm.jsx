import React, { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { api, formatMoney, CURRENCY } from '../../api/client';
import { useToast } from '../../hooks/useToast';
import FormField from '../../components/FormField';
import StatusBadge from '../../components/StatusBadge';
import AuctionPhoto from '../../components/AuctionPhoto';

const CATEGORIES = ['Electronics', 'Gadgets', 'Collectibles', 'Art', 'Books', 'Fashion', 'Home'];

function toLocalInput(iso) {
  const d = iso ? new Date(iso) : new Date();
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export default function AuctionForm() {
  const { id } = useParams();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const { addToast } = useToast();

  const [form, setForm] = useState({
    title: '',
    category: 'Gadgets',
    type: 'ENGLISH',
    startPrice: '1000',
    minIncrement: '100',
    startTime: toLocalInput(new Date(Date.now() - 60000).toISOString()),
    endTime: toLocalInput(new Date(Date.now() + 30 * 24 * 3600000).toISOString()),
    imageUrl: '',
    description: '',
  });
  const [errors, setErrors] = useState({});
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!isEdit) return;
    api.get(`/api/auctions/${id}`).then((a) => {
      setForm({
        title: a.title || '',
        category: a.category || 'Gadgets',
        type: a.type || 'ENGLISH',
        startPrice: String(a.startPrice ?? ''),
        minIncrement: String(a.minIncrement ?? ''),
        startTime: toLocalInput(a.startTime),
        endTime: toLocalInput(a.endTime),
        imageUrl: a.imageUrl || '',
        description: a.description || '',
      });
    });
  }, [id, isEdit]);

  const setField = (k, v) => setForm((prev) => ({ ...prev, [k]: v }));

  const validate = () => {
    const next = {};
    if (!form.title.trim()) next.title = 'Title is required.';
    if (!form.description.trim()) next.description = 'Description is required.';
    if (!form.startPrice || Number(form.startPrice) <= 0) next.startPrice = 'Start price must be greater than 0.';
    if (!form.minIncrement || Number(form.minIncrement) <= 0) next.minIncrement = 'Minimum increment must be positive.';
    if (new Date(form.endTime) <= new Date(form.startTime)) next.endTime = 'End time must be after start time.';
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!validate()) return;
    setBusy(true);

    const payload = {
      title: form.title.trim(),
      category: form.category,
      type: form.type,
      startPrice: Number(form.startPrice),
      minIncrement: Number(form.minIncrement),
      startTime: new Date(form.startTime).toISOString(),
      endTime: new Date(form.endTime).toISOString(),
      imageUrl: form.imageUrl.trim(),
      description: form.description.trim(),
    };

    try {
      if (isEdit) {
        await api.put(`/api/admin/auctions/${id}`, payload);
      } else {
        await api.post('/api/admin/auctions', payload);
      }
      addToast('Item saved.', 'success');
      navigate('/admin/auctions');
    } catch (err) {
      addToast(err.message || 'Could not save item.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <h1 className="page-header__title">{isEdit ? 'Edit item' : 'Add item'}</h1>
      </div>

      <div className="admin-form-layout">
        <form onSubmit={handleSubmit} noValidate className="glass" style={{ padding: 24, display: 'flex', flexDirection: 'column', gap: 16 }}>
          <FormField id="f-title" label="Title" required error={errors.title}>
            <input
              id="f-title"
              type="text"
              required
              aria-required="true"
              className={`form-field__input${errors.title ? ' form-field__input--error' : ''}`}
              value={form.title}
              onChange={(e) => setField('title', e.target.value)}
            />
          </FormField>

          <div className="form-grid-2">
            <FormField id="f-cat" label="Category" required>
              <select
                id="f-cat"
                className="form-field__input"
                value={form.category}
                onChange={(e) => setField('category', e.target.value)}
              >
                {CATEGORIES.map((c) => (
                  <option key={c} value={c}>{c}</option>
                ))}
              </select>
            </FormField>

            <FormField id="f-type" label="Auction type" required>
              <select
                id="f-type"
                className="form-field__input"
                value={form.type}
                disabled={isEdit}
                onChange={(e) => setField('type', e.target.value)}
              >
                <option value="ENGLISH">English (open ascending)</option>
                <option value="SEALED_BID">Sealed bid</option>
              </select>
            </FormField>
          </div>

          <div className="form-grid-2">
            <FormField id="f-start-price" label={`Start price (${CURRENCY})`} required error={errors.startPrice}>
              <input
                id="f-start-price"
                type="number"
                step="0.01"
                required
                aria-required="true"
                className={`form-field__input tabular-nums${errors.startPrice ? ' form-field__input--error' : ''}`}
                value={form.startPrice}
                onChange={(e) => setField('startPrice', e.target.value)}
              />
            </FormField>

            <FormField id="f-inc" label={`Min increment (${CURRENCY})`} required error={errors.minIncrement}>
              <input
                id="f-inc"
                type="number"
                step="0.01"
                required
                aria-required="true"
                className={`form-field__input tabular-nums${errors.minIncrement ? ' form-field__input--error' : ''}`}
                value={form.minIncrement}
                onChange={(e) => setField('minIncrement', e.target.value)}
              />
            </FormField>
          </div>

          <div className="form-grid-2">
            <FormField id="f-start-time" label="Start time" required>
              <input
                id="f-start-time"
                type="datetime-local"
                required
                aria-required="true"
                className="form-field__input"
                value={form.startTime}
                onChange={(e) => setField('startTime', e.target.value)}
              />
            </FormField>

            <FormField id="f-end-time" label="End time" required error={errors.endTime}>
              <input
                id="f-end-time"
                type="datetime-local"
                required
                aria-required="true"
                className={`form-field__input${errors.endTime ? ' form-field__input--error' : ''}`}
                value={form.endTime}
                onChange={(e) => setField('endTime', e.target.value)}
              />
            </FormField>
          </div>

          <FormField id="f-img" label="Image URL" hint="Paste a direct image link, or leave blank for a title-matched placeholder">
            <input
              id="f-img"
              type="url"
              className="form-field__input"
              placeholder="https://…/your-item-photo.jpg"
              value={form.imageUrl}
              onChange={(e) => setField('imageUrl', e.target.value)}
            />
          </FormField>

          <FormField id="f-desc" label="Description" required error={errors.description}>
            <textarea
              id="f-desc"
              required
              aria-required="true"
              className={`form-field__input${errors.description ? ' form-field__input--error' : ''}`}
              value={form.description}
              onChange={(e) => setField('description', e.target.value)}
            />
          </FormField>

          <div style={{ display: 'flex', gap: 10, justifyContent: 'flex-end' }}>
            <button type="button" className="btn btn--secondary" onClick={() => navigate('/admin/auctions')}>
              Cancel
            </button>
            <button type="submit" className="btn btn--primary" disabled={busy}>
              {busy ? 'Saving…' : 'Save item'}
            </button>
          </div>
        </form>

        <div className="glass card">
          <div className="card__media">
            <AuctionPhoto auction={{ title: form.title || 'Preview item title', category: form.category }} src={form.imageUrl || undefined} />
          </div>
          <div className="card__body">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <span style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>{form.category}</span>
              <StatusBadge status="LIVE" type={form.type} />
            </div>
            <div className="card__title">{form.title || 'Preview item title'}</div>
            <div className="card__price">{formatMoney(form.startPrice || 0)}</div>
          </div>
        </div>
      </div>
    </div>
  );
}
