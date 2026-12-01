import React, { useMemo } from 'react';
import { Link } from 'react-router-dom';

/**
 * Search component used on the Home page.
 * Props:
 *   - auctions: current list of auctions displayed (used for suggestions)
 *   - query, setQuery: search term state
 *   - setPage: reset pagination when query changes
 *   - suggestionsOpen, setSuggestionsOpen: control suggestion dropdown visibility
 */
export default function AuctionSearch({
  auctions = [],
  query,
  setQuery,
  setPage,
  suggestionsOpen,
  setSuggestionsOpen,
}) {
  const suggestions = useMemo(
    () =>
      query.trim()
        ? auctions.filter((a) => a.title.toLowerCase().includes(query.trim().toLowerCase())).slice(0, 5)
        : [],
    [auctions, query]
  );

  const handleChange = (e) => {
    setQuery(e.target.value);
    setPage(0);
    setSuggestionsOpen(true);
  };

  const handleKeyDown = (e) => {
    if (e.key === 'Enter') {
      // Close suggestions on Enter; the effect in Home will re-fetch with new query.
      setSuggestionsOpen(false);
    }
    if (e.key === 'Escape') {
      setSuggestionsOpen(false);
    }
  };

  const clearSearch = () => {
    setQuery('');
    setPage(0);
    setSuggestionsOpen(false);
  };

  return (
    <div className="toolbar__search search-suggestions">
      <input
        type="text"
        inputMode="search"
        role="searchbox"
        className="form-field__input"
        placeholder="Search auctions…"
        aria-label="Search auctions"
        value={query}
        onFocus={() => setSuggestionsOpen(true)}
        onBlur={() => setTimeout(() => setSuggestionsOpen(false), 150)}
        onChange={handleChange}
        onKeyDown={handleKeyDown}
      />
      {query && (
        <button type="button" className="clear-search" onClick={clearSearch} aria-label="Clear search">
          ✕
        </button>
      )}
      {suggestionsOpen && suggestions.length > 0 && (
        <div className="glass search-suggestions__list" role="listbox" aria-label="Auction suggestions">
          {suggestions.map((item) => (
            <Link
              key={item.id}
              to={`/auctions/${item.id}`}
              role="option"
              className="search-suggestions__item"
              onClick={() => setSuggestionsOpen(false)}
            >
              <span>{item.title}</span>
              <small>{item.category}</small>
            </Link>
          ))}
        </div>
      )}
    </div>
  );
}
