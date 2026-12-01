import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import AuctionCard from '../components/AuctionCard';
import Skeleton from '../components/Skeleton';
import EmptyState from '../components/EmptyState';
import ActivityTicker from '../components/ActivityTicker';
import AuctionSearch from '../components/AuctionSearch';
import { readRecentlyViewedIds, removeRecentlyViewedIds } from '../utils/recentlyViewed';

const CATEGORIES = ['All', 'Electronics', 'Gadgets', 'Collectibles', 'Art', 'Books', 'Fashion', 'Home'];
const STATUS_TABS = [
  { key: 'LIVE', label: 'Live' },
  { key: 'ENDING_SOON', label: 'Ending soon' },
  { key: 'SCHEDULED', label: 'Upcoming' },
  { key: 'ENDED', label: 'Ended' },
];

const SORT_OPTIONS = [
  { value: 'ending', label: 'Ending soon' },
  { value: 'newest', label: 'Newest' },
  { value: 'price', label: 'Price: low to high' },
  { value: 'bids', label: 'Most bids' },
];

export default function Home() {
  const { user } = useAuth();
  const [status, setStatus] = useState('LIVE');
  const [category, setCategory] = useState('All');
  const [catalogCategories, setCatalogCategories] = useState([]);
  const [query, setQuery] = useState('');
  const [auctions, setAuctions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [sort, setSort] = useState('ending');
  const [suggestionsOpen, setSuggestionsOpen] = useState(false);
  const [endingSoon, setEndingSoon] = useState([]);
  const [recentAuctions, setRecentAuctions] = useState([]);
  const [paused, setPaused] = useState(false);
  const heroTrack = useRef(null);
  const categories = useMemo(() => {
    const standard = CATEGORIES.filter((item) => item !== 'All');
    const extra = catalogCategories.filter((item) => !standard.some((known) => known.toLowerCase() === item.toLowerCase()));
    return ['All', ...standard, ...extra.sort((a, b) => a.localeCompare(b))];
  }, [catalogCategories]);
  const hasSearchOrCategory = Boolean(query.trim()) || category !== 'All';
  const hasActiveFilters = status !== 'LIVE' || category !== 'All' || Boolean(query.trim()) || sort !== 'ending';

  useEffect(() => {
    let active = true;
    const load = async () => {
      setLoading(true);
      try {
        const params = new URLSearchParams({ status, sort, page: String(page), size: '12' });
        if (category !== 'All') params.set('category', category);
        if (query.trim()) params.set('q', query.trim());
        const result = await api.get(`/api/auctions?${params.toString()}`);
        if (active) {
          setAuctions((current) => result.number > 0
            ? [...current, ...(result.content || []).filter((item) => !current.some((existing) => existing.id === item.id))]
            : (result.content || []));
          setHasMore((result.number || 0) + 1 < (result.totalPages || 0));
        }
      } catch {
        if (active) setAuctions([]);
      } finally {
        if (active) setLoading(false);
      }
    };
    const debounce = setTimeout(load, 180);
    return () => {
      active = false;
      clearTimeout(debounce);
    };
  }, [status, category, query, sort, page]);

  useEffect(() => {
    let active = true;
    api.get('/api/auctions?status=ALL&sort=newest&page=0&size=100')
      .then((result) => {
        if (active) {
          const values = (result.content || []).map((item) => item.category?.trim()).filter(Boolean);
          setCatalogCategories([...new Map(values.map((value) => [value.toLowerCase(), value])).values()]);
        }
      })
      .catch(() => { if (active) setCatalogCategories([]); });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    let active = true;
    api.get('/api/auctions?status=ENDING_SOON&page=0&size=8')
      .then((result) => { if (active) setEndingSoon(result.content || []); })
      .catch(() => { if (active) setEndingSoon([]); });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    let active = true;
    const ids = readRecentlyViewedIds(6);
    if (ids.length === 0) {
      setRecentAuctions([]);
      return () => { active = false; };
    }
    const missingIds = [];
    Promise.all(
      ids.map((id) =>
        api.get(`/api/auctions/${id}`).catch((err) => {
          if (err?.status === 404) missingIds.push(id);
          return null;
        })
      )
    ).then((items) => {
      if (missingIds.length > 0) {
        removeRecentlyViewedIds(missingIds);
      }
      if (active) setRecentAuctions(items.filter(Boolean));
    });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    if (paused || endingSoon.length < 2 || !heroTrack.current) return undefined;
    const timer = setInterval(() => {
      const track = heroTrack.current;
      if (!track) return;
      const step = track.querySelector('.ending-strip__item')?.getBoundingClientRect().width || 280;
      const atEnd = track.scrollLeft + track.clientWidth >= track.scrollWidth - step;
      track.scrollTo({ left: atEnd ? 0 : track.scrollLeft + step + 16, behavior: 'smooth' });
    }, 6000);
    return () => clearInterval(timer);
  }, [paused, endingSoon.length]);

  const sortedAuctions = useMemo(() => [...auctions].sort((a, b) => {
    if (sort === 'newest') return new Date(b.startTime) - new Date(a.startTime);
    if (sort === 'price') return Number(a.currentPrice) - Number(b.currentPrice);
    if (sort === 'bids') return Number(b.bidCount) - Number(a.bidCount);
    if (status === 'ENDED') return new Date(b.endTime) - new Date(a.endTime);
    return new Date(a.endTime) - new Date(b.endTime);
  }), [auctions, sort, status]);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Find your next win</h1>
          <p className="page-header__sub">Live English and sealed-bid auctions updated in real time.</p>
        </div>

        <AuctionSearch
          auctions={auctions}
          query={query}
          setQuery={setQuery}
          setPage={setPage}
          suggestionsOpen={suggestionsOpen}
          setSuggestionsOpen={setSuggestionsOpen}
        />
      </div>

      {!hasActiveFilters && <section className="ending-strip-section" aria-label="Auctions ending soon">
        <div className="ending-strip__heading">
          <div><span className="section-kicker">The clock is ticking</span><h2>Ending soon</h2></div>
          {endingSoon.length > 3 && (
            <div className="ending-strip__controls">
              <button type="button" className="btn btn--secondary btn--sm" onClick={() => heroTrack.current?.scrollBy({ left: -300, behavior: 'smooth' })} aria-label="Scroll to earlier auctions">←</button>
              <button type="button" className="btn btn--secondary btn--sm" onClick={() => heroTrack.current?.scrollBy({ left: 300, behavior: 'smooth' })} aria-label="Scroll to later auctions">→</button>
            </div>
          )}
        </div>
        {endingSoon.length ? (
          <div
            className="ending-strip"
            ref={heroTrack}
            onMouseEnter={() => setPaused(true)}
            onMouseLeave={() => setPaused(false)}
            onFocus={() => setPaused(true)}
            onBlur={(event) => { if (!event.currentTarget.contains(event.relatedTarget)) setPaused(false); }}
          >
            {endingSoon.map((auction) => <div className="ending-strip__item" key={auction.id}><AuctionCard auction={auction} /></div>)}
          </div>
        ) : <p className="ending-strip__empty">Fresh auctions will appear here as they approach closing time.</p>}
      </section>}

      <ActivityTicker />

      {!hasActiveFilters && recentAuctions.length > 0 && (
        <section className="recent-section" aria-label="Recently viewed auctions">
          <div className="ending-strip__heading"><div><span className="section-kicker">Pick up where you left off</span><h2>Recently viewed</h2></div></div>
          <div className="recent-strip">{recentAuctions.map((auction) => <div className="recent-strip__item" key={auction.id}><AuctionCard auction={auction} /></div>)}</div>
        </section>
      )}

      <div className="toolbar">
        <div className="tabs" role="tablist" aria-label="Auction status filter">
          {STATUS_TABS.map((t) => (
            <button
              key={t.key}
              type="button"
              role="tab"
              aria-selected={status === t.key}
              className={`tab${status === t.key ? ' tab--active' : ''}`}
              onClick={() => { setStatus(t.key); setPage(0); }}
            >
              {t.label}
            </button>
          ))}
        </div>

        <div className="toolbar__filters">
          <span style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)' }}>
            Category
          </span>
          <div className="category-filters" role="group" aria-label="Filter by category">
            {categories.map((item) => (
              <button key={item} type="button" className={`chip${category === item ? ' chip--active' : ''}`} aria-pressed={category === item} onClick={() => { setCategory(item); setPage(0); }}>
                {item}
              </button>
            ))}
          </div>
          <label htmlFor="auction-sort" className="visually-hidden">Sort auctions</label>
          <select id="auction-sort" className="form-field__input toolbar__sort" value={sort} onChange={(event) => { setSort(event.target.value); setPage(0); }}>
            {SORT_OPTIONS.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
          </select>
        </div>
      </div>

      {loading ? (
        <Skeleton count={6} />
      ) : auctions.length === 0 ? (
        <EmptyState
          title="No auctions match right now."
          description={
            hasSearchOrCategory
              ? 'No auctions match your search or category filter.'
              : status === 'LIVE'
              ? 'No live auctions right now. Check back soon.'
              : 'No auctions found in this status tab right now.'
          }
          actionLabel={
            hasSearchOrCategory
              ? 'Clear filters'
              : status !== 'LIVE' && user?.role !== 'ADMIN'
              ? 'Show live auctions'
              : user?.role === 'ADMIN'
              ? 'Add the first item'
              : undefined
          }
          actionTo={!hasSearchOrCategory && user?.role === 'ADMIN' ? '/admin/auctions/new' : undefined}
          onAction={
            hasSearchOrCategory
              ? () => {
                  setQuery('');
                  setCategory('All');
                  setPage(0);
                }
              : status !== 'LIVE' && user?.role !== 'ADMIN'
              ? () => {
                  setStatus('LIVE');
                  setPage(0);
                }
              : undefined
          }
        />
      ) : (
        <>
        <p className="results-count">Showing {sortedAuctions.length} {sortedAuctions.length === 1 ? 'auction' : 'auctions'}</p>
        <div className="auction-grid">
          {sortedAuctions.map((a) => (
            <AuctionCard key={a.id} auction={a} />
          ))}
        </div>
        {hasMore && <button type="button" className="btn btn--secondary load-more" onClick={() => setPage((current) => current + 1)}>Load more auctions</button>}
        </>
      )}
    </div>
  );
}
