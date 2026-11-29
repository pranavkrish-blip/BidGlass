import React, { useEffect, useRef } from 'react';
import { useCountdown } from '../hooks/useCountdown';

/**
 * Displays live countdown with urgency states (< 5 min dark pill, < 10 s "Going once...").
 * Screen reader announcements occur only at minute marks and the final 10s.
 */
export default function Countdown({ endTime, startTime, status }) {
  const target = status === 'SCHEDULED' ? startTime : endTime;
  const { totalSeconds, formatted, isEndingSoon, isExpired } = useCountdown(target);
  const liveAnnouncement = useRef('');

  useEffect(() => {
    if (status !== 'LIVE') return;
    if (totalSeconds > 0 && (totalSeconds <= 10 || totalSeconds % 60 === 0)) {
      liveAnnouncement.current = totalSeconds <= 10
        ? `Going once, ${totalSeconds} seconds remaining`
        : `${formatted} remaining`;
    }
  }, [totalSeconds, formatted, status]);

  if (status === 'ENDED' || status === 'CANCELLED' || (status === 'LIVE' && isExpired)) {
    return <span className="countdown">Ended</span>;
  }

  if (status === 'SCHEDULED') {
    return <span className="countdown">{startTime ? `Starts in ${formatted}` : 'Starts soon'}</span>;
  }

  const isUrgent = totalSeconds > 0 && totalSeconds <= 300;
  const isGoingOnce = totalSeconds > 0 && totalSeconds <= 10;

  return (
    <span className={`countdown${isEndingSoon ? ' countdown--ending' : ''}${isUrgent ? ' countdown--urgent' : ''}`}>
      {isUrgent && <i className="countdown__dot" aria-hidden="true" />}
      {isGoingOnce ? `Going once… ${totalSeconds}s` : formatted}
      <span className="sr-only" aria-live="polite" style={{ position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0,0,0,0)' }}>
        {totalSeconds <= 10 || totalSeconds % 60 === 0 ? liveAnnouncement.current : ''}
      </span>
    </span>
  );
}
