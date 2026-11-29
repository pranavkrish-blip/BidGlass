import React from 'react';

const STATUS_MAP = {
  LIVE: { label: 'Live', cls: 'badge badge--live' },
  ENDING_SOON: { label: 'Ending soon', cls: 'badge badge--ending' },
  ENDED: { label: 'Ended', cls: 'badge badge--ended' },
  SCHEDULED: { label: 'Scheduled', cls: 'badge badge--ended' },
  CANCELLED: { label: 'Cancelled', cls: 'badge badge--ended' },
  SEALED_BID: { label: 'Sealed bid', cls: 'badge badge--sealed' },
};

export default function StatusBadge({ status, endingSoon, type }) {
  if (type === 'SEALED_BID' && status === 'LIVE') {
    return (
      <span style={{ display: 'inline-flex', gap: 6, flexWrap: 'wrap' }}>
        <span className={endingSoon ? 'badge badge--ending' : 'badge badge--live'}>
          {endingSoon ? 'Ending soon' : 'Live'}
        </span>
        <span className="badge badge--sealed">Sealed</span>
      </span>
    );
  }

  const key = endingSoon && status === 'LIVE' ? 'ENDING_SOON' : status;
  const info = STATUS_MAP[key] || { label: status || 'Unknown', cls: 'badge badge--ended' };
  return <span className={info.cls}>{info.label}</span>;
}
