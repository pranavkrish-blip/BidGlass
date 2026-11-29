import React from 'react';
import { Link } from 'react-router-dom';
import { formatMoney } from '../api/client';
import StatusBadge from './StatusBadge';
import Countdown from './Countdown';
import AuctionPhoto from './AuctionPhoto';
import { auctionPhotoSources } from '../auctionPhotos';

export default function AuctionCard({ auction }) {
  return (
    <Link
      to={`/auctions/${auction.id}`}
      className="glass card"
      style={{ textDecoration: 'none', color: 'inherit' }}
    >
      <div className="card__media">
        <AuctionPhoto auction={auction} src={auctionPhotoSources(auction)[0]} className="auction-card-photo" />
      </div>
      <div className="card__body">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
          <span style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>
            {auction.category}
          </span>
          <StatusBadge
            status={auction.status}
            endingSoon={auction.endingSoon}
            type={auction.type}
          />
        </div>

        <h3 className="card__title">{auction.title}</h3>

        <div style={{ marginTop: 'auto', display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'flex-end', gap: '6px 12px', minWidth: 0 }}>
          <div>
            <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>
              {auction.status === 'ENDED'
                ? (auction.winnerId
                    ? `Sold for ${formatMoney(auction.currentPrice)}${auction.winnerName ? ` · ${auction.winnerName}` : ''}`
                    : 'Unsold')
                : auction.status === 'SCHEDULED'
                ? 'Starts at'
                : auction.type === 'SEALED_BID' && auction.status === 'LIVE'
                ? 'Start price'
                : 'Current bid'}
            </div>
            <div className="card__price">{auction.status === 'ENDED' && !auction.winnerId ? '—' : formatMoney(auction.currentPrice)}</div>
          </div>
          <div style={{ textAlign: 'right' }}>
            <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>
              {auction.bidCount} {auction.bidCount === 1 ? 'bid' : 'bids'}
            </div>
            <Countdown endTime={auction.endTime} startTime={auction.startTime} status={auction.status} />
          </div>
        </div>
      </div>
    </Link>
  );
}
