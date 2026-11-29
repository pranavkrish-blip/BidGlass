import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom/vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import Payment from './Payment';
import BidPanel from '../components/BidPanel';
import { ToastProvider } from '../hooks/useToast';
import { api } from '../api/client';

vi.mock('../api/client', async (load) => {
  const actual = await load();
  return {
    ...actual,
    api: {
      ...actual.api,
      get: vi.fn(),
      post: vi.fn(),
    },
  };
});

function renderPayment(auctionId = '42') {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[`/auctions/${auctionId}/payment`]}>
        <Routes>
          <Route path="/auctions/:id/payment" element={<Payment />} />
        </Routes>
      </MemoryRouter>
    </ToastProvider>
  );
}

describe('Payment page (WP-05)', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  it('renders the supplied UPI QR, exact amount, and records a buyer-reported payment', async () => {
    const now = Date.now();
    api.post
      .mockResolvedValueOnce({
        id: 1,
        auctionId: 42,
        auctionTitle: 'Vintage Seiko Watch',
        winnerUserId: 7,
        winnerName: 'Bidder One',
        amount: 15000,
        status: 'PENDING',
        deadline: new Date(now + 240_000).toISOString(),
        remainingSeconds: 240,
        reference: 'BG-PAY-42-ABCD1234',
        paidAt: null,
        createdAt: new Date(now).toISOString(),
        serverTime: new Date(now).toISOString(),
      })
      .mockResolvedValueOnce({
        id: 1,
        auctionId: 42,
        auctionTitle: 'Vintage Seiko Watch',
        winnerUserId: 7,
        winnerName: 'Bidder One',
        amount: 15000,
        status: 'PAID',
        deadline: new Date(now + 240_000).toISOString(),
        remainingSeconds: 0,
        reference: 'BG-PAY-42-ABCD1234',
        paidAt: new Date(now + 5_000).toISOString(),
        createdAt: new Date(now).toISOString(),
        serverTime: new Date(now + 5_000).toISOString(),
      });

    renderPayment('42');

    expect(await screen.findByText('Vintage Seiko Watch')).toBeInTheDocument();
    expect(screen.getByText('BG-PAY-42-ABCD1234')).toBeInTheDocument();
    expect(screen.getByAltText('UPI payment QR code for Pranav krishna')).toBeInTheDocument();
    expect(screen.getByText('Exact winning amount to pay')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Open UPI app · ₹15,000.00/ })).toHaveAttribute(
      'href',
      expect.stringContaining('am=15000.00')
    );
    expect(screen.getByRole('timer')).toHaveTextContent('04:00');

    const button = screen.getByRole('button', { name: 'I’ve paid ₹15,000.00' });
    fireEvent.click(button);

    await waitFor(() => {
      expect(api.post).toHaveBeenCalledWith('/api/auctions/42/payment/confirm');
    });
    expect(await screen.findByText('Payment reported')).toBeInTheDocument();
    expect(screen.getByText(/BidGlass cannot verify the UPI transfer/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'I’ve paid ₹15,000.00' })).not.toBeInTheDocument();
  });

  it('hides confirm button and shows expired alert when session is EXPIRED', async () => {
    const now = Date.now();
    api.post.mockResolvedValueOnce({
      id: 2,
      auctionId: 99,
      auctionTitle: 'Mechanical Keyboard',
      winnerUserId: 7,
      winnerName: 'Bidder One',
      amount: 8500,
      status: 'EXPIRED',
      deadline: new Date(now - 5_000).toISOString(),
      remainingSeconds: 0,
      reference: 'BG-PAY-99-EXP00001',
      paidAt: null,
      createdAt: new Date(now - 245_000).toISOString(),
      serverTime: new Date(now).toISOString(),
    });

    renderPayment('99');

    expect(await screen.findByText('Payment window expired')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /I’ve paid/ })).not.toBeInTheDocument();
  });

  it('shows Proceed to Payment button in BidPanel only for the winning bidder of an ENDED auction', () => {
    const endedAuction = {
      id: 12,
      type: 'ENGLISH',
      status: 'ENDED',
      startPrice: 1000,
      currentPrice: 2500,
      minimumNextBid: 2600,
      minIncrement: 100,
      bidCount: 4,
      winnerId: 7,
      winnerName: 'Bidder One',
      endTime: new Date(Date.now() - 60_000).toISOString(),
    };

    const { rerender } = render(
      <ToastProvider>
        <MemoryRouter>
          <BidPanel auction={endedAuction} user={{ id: 7, role: 'USER' }} />
        </MemoryRouter>
      </ToastProvider>
    );
    expect(screen.getByRole('link', { name: 'Proceed to Payment' })).toHaveAttribute('href', '/auctions/12/payment');

    rerender(
      <ToastProvider>
        <MemoryRouter>
          <BidPanel auction={endedAuction} user={{ id: 8, role: 'USER' }} />
        </MemoryRouter>
      </ToastProvider>
    );
    expect(screen.queryByRole('link', { name: 'Proceed to Payment' })).not.toBeInTheDocument();
  });
});
