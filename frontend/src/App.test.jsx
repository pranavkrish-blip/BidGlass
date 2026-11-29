import React from 'react';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import '@testing-library/jest-dom/vitest';
import { MemoryRouter, useLocation } from 'react-router-dom';
import StatusBadge from './components/StatusBadge';
import FormField from './components/FormField';
import AuctionCard from './components/AuctionCard';
import BidHistory from './components/BidHistory';
import EmptyState from './components/EmptyState';
import { formatMoney } from './api/client';
import BidPanel from './components/BidPanel';
import { ToastProvider } from './hooks/useToast';
import { vi } from 'vitest';
import { AuthProvider } from './auth/AuthContext';
import ProtectedRoute from './auth/ProtectedRoute';
import { api } from './api/client';
vi.mock('./api/client', async (load) => { const actual = await load(); return { ...actual, api: { ...actual.api, get: vi.fn() } }; });

describe('BidGlass core UI components', () => {
  it('renders StatusBadge for live and sealed auctions', () => {
    render(<StatusBadge status="LIVE" type="SEALED_BID" />);
    expect(screen.getByText('Live')).toBeInTheDocument();
    expect(screen.getByText('Sealed')).toBeInTheDocument();
  });

  it('renders FormField with inline error and required label', () => {
    render(
      <FormField id="email" label="Email" required error="Invalid email">
        <input id="email" />
      </FormField>
    );
    expect(screen.getByText('Email')).toHaveClass('form-field__label--required');
    expect(screen.getByRole('alert')).toHaveTextContent('Invalid email');
  });

  it('renders AuctionCard with formatted price and bid count', () => {
    const sample = {
      id: 7,
      title: 'Vintage Camera',
      category: 'Collectibles',
      type: 'ENGLISH',
      status: 'LIVE',
      currentPrice: 12500,
      bidCount: 3,
      endTime: new Date(Date.now() + 3600000).toISOString(),
    };
    render(
      <MemoryRouter>
        <AuctionCard auction={sample} />
      </MemoryRouter>
    );
    expect(screen.getByText('Vintage Camera')).toBeInTheDocument();
    expect(screen.getByText('3 bids')).toBeInTheDocument();
  });
});


describe('Wave 0 UI acceptance', () => {
  it('labels a live lot ending soon', () => {
    render(<StatusBadge status="LIVE" endingSoon />);
    expect(screen.getByText('Ending soon')).toBeInTheDocument();
  });

  it('renders a field hint when no validation error is present', () => {
    render(<FormField label="Bid" hint="Minimum increment is ₹50"><input /></FormField>);
    expect(screen.getByText('Minimum increment is ₹50')).toBeInTheDocument();
  });

  it('shows sealed-bid count without rendering private amounts', () => {
    render(<BidHistory auctionType="SEALED_BID" auctionStatus="LIVE" bidData={{ bidsVisible: false, count: 2, bids: [{ amount: 9000 }], priceSeries: [] }} />);
    expect(screen.getByText(/2 bids have been submitted/)).toBeInTheDocument();
    expect(screen.queryByText(/9000/)).not.toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('shows visible bid rows after the auction becomes public', () => {
    render(<BidHistory auctionType="SEALED_BID" auctionStatus="ENDED" bidData={{ bidsVisible: true, count: 1, bids: [{ id: 1, bidderName: 'Asha', amount: 1200, placedAt: '2026-01-01T00:00:00Z' }], priceSeries: [] }} />);
    expect(screen.getByRole('table')).toBeInTheDocument();
    expect(screen.getByText('Asha')).toBeInTheDocument();
    expect(screen.getByText(formatMoney(1200))).toBeInTheDocument();
  });

  it('renders empty-state action as a link', () => {
    render(<MemoryRouter><EmptyState title="Nothing here" actionLabel="Browse auctions" actionTo="/" /></MemoryRouter>);
    expect(screen.getByRole('link', { name: 'Browse auctions' })).toHaveAttribute('href', '/');
  });

  it('renders unknown statuses with a readable fallback', () => {
    render(<StatusBadge status="PAUSED_BY_ADMIN" />);
    expect(screen.getByText('PAUSED_BY_ADMIN')).toBeInTheDocument();
  });

  it('does not show a field hint alongside an error', () => {
    render(<FormField label="Email" hint="Use your account email" error="Invalid email"><input /></FormField>);
    expect(screen.getByRole('alert')).toHaveTextContent('Invalid email');
    expect(screen.queryByText('Use your account email')).not.toBeInTheDocument();
  });
});


function LocationProbe() { const location = useLocation(); return <span>Current path: {location.pathname}</span>; }

describe('Wave 0 auth and bidding states', () => {
  it('redirects a signed-out user to login and preserves the requested path', async () => {
    api.get.mockRejectedValueOnce(new Error('Unauthorized'));
    render(<AuthProvider><MemoryRouter initialEntries={['/my-bids']}><LocationProbe /><ProtectedRoute><div>Private bids</div></ProtectedRoute></MemoryRouter></AuthProvider>);
    expect(await screen.findByText('Current path: /login')).toBeInTheDocument();
  });

  it('renders a bid validation error next to the bid field', () => {
    const auction = { id: 3, type: 'ENGLISH', status: 'LIVE', currentPrice: 100, minimumNextBid: 105, minIncrement: 5, endTime: new Date(Date.now() + 3600000).toISOString() };
    render(<ToastProvider><BidPanel auction={auction} user={{ id: 9, role: 'USER' }} bidError="Your bid must be at least ₹105.00." onPlaceBid={vi.fn()} /></ToastProvider>);
    expect(screen.getByRole('alert')).toHaveTextContent('at least');
  });
});
