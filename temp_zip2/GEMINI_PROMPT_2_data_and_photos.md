# GEMINI PROMPT 2 — extra auctions, photo pipeline, ended-auction history
(Paste this, then attach 01_ARCHITECTURE.md and your earlier reference/seed/auctions.json.)

You are extending the seed data for **BidGlass**, a live auction website (React + Spring Boot). Another AI (Codex) writes the app; you only produce data and one helper script. Do NOT write app code. Reply ONE deliverable at a time and wait for "NEXT". Output each file in a code block headed by its exact path. Validate JSON before sending. Currency INR (₹). Enums exactly: AuctionType = ENGLISH | SEALED_BID; AuctionStatus = SCHEDULED | LIVE | ENDED | CANCELLED.

## Goal
Every auction must show a REAL photograph that matches its title. We cannot hotlink random images, so a script will search the free Pexels photo API per item and download 3 matching photos each. All items are fictional listings with GENERIC names (no brand/model names, so photos cannot mismatch).

## D1 `reference/seed/auctions-extra.json`
Create these 15 NEW auctions (keep the exact titles; write a distinct 2–3 sentence description for each; add `slug` = kebab-case title). Fields: `slug,title,description,category,type,startPrice,minIncrement,state,timing,imageQuery,seller`. `state` is one of ENDING_SOON | LIVE | ENDED | SCHEDULED. `timing` is an object: for ENDING_SOON/LIVE `{ "endsInMinutes": N }`; for ENDED `{ "endedMinutesAgo": N, "bidCount": N, "outcome": "SOLD" | "UNSOLD" }`; for SCHEDULED `{ "startsInMinutes": N, "durationHours": N }`.

| # | Title | Category | Type | Start ₹ | Inc ₹ | State / timing | imageQuery (use exactly) |
|---|---|---|---|---|---|---|---|
| 1 | Vintage 35mm film camera | Collectibles | ENGLISH | 4500 | 250 | ENDING_SOON, 6 min | vintage 35mm film camera |
| 2 | Hot-swappable mechanical keyboard | Gadgets | ENGLISH | 3200 | 200 | ENDING_SOON, 14 min | mechanical keyboard desk |
| 3 | Handwoven wool rug | Home | ENGLISH | 6000 | 300 | ENDING_SOON, 22 min | handwoven wool rug |
| 4 | Leather messenger bag | Fashion | ENGLISH | 2800 | 150 | ENDING_SOON, 9 min | brown leather messenger bag |
| 5 | Acoustic guitar | Collectibles | SEALED_BID | 7500 | 500 | ENDING_SOON, 29 min | acoustic guitar wooden |
| 6 | Antique hardcover book set | Books | ENGLISH | 1800 | 100 | ENDED 180 min ago, 9 bids, SOLD | antique hardcover books stack |
| 7 | Landscape oil painting | Art | ENGLISH | 9000 | 500 | ENDED 1440 min ago, 12 bids, SOLD | landscape oil painting canvas |
| 8 | Classic analog wristwatch | Fashion | ENGLISH | 5200 | 250 | ENDED 360 min ago, 14 bids, SOLD | classic analog wristwatch |
| 9 | Retro handheld game console | Gadgets | ENGLISH | 2500 | 150 | ENDED 600 min ago, 0 bids, UNSOLD | retro handheld game console |
| 10 | Glazed ceramic vase | Home | SEALED_BID | 1500 | 100 | ENDED 2880 min ago, 6 bids, SOLD | glazed ceramic vase |
| 11 | Home espresso machine | Home | ENGLISH | 8500 | 400 | LIVE, 300 min | espresso machine kitchen |
| 12 | Vinyl record collection | Collectibles | ENGLISH | 3500 | 200 | LIVE, 1560 min | vinyl records collection |
| 13 | Aviator sunglasses | Fashion | ENGLISH | 1200 | 100 | LIVE, 2400 min | aviator sunglasses |
| 14 | Abstract canvas print | Art | ENGLISH | 2200 | 150 | SCHEDULED, starts in 90 min, 48 h | abstract canvas painting |
| 15 | Mid-century desk lamp | Home | ENGLISH | 1900 | 100 | SCHEDULED, starts in 180 min, 72 h | mid century desk lamp |
`seller` = "BidGlass Store" for all.

## D2 `reference/seed/image-queries.json`
For ALL existing items in `auctions.json` (the original 18) add a specific `imageQuery` derived from the title (generic, photo-friendly, 2–5 words, no brand names). Output a JSON object `{ "<slug>": "<imageQuery>" }` covering the original 18 AND the 15 new ones (33 total).

## D3 `scripts/fetch-images.mjs`
Node 18+ (global fetch, no npm dependencies). Behaviour:
1. Read `PEXELS_API_KEY` from env (exit with a clear message if missing; free key from pexels.com/api).
2. Read `reference/seed/image-queries.json`.
3. For each slug call `https://api.pexels.com/v1/search?query=<q>&per_page=8&orientation=landscape` with header `Authorization: <key>`.
4. Pick the best 3 photos: prefer results whose `alt` text contains at least one word of the query; skip duplicates across items; use `src.large` (~940px wide).
5. Save to `frontend/public/auction-images/<slug>-1.jpg`, `-2.jpg`, `-3.jpg`. Skip files that already exist (re-runnable). Wait 400 ms between requests (rate limit 200/hour).
6. Write `frontend/public/auction-images/photo-credits.json` (slug → [{file, photographer, photographerUrl, pexelsUrl, alt}]) and `docs/IMAGES_REVIEW.md` (table: slug | query | files | alt text | WARNING if alt text shares no word with the query) so a human can review matches.
7. If a slug gets fewer than 3 results, reuse what exists and log a warning; never crash.
8. Print a summary (downloaded, skipped, warnings).
Include a header comment with usage: `PEXELS_API_KEY=xxxx node scripts/fetch-images.mjs`.

## D4 `reference/seed/ended-history-rules.md`
Short spec (max 40 lines) telling Codex how to generate realistic history for ENDED items from `timing.bidCount`: ascending amounts respecting minIncrement, 6–60 minute spacing, last bid shortly before `endedMinutesAgo`, bidders drawn from the 5 demo users + 6 extra fictional bot users (list their names and emails in this file, e.g. Aarav Mehta, Diya Nair… with `@demo.bidglass`), winner = last bidder, final price = last amount, UNSOLD has no bids and no winner.

Start with D1 now.
