import { useEffect, useState } from 'react';

export function useCountdown(targetIso) {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    if (!targetIso) return;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [targetIso]);

  if (!targetIso) {
    return { totalSeconds: 0, formatted: '00:00:00', isEndingSoon: false, isExpired: true };
  }

  const diffMs = Math.max(0, new Date(targetIso).getTime() - now);
  const totalSeconds = Math.floor(diffMs / 1000);
  const days = Math.floor(totalSeconds / 86400);
  const hours = Math.floor((totalSeconds % 86400) / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;

  const pad = (n) => String(n).padStart(2, '0');
  const formatted =
    days > 0
      ? `${days}d ${pad(hours)}:${pad(minutes)}:${pad(seconds)}`
      : `${pad(hours)}:${pad(minutes)}:${pad(seconds)}`;

  return {
    totalSeconds,
    formatted,
    isEndingSoon: totalSeconds > 0 && totalSeconds <= 1800,
    isExpired: totalSeconds === 0,
  };
}
