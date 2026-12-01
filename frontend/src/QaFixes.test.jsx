import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom/vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { api, ApiError, formatRupeesInText } from './api/client';
import { AuthProvider } from './auth/AuthContext';
import { ToastProvider } from './hooks/useToast';
import { NotificationProvider } from './notifications/NotificationContext';
import NotificationBell from './components/NotificationBell';
import Notifications from './pages/Notifications';
import AuctionSearch from './components/AuctionSearch';
import Navbar from './components/Navbar';
import Home from './pages/Home';
import Leaderboard from './pages/Leaderboard';
import AdminLayout from './pages/admin/AdminLayout';
import { openAuctionFromNotification } from './notifications/openAuctionFromNotification';
import {
  readRecentlyViewedIds,
  recordRecentlyViewed,
  removeRecentlyViewedIds,
} from './utils/recentlyViewed';

vi.mock('./api/client', async (load) => {
  const actual = await load();
  return {
    ...actual,
    api: {
      ...actual.api,
      get: vi.fn(),
      post: vi.fn(),
      put: vi.fn(),
      del: vi.fn(),
    },
  };
});

class MockEventSource {
  constructor() {
    this.listeners = {};
  }
  addEventListener(type, fn) {
    this.listeners[type] = fn;
  }
  close() {}
}

