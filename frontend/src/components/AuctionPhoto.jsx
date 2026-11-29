import React, { useEffect, useState } from 'react';

export default function AuctionPhoto({ auction, src, className = '', eager = false, onClick, onLoad, onError }) {
  const [failed, setFailed] = useState(false);
  const title = auction?.title || 'Auction item';
  const category = auction?.category || 'BidGlass';

  // Reset failure state when source or auction changes
  useEffect(() => setFailed(false), [src, auction?.imageUrl, auction?.title]);

  // Compute fallback SVG path based on category
  const fallbackSvg = `/auction-images/fallbacks/fallback-${category.toLowerCase().replace(/\s+/g, '-')}.svg`;

  if (failed || !src) {
    // Render fallback SVG when image load fails
    return (
      <img
        className={className}
        src={fallbackSvg}
        alt={`${title} (fallback)`}
        loading={eager ? 'eager' : 'lazy'}
        onClick={onClick}
        onLoad={onLoad}
      />
    );
  }

  return (
    <img
      className={className}
      src={src}
      alt={title}
      loading={eager ? 'eager' : 'lazy'}
      onLoad={onLoad}
      onError={(event) => { setFailed(true); onError?.(event); }}
      onClick={onClick}
    />
  );
}
