const RECENTLY_VIEWED_KEY = 'bidglass.recentlyViewed';
const MAX_RECENTLY_VIEWED = 8;

function normalizeId(rawId) {
  const numeric = typeof rawId === 'number' ? rawId : Number(String(rawId).trim());
  return Number.isSafeInteger(numeric) && numeric > 0 ? numeric : null;
}

export function readRecentlyViewedIds(limit = MAX_RECENTLY_VIEWED) {
  let parsed;
  try {
    const raw = localStorage.getItem(RECENTLY_VIEWED_KEY);
    if (!raw) return [];
    parsed = JSON.parse(raw);
  } catch {
    try { localStorage.removeItem(RECENTLY_VIEWED_KEY); } catch { /* ignore */ }
    return [];
  }

  if (!Array.isArray(parsed)) {
    try { localStorage.removeItem(RECENTLY_VIEWED_KEY); } catch { /* ignore */ }
    return [];
  }

  const unique = [];
  const seen = new Set();
  for (const entry of parsed) {
    const id = normalizeId(entry);
    if (id !== null && !seen.has(id)) {
      seen.add(id);
      unique.push(id);
    }
  }

  if (unique.length !== parsed.length) {
    try {
      localStorage.setItem(RECENTLY_VIEWED_KEY, JSON.stringify(unique.slice(0, MAX_RECENTLY_VIEWED)));
    } catch {
      // ignore storage quota/availability errors
    }
  }

  return unique.slice(0, limit);
}

export function recordRecentlyViewed(auctionId) {
  const validId = normalizeId(auctionId);
  if (validId === null) return [];
  const existing = readRecentlyViewedIds(MAX_RECENTLY_VIEWED);
  const next = [validId, ...existing.filter((id) => id !== validId)].slice(0, MAX_RECENTLY_VIEWED);
  try {
    localStorage.setItem(RECENTLY_VIEWED_KEY, JSON.stringify(next));
  } catch {
    // ignore storage errors
  }
  return next;
}

export function removeRecentlyViewedIds(missingIds) {
  if (!Array.isArray(missingIds) || missingIds.length === 0) return readRecentlyViewedIds();
  const removeSet = new Set(missingIds.map(normalizeId).filter((id) => id !== null));
  if (removeSet.size === 0) return readRecentlyViewedIds();
  const next = readRecentlyViewedIds(MAX_RECENTLY_VIEWED).filter((id) => !removeSet.has(id));
  try {
    localStorage.setItem(RECENTLY_VIEWED_KEY, JSON.stringify(next));
  } catch {
    // ignore storage errors
  }
  return next;
}