describe('BidGlass QA fixes regression tests', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    globalThis.EventSource = MockEventSource;
  });

  it('QA-04: synchronizes unread badge across Notifications page and NotificationBell and closes dropdown on navigation', async () => {
    const sampleNotifications = [
      { id: 10, type: 'OUTBID', message: 'You were outbid on Watch. Current price: ₹5000.00', auctionId: 4, read: false, createdAt: '2026-12-01T00:00:00Z' },
      { id: 11, type: 'WON', message: 'Congratulations! You won Lamp for ₹2500.00', auctionId: 5, read: false, createdAt: '2026-12-01T00:01:00Z' },
    ];

    api.get.mockImplementation((path) => {
      if (path === '/api/auth/me') {
        return Promise.resolve({ id: 7, name: 'Bidder One', email: 'b1@test.local', role: 'USER' });
      }
      if (path.startsWith('/api/me/notifications')) {
        return Promise.resolve({ content: sampleNotifications, unreadCount: 2, totalElements: 2, totalPages: 1 });
      }
      return Promise.resolve([]);
    });
    api.post.mockResolvedValue({});

    render(
      <AuthProvider>
        <ToastProvider>
          <NotificationProvider>
            <MemoryRouter initialEntries={['/notifications']}>
              <NotificationBell />
              <Routes>
                <Route path="/notifications" element={<Notifications />} />
                <Route path="/auctions/:id" element={<div>Auction page</div>} />
              </Routes>
            </MemoryRouter>
          </NotificationProvider>
        </ToastProvider>
      </AuthProvider>
    );

    expect(await screen.findByLabelText('Notifications (2 unread)')).toBeInTheDocument();
    expect(await screen.findByText(/₹5,000\.00/)).toBeInTheDocument();

    const bellBtn = screen.getByLabelText('Notifications (2 unread)');
    fireEvent.click(bellBtn);
    expect(screen.getByText('Sound: Off')).toBeInTheDocument();

    const markReadBtns = await screen.findAllByRole('button', { name: 'Mark read' });
    fireEvent.click(markReadBtns[0]);
    expect(await screen.findByLabelText('Notifications (1 unread)')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Mark all as read' }));
    expect(await screen.findByLabelText('Notifications (0 unread)')).toBeInTheDocument();

    // Re-open bell if closed, or ensure open before navigating to an auction link
    const zeroBellBtn = screen.getByLabelText('Notifications (0 unread)');
    if (zeroBellBtn.getAttribute('aria-expanded') !== 'true') {
      fireEvent.click(zeroBellBtn);
    }
    expect(screen.getByText('Sound: Off')).toBeInTheDocument();
    fireEvent.click(screen.getAllByRole('link', { name: 'View auction' })[0]);
    expect(await screen.findByText('Auction page')).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByText('Sound: Off')).not.toBeInTheDocument();
    });
  });

  it('QA-05: uses single clear button in AuctionSearch and renders Clear filters action on Home empty results', async () => {
    const setQuery = vi.fn();
    const setPage = vi.fn();
    const setSuggestionsOpen = vi.fn();

    const { rerender } = render(
      <MemoryRouter>
        <AuctionSearch
          auctions={[]}
          query="keyboard"
          setQuery={setQuery}
          setPage={setPage}
          suggestionsOpen={false}
          setSuggestionsOpen={setSuggestionsOpen}
        />
      </MemoryRouter>
    );

    const searchInput = screen.getByRole('searchbox', { name: 'Search auctions' });
    expect(searchInput).toHaveAttribute('type', 'text');
    const clearButtons = screen.getAllByRole('button', { name: 'Clear search' });
    expect(clearButtons).toHaveLength(1);
    fireEvent.click(clearButtons[0]);
    expect(setQuery).toHaveBeenCalledWith('');
    expect(setPage).toHaveBeenCalledWith(0);

    // Home shows Clear filters when search returns no matches
    api.get.mockImplementation((path) => {
      if (path === '/api/auth/me') return Promise.reject(new ApiError(401, 'UNAUTHENTICATED', 'Please log in'));
      if (path.startsWith('/api/auctions')) return Promise.resolve({ content: [], number: 0, totalPages: 0 });
      if (path === '/api/activity/recent') return Promise.resolve([]);
      return Promise.resolve([]);
    });

    rerender(
      <AuthProvider>
        <ToastProvider>
          <NotificationProvider>
            <MemoryRouter>
              <Home />
            </MemoryRouter>
          </NotificationProvider>
        </ToastProvider>
      </AuthProvider>
    );

    const homeSearch = await screen.findByRole('searchbox', { name: 'Search auctions' });
    fireEvent.change(homeSearch, { target: { value: 'zzzznonexistent' } });

    const clearFiltersBtn = await screen.findByRole('button', { name: 'Clear filters' });
    expect(clearFiltersBtn).toBeInTheDocument();
    fireEvent.click(clearFiltersBtn);
    await waitFor(() => {
      expect(homeSearch).toHaveValue('');
    });
  });

  it('QA-06: cleans malformed recentlyViewed storage and prunes 404 auction IDs without wiping valid/500 entries', async () => {
    localStorage.setItem('bidglass.recentlyViewed', '{invalid-json');
    expect(readRecentlyViewedIds()).toEqual([]);
    expect(localStorage.getItem('bidglass.recentlyViewed')).toBeNull();

    localStorage.setItem('bidglass.recentlyViewed', JSON.stringify([0, -2, 'abc', 12, 12, '19']));
    expect(readRecentlyViewedIds()).toEqual([12, 19]);

    recordRecentlyViewed(25);
    expect(readRecentlyViewedIds()).toEqual([25, 12, 19]);

    api.get.mockImplementation((path) => {
      if (path === '/api/auth/me') return Promise.reject(new ApiError(401, 'UNAUTHENTICATED', 'Nope'));
      if (path === '/api/auctions/25') return Promise.reject(new ApiError(404, 'NOT_FOUND', 'Auction not found.'));
      if (path === '/api/auctions/12') return Promise.resolve({ id: 12, title: 'Saved Lot', category: 'Gadgets', type: 'ENGLISH', status: 'LIVE', currentPrice: 2000, bidCount: 1, endTime: new Date(Date.now() + 3600000).toISOString() });
      if (path === '/api/auctions/19') return Promise.reject(new ApiError(500, 'INTERNAL', 'Temporary error'));
      if (path.startsWith('/api/auctions?')) return Promise.resolve({ content: [], number: 0, totalPages: 0 });
      if (path === '/api/activity/recent') return Promise.resolve([]);
      return Promise.resolve([]);
    });

    render(
      <AuthProvider>
        <ToastProvider>
          <NotificationProvider>
            <MemoryRouter>
              <Home />
            </MemoryRouter>
          </NotificationProvider>
        </ToastProvider>
      </AuthProvider>
    );

    await waitFor(() => {
      expect(readRecentlyViewedIds()).toEqual([12, 19]);
    });
    removeRecentlyViewedIds([19]);
    expect(readRecentlyViewedIds()).toEqual([12]);
  });

  it('QA-07: highlights only Add item and not Manage auctions on /admin/auctions/new', () => {
    render(
      <MemoryRouter initialEntries={['/admin/auctions/new']}>
        <Routes>
          <Route path="/admin" element={<AdminLayout />}>
            <Route path="auctions" element={<div>Manage</div>} />
            <Route path="auctions/new" element={<div>Add form</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    const manageLink = screen.getByRole('link', { name: 'Manage auctions' });
    const addLink = screen.getByRole('link', { name: 'Add item' });
    expect(manageLink).not.toHaveClass('admin-nav__link--active');
    expect(manageLink).not.toHaveAttribute('aria-current', 'page');
    expect(addLink).toHaveClass('admin-nav__link--active');
    expect(addLink).toHaveAttribute('aria-current', 'page');
  });

  it('QA-08: renders non-duplicated role-specific mobile navigation including Watchlist and Leaderboard', async () => {
    api.get.mockRejectedValue(new ApiError(401, 'UNAUTHENTICATED', 'Anon'));
    const { unmount } = render(
      <AuthProvider>
        <ToastProvider>
          <NotificationProvider>
            <MemoryRouter initialEntries={['/']}>
              <Navbar />
            </MemoryRouter>
          </NotificationProvider>
        </ToastProvider>
      </AuthProvider>
    );

    const guestMobileNav = await screen.findByRole('navigation', { name: 'Mobile navigation' });
    const guestLinks = within(guestMobileNav).getAllByRole('link').map((el) => el.getAttribute('href'));
    expect(guestLinks).toEqual(['/', '/watchlist', '/leaderboard']);
    unmount();

    api.get.mockImplementation((path) => {
      if (path === '/api/auth/me') return Promise.resolve({ id: 2, name: 'Bidder Two', email: 'b2@test.local', role: 'USER' });
      return Promise.resolve({ content: [], unreadCount: 0 });
    });

    const userRender = render(
      <AuthProvider>
        <ToastProvider>
          <NotificationProvider>
            <MemoryRouter initialEntries={['/']}>
              <Navbar />
            </MemoryRouter>
          </NotificationProvider>
        </ToastProvider>
      </AuthProvider>
    );

    const userMobileNav = await screen.findByRole('navigation', { name: 'Mobile navigation' });
    await waitFor(() => {
      const links = within(userMobileNav).getAllByRole('link').map((el) => el.getAttribute('href'));
      expect(links).toEqual(['/', '/watchlist', '/leaderboard', '/my-bids']);
    });
    userRender.unmount();

    api.get.mockResolvedValue({ id: 1, name: 'Admin', email: 'admin@test.local', role: 'ADMIN' });
    render(
      <AuthProvider>
        <ToastProvider>
          <NotificationProvider>
            <MemoryRouter initialEntries={['/']}>
              <Navbar />
            </MemoryRouter>
          </NotificationProvider>
        </ToastProvider>
      </AuthProvider>
    );

    const adminMobileNav = await screen.findByRole('navigation', { name: 'Mobile navigation' });
    await waitFor(() => {
      const links = within(adminMobileNav).getAllByRole('link').map((el) => el.getAttribute('href'));
      expect(links).toEqual(['/', '/watchlist', '/leaderboard', '/admin']);
    });
  });

  it('QA-10: keeps deleted-auction notification history and reports the unavailable target instead of navigating to a dead page', async () => {
    api.get.mockRejectedValue(new ApiError(404, 'NOT_FOUND', 'Auction not found.'));
    const navigate = vi.fn();
    const addToast = vi.fn();

    const opened = await openAuctionFromNotification(404, navigate, addToast);

    expect(opened).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
    expect(addToast).toHaveBeenCalledWith(
      'This auction is no longer available. The notification remains in your history.',
      'info'
    );
  });

  it('QA-11: opens an auction link from a notification when the auction still exists', async () => {
    api.get.mockResolvedValue({ id: 42, title: 'Available lot' });
    const navigate = vi.fn();
    const addToast = vi.fn();

    const opened = await openAuctionFromNotification(42, navigate, addToast);

    expect(opened).toBe(true);
    expect(navigate).toHaveBeenCalledWith('/auctions/42');
    expect(addToast).not.toHaveBeenCalled();
  });

  it('QA-09: fixes Leaderboard singular/plural bids wording and normalizes Indian rupee amounts inside backend strings', async () => {
    expect(formatRupeesInText('You were outbid on Watch. Current price: ₹5000.00')).toBe(
      'You were outbid on Watch. Current price: ₹5,000.00'
    );
    expect(formatRupeesInText('Bidder T. bid ₹125000.00 on Camera.')).toBe(
      'Bidder T. bid ₹1,25,000.00 on Camera.'
    );
    expect(formatRupeesInText('Already formatted ₹5,000.00.')).toBe('Already formatted ₹5,000.00.');

    api.get.mockResolvedValueOnce([
      { userId: 1, name: 'Solo B.', auctionsWon: 1, totalSpent: 5000, totalBids: 1 },
      { userId: 2, name: 'Multi B.', auctionsWon: 0, totalSpent: 0, totalBids: 2 },
    ]);

    render(
      <MemoryRouter>
        <Leaderboard />
      </MemoryRouter>
    );

    expect(await screen.findByText('₹5,000.00 spent · 1 bid')).toBeInTheDocument();
    expect(screen.getByText('₹0.00 spent · 2 bids')).toBeInTheDocument();
  });
});
