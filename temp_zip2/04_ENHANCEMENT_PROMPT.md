# 04 — ENHANCEMENT PROMPT (run AFTER the base app works, i.e. master-prompt phases 1–8)

Read `AGENTS.md`, `docs/00–03`, then `reference/seed/auctions.json`, `reference/seed/auctions-extra.json`, `reference/seed/ended-history-rules.md`, `reference/seed/image-queries.json`. Do not ask questions; record assumptions in `docs/ASSUMPTIONS.md`. Work in the phases below; after each, run backend tests + `npm run build`, then give a SHORT summary and wait for "continue". Keep every new Java feature tagged with `// CONCEPT [P<n>: …]` per `02_JAVA_CONCEPT_MAP.md`, and keep the white/peach/black design spec.

## Phase A — Data: 33 auctions with real photos and believable lifecycle states
1. Extend `SeedLoader` to load BOTH seed files (idempotent: skip if slug exists). Convert `timing` to absolute timestamps at startup: ENDING_SOON/LIVE → `endTime = now + endsInMinutes`; SCHEDULED → future start; ENDED → `endTime = now - endedMinutesAgo`.
2. ENDED items must be inserted DIRECTLY as historical data (bypass bid validation/locking): generate bids per `ended-history-rules.md` (ascending, spaced, ending before endTime), set `status=ENDED`, `winnerId`, final `currentPrice`; `UNSOLD` = no bids, no winner. Create matching WON/LOST notifications only for real (non-bot) demo users.
3. Photos: add `imageUrls` (ordered list, 1–3) to Auction (element collection). Seed loader maps `slug` → `/auction-images/<slug>-1..3.jpg` if the files exist, else a built-in peach-tinted SVG placeholder (never a broken image). Do NOT hotlink external images. Show photographer credit from `photo-credits.json` in the detail page footer ("Photos: Pexels contributors").
4. UI: Ended cards show "Sold for ₹X" + masked winner ("Aarav M."), or "Unsold"; Ended tab sorted by most recently ended; Scheduled cards show "Starts in …" and a disabled Bid button with a "Remind me" toggle (creates a NEW_ITEM-style notification when it starts).
5. DEMO_MODE env (default true in dev): shows a small "Demo data" chip in the admin area only, so seeded activity is never presented as real.
Acceptance: home shows ≥5 ending-soon items with countdowns under 30 min, ≥5 ended items with results, 3 live, 2 scheduled; every card has a matching photo or the placeholder.

## Phase B — Make it feel alive (backend support)
1. **Live activity feed**: `ActivityService` keeps the last 30 events (bid, new item, auction ended) in a bounded `LinkedList` Deque; `GET /api/activity/recent` and SSE `/api/activity/stream`. Mask bidder names ("Diya N.").
2. **Demo bidders**: when `DEMO_MODE=true` and an admin toggles it (`POST /api/admin/demo/start|stop`, status endpoint), run `BidSimulator` threads (mixed priorities, `join()` on stop) that place valid bids through the NORMAL `BidService` on LIVE/ENDING_SOON auctions every 8–25 s at random, so the feed and prices move. Bots never win an auction a real user is currently leading by being unfair: they stop bidding on an item once it has >25 bids. Bot users are flagged `bot=true` and excluded from leaderboards.
3. **Watchlist**: entity `Watch(userId, auctionId)`; `POST/DELETE /api/me/watchlist/{auctionId}`, `GET /api/me/watchlist`; ENDING_SOON notification to watchers 5 min before close (scheduler).
4. **Watcher count**: SSE connection registry per auction (generic `KeyedLockRegistry`-style class, `HashSet<emitter>`); broadcast `VIEWERS` event with the live count.
5. **Auto-bid (proxy bidding)** — English auctions only: `PUT /api/me/auctions/{id}/autobid {maxAmount}`; inside the same per-auction lock, after any bid, if a different user has a higher max, place the minimum increment bid for them up to their max; resolve ties by earliest auto-bid. Notify when the max is reached. Add JUnit tests (3 scenarios).
6. `GET /api/leaderboard` (top bidders by auctions won/total spent, excludes bots; use a `TreeSet` with comparator) and `GET /api/auctions/{id}/related` (same category, other live items).
7. Sparkline data: include `priceSeries` (amount by time) in the bids endpoint for English auctions.

## Phase C — Make it feel alive (frontend)
Keep motion purposeful; respect `prefers-reduced-motion`.
1. **Home hero**: auto-rotating "Ending soon" strip (pause on hover/focus) with live peach countdowns; category chips; sort dropdown (Ending soon, Newest, Price low→high, Most bids); "Load more" pagination.
2. **Live activity ticker** under the hero: newest event slides in ("Diya N. bid ₹12,450 on Aviator sunglasses · 2 s ago"), click opens the auction.
3. **Auction detail**: photo gallery with thumbnails + lightbox (keyboard: arrows, Esc); Bid Lens with **quick-bid chips** (+min, +2×min, +5×min) that fill the input; state banners ("You're winning" in peach, "You've been outbid" in peach-ink with one-click "Bid again"); urgency states: < 5 min the countdown turns black pill + pulsing peach dot, last 10 s shows "Going once…"; viewer count ("14 watching"); heart **Watch** button; copy-link **Share** button (toast "Link copied"); price **sparkline** (inline SVG, no library); **Related auctions** row; auto-bid control (modal) with clear explanation.
4. **Win moment**: when the logged-in user wins, a short peach/black confetti burst (CSS/canvas, <1.5 s, skipped for reduced motion) + toast + link to My bids.
5. **Notifications**: bell dropdown groups by type with icons, click-through to the auction, unread count animates once; optional sound toggle (default OFF, remembered in localStorage).
6. **Leaderboard page** (top bidders) and **Watchlist page**; "Recently viewed" strip (localStorage, last 8).
7. **Empty/error/loading polish**: skeleton cards, friendly empty states with one action, offline/SSE-reconnecting chip ("Reconnecting…"), 404 page.
8. Search box with instant suggestions (debounced, top 5 titles).

## Phase D — Verify
Run through `reference/qa/test-scenarios.md` if present. Check: (a) no external image requests in the Network tab; (b) 2 browsers show the same price within ~1 s; (c) demo bots toggle on/off cleanly with no thread leak (verify via `/api/admin/diagnostics` thread count); (d) lighthouse-style a11y pass: keyboard-only bidding works, contrast ≥ 4.5:1; (e) update README (photo fetching steps, DEMO_MODE, new endpoints) and `CONCEPT_INDEX.md`. Final one-paragraph report listing what was added and anything skipped.
