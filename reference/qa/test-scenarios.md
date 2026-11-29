# BidGlass Auction Platform — Test Scenarios

> **Version:** 1.0  
> **Date:** 2026-11-26  
> **Currency:** INR (Rs.), BigDecimal, max 2 decimal places  
> **Auth mechanism:** `bg_session` JWT cookie (HttpOnly, SameSite=Lax)

---

## Test Scenarios (Given / When / Then)

### Authentication — Email Registration & Login

#### Scenario 1: Successful email registration

| Step | Detail |
|------|--------|
| **Given** | A visitor is on the registration page and no account exists for `alice@example.com` |
| **When** | She submits `POST /api/auth/register` with `{ name: "Alice", email: "alice@example.com", password: "Secret#99" }` |
| **Then** | The API returns `201` with `ApiResponse<User>` containing `role: USER`, a `bg_session` HttpOnly cookie is set, and the user record is persisted with a bcrypt `passwordHash` |

#### Scenario 2: Registration rejected — duplicate email

| Step | Detail |
|------|--------|
| **Given** | An account already exists for `alice@example.com` |
| **When** | A visitor submits `POST /api/auth/register` with the same email |
| **Then** | The API returns `409` with `code: VALIDATION_ERROR` and `fieldErrors` containing `{ field: "email", message: "Email already registered" }` |

#### Scenario 3: Registration rejected — password too short

| Step | Detail |
|------|--------|
| **Given** | A visitor is on the registration page |
| **When** | She submits a registration with `password: "Ab1"` (3 chars, minimum is 8) |
| **Then** | The API returns `400` with `code: VALIDATION_ERROR` and `fieldErrors` for the `password` field |

#### Scenario 4: Successful email login

| Step | Detail |
|------|--------|
| **Given** | Alice has a registered account with email `alice@example.com` |
| **When** | She submits `POST /api/auth/login` with correct credentials |
| **Then** | The API returns `200`, sets an HttpOnly `bg_session` JWT cookie with `SameSite=Lax`, and the response body contains her user profile |

#### Scenario 5: Login rejected — wrong password

| Step | Detail |
|------|--------|
| **Given** | Alice has a registered account |
| **When** | She submits `POST /api/auth/login` with an incorrect password |
| **Then** | The API returns `401` with `code: UNAUTHENTICATED` and no cookie is set |

### Authentication — Google OAuth

#### Scenario 6: First-time Google sign-in creates a new account

| Step | Detail |
|------|--------|
| **Given** | No account exists with the Google subject `goog_12345` or email `bob@gmail.com` |
| **When** | Bob submits `POST /api/auth/google` with a valid Google `credential` ID-token |
| **Then** | A new `User` record is created with `googleSub: "goog_12345"`, `passwordHash: NULL`, `role: USER`; a `bg_session` cookie is set; and `200` is returned with the user profile |

#### Scenario 7: Returning Google sign-in matches existing account

| Step | Detail |
|------|--------|
| **Given** | Bob's account already exists with `googleSub: "goog_12345"` |
| **When** | He submits `POST /api/auth/google` with a valid ID-token for the same subject |
| **Then** | No new account is created; the existing user profile is returned with a fresh `bg_session` cookie |

### Authentication — Logout & Session Expiry

#### Scenario 8: Successful logout clears session

| Step | Detail |
|------|--------|
| **Given** | Alice is logged in and holds a valid `bg_session` cookie |
| **When** | She submits `POST /api/auth/logout` |
| **Then** | The `bg_session` cookie is cleared (set to empty / expired), and subsequent calls to `GET /api/auth/me` return `401 UNAUTHENTICATED` |

#### Scenario 9: Expired JWT is rejected

| Step | Detail |
|------|--------|
| **Given** | Alice's `bg_session` JWT has expired (past its `exp` claim) |
| **When** | She calls `GET /api/auth/me` |
| **Then** | The API returns `401` with `code: UNAUTHENTICATED`; the client is expected to redirect to the login page |

### Bid Validation

#### Scenario 10: Valid bid on an English auction

| Step | Detail |
|------|--------|
| **Given** | An English auction "Vintage Clock" is `LIVE` with `currentPrice: 500.00`, `minIncrement: 50.00`, and Alice is logged in as `USER` |
| **When** | Alice submits `POST /api/auctions/{id}/bids` with `{ amount: 550.00 }` |
| **Then** | The API returns `201`, `currentPrice` updates to `550.00`, `highestBidderId` becomes Alice's ID, a `Bid` record is persisted with `placedAt` timestamp, and an SSE `BID_PLACED` event is broadcast |

#### Scenario 11: Bid rejected — below minimum increment

| Step | Detail |
|------|--------|
| **Given** | An English auction is `LIVE` with `currentPrice: 500.00` and `minIncrement: 50.00` |
| **When** | Alice bids `{ amount: 530.00 }` (increment of 30.00 < 50.00) |
| **Then** | The API returns `400` with `code: INVALID_BID` and a message indicating the minimum required bid is Rs. 550.00 |

#### Scenario 12: Bid rejected — bidding on own auction (self-bid guard)

| Step | Detail |
|------|--------|
| **Given** | Admin "Carol" created auction "Rare Coin" and is also a `USER` |
| **When** | Carol submits a bid on her own auction |
| **Then** | The API returns `400` / `403` with `code: INVALID_BID` and a message that the auction creator cannot bid on their own item |

#### Scenario 13: Bid rejected — auction is ENDED

| Step | Detail |
|------|--------|
| **Given** | Auction "Old Painting" has `status: ENDED` |
| **When** | Alice submits a bid |
| **Then** | The API returns `400` with `code: AUCTION_CLOSED` |

#### Scenario 14: Bid rejected — ADMIN role cannot place bids

| Step | Detail |
|------|--------|
| **Given** | Admin "Dave" is logged in with `role: ADMIN` |
| **When** | Dave submits `POST /api/auctions/{id}/bids` with `{ amount: 600.00 }` |
| **Then** | The API returns `403` with `code: FORBIDDEN` because only the `USER` role may bid |

#### Scenario 15: Sealed-bid auction hides bid amounts

| Step | Detail |
|------|--------|
| **Given** | A sealed-bid auction "Diamond Ring" is `LIVE`; Alice and Bob have each placed a bid |
| **When** | Any user (or anonymous visitor) calls `GET /api/auctions/{id}` or `GET /api/auctions/{id}/bids` |
| **Then** | `GET /api/auctions/{id}` does **not** expose `currentPrice` or `highestBidderId`; `GET /api/auctions/{id}/bids` returns only the bid **count** (e.g., `{ count: 2 }`) without individual amounts |

#### Scenario 16: Sealed-bid auction — user cannot update their bid

| Step | Detail |
|------|--------|
| **Given** | Alice has already placed a bid on sealed-bid auction "Diamond Ring" |
| **When** | Alice submits a second `POST /api/auctions/{id}/bids` |
| **Then** | The API returns `400` with `code: INVALID_BID` and a message that only one bid per user is allowed in a sealed-bid auction |

### Concurrency

#### Scenario 17: 50 simultaneous bidders — only highest bid wins the slot

| Step | Detail |
|------|--------|
| **Given** | An English auction "Antique Vase" is `LIVE` with `currentPrice: 1000.00` and `minIncrement: 100.00`; 50 authenticated users are ready to bid concurrently |
| **When** | All 50 users simultaneously submit `POST /api/auctions/{id}/bids` with amounts ranging from `1100.00` to `6000.00` |
| **Then** | Exactly one bid wins each price level thanks to optimistic locking (`version` column); losing requests receive `409 Conflict` or `400 INVALID_BID` (amount no longer above `currentPrice + minIncrement`); the final `currentPrice` equals the highest successfully persisted bid; no money is lost and the bid count matches the number of `201` responses |

#### Scenario 18: Optimistic lock prevents double-spend at same price

| Step | Detail |
|------|--------|
| **Given** | Two users, Alice and Bob, both read `currentPrice: 500.00` and `version: 3` at the same instant |
| **When** | Both submit `{ amount: 600.00 }` concurrently |
| **Then** | One receives `201` and `version` increments to `4`; the other's `UPDATE … WHERE version = 3` matches zero rows, causing an `OptimisticLockException` and a `409` / `400` response with `code: INVALID_BID` |

### Anti-Sniping

#### Scenario 19: Bid in final 2 minutes extends the auction

| Step | Detail |
|------|--------|
| **Given** | An English auction "Gold Watch" has `endTime` set to 1 minute from now (within the anti-sniping window) |
| **When** | Alice places a valid bid |
| **Then** | The `endTime` is extended by the configured anti-sniping duration (e.g., +5 minutes from the bid's `placedAt`); an SSE `EXTENDED` event is broadcast to all subscribers with the new `endTime` |

#### Scenario 20: Bid outside anti-sniping window does NOT extend

| Step | Detail |
|------|--------|
| **Given** | An English auction "Silver Ring" has `endTime` set to 30 minutes from now |
| **When** | Bob places a valid bid |
| **Then** | The `endTime` remains unchanged; a `BID_PLACED` SSE event is broadcast but no `EXTENDED` event is emitted |

### Closing & Winner Selection

#### Scenario 21: English auction closes — highest bidder wins

| Step | Detail |
|------|--------|
| **Given** | English auction "Marble Statue" is `LIVE` with `highestBidderId: Alice` at `currentPrice: 2000.00`; `endTime` has just passed |
| **When** | The scheduled close job (or `POST /api/admin/auctions/{id}/close`) executes |
| **Then** | `status` becomes `ENDED`, `winnerId` is set to Alice's ID, an SSE `CLOSED` event is broadcast, and notifications are dispatched: `WON` to Alice, `LOST` to every other bidder, and `AUCTION_CLOSED` to the creator |

#### Scenario 22: Sealed-bid auction closes — highest sealed bid wins

| Step | Detail |
|------|--------|
| **Given** | Sealed-bid auction "Diamond Ring" is `LIVE`; Alice bid Rs. 5000, Bob bid Rs. 4500, Carol bid Rs. 3000 |
| **When** | The auction is closed |
| **Then** | `winnerId` is set to Alice (highest sealed bid); `WON` notification sent to Alice; `LOST` notifications sent to Bob and Carol; bid amounts are now visible via `GET /api/auctions/{id}/bids` (post-close reveal) |

#### Scenario 23: Auction closes with zero bids

| Step | Detail |
|------|--------|
| **Given** | English auction "Broken Lamp" is `LIVE` with no bids and `endTime` has passed |
| **When** | The close job runs |
| **Then** | `status` becomes `ENDED`, `winnerId` remains `NULL`, and an `AUCTION_CLOSED` notification is sent to the creator only |

#### Scenario 24: Admin manually cancels a SCHEDULED auction

| Step | Detail |
|------|--------|
| **Given** | Auction "Future Sale" has `status: SCHEDULED` and no bids |
| **When** | Admin calls `DELETE /api/admin/auctions/{id}` |
| **Then** | The auction is deleted (or marked `CANCELLED`); subsequent `GET /api/auctions/{id}` returns `404 NOT_FOUND` |

### Notifications

#### Scenario 25: Outbid notification delivered in real time

| Step | Detail |
|------|--------|
| **Given** | Alice is the current `highestBidder` on "Vintage Clock" and is connected to `GET /api/me/notifications/stream` (SSE) |
| **When** | Bob places a higher bid |
| **Then** | A `Notification` record of type `OUTBID` is persisted for Alice with `auctionId` set; the SSE stream pushes the notification instantly; `read` defaults to `false` |

#### Scenario 26: Won / Lost notifications on auction close

| Step | Detail |
|------|--------|
| **Given** | Auction "Marble Statue" closes with Alice as winner; Bob and Carol also bid |
| **When** | The close job executes |
| **Then** | Alice receives a `WON` notification; Bob and Carol each receive a `LOST` notification; all three notifications reference the auction ID and can be read via `GET /api/me/notifications` |

#### Scenario 27: Mark-all-read clears unread badge

| Step | Detail |
|------|--------|
| **Given** | Alice has 5 unread notifications |
| **When** | She calls `POST /api/me/notifications/read-all` |
| **Then** | All 5 notifications have `read: true`; the subsequent `GET /api/me/notifications` page returns all items as read |

### SSE Reconnect

#### Scenario 28: Auction SSE stream recovers after disconnect

| Step | Detail |
|------|--------|
| **Given** | Alice is subscribed to `GET /api/auctions/{id}/stream` and her network drops for 10 seconds |
| **When** | Her client auto-reconnects (using `Last-Event-ID` or similar) |
| **Then** | She receives any events emitted during the gap (or at minimum the current auction state as a catch-up event); no duplicate processing occurs on the client |

### Admin CRUD

#### Scenario 29: Admin creates an English auction

| Step | Detail |
|------|--------|
| **Given** | Admin Dave is logged in |
| **When** | He submits `POST /api/admin/auctions` with `{ title: "Rare Stamp", type: "ENGLISH", startPrice: 100.00, minIncrement: 10.00, startTime: "…", endTime: "…", category: "Collectibles" }` |
| **Then** | The auction is created with `status: SCHEDULED`, `createdById: Dave`, and is visible in `GET /api/auctions` listings |

#### Scenario 30: Admin cannot delete an auction that has bids

| Step | Detail |
|------|--------|
| **Given** | Auction "Vintage Clock" has 3 bids |
| **When** | Admin calls `DELETE /api/admin/auctions/{id}` |
| **Then** | The API returns `400` / `409` with a message that auctions with existing bids cannot be deleted |

### CSV Import

#### Scenario 31: Valid CSV import creates multiple auctions

| Step | Detail |
|------|--------|
| **Given** | Admin uploads a well-formed CSV file (< 2 MB) with 10 rows via `POST /api/admin/auctions/import` (multipart) |
| **When** | The server parses and validates each row |
| **Then** | 10 new auctions are created with `status: SCHEDULED`; the response reports `{ imported: 10, errors: [] }` |

#### Scenario 32: CSV import rejected — file exceeds 2 MB

| Step | Detail |
|------|--------|
| **Given** | Admin uploads a 3 MB CSV file |
| **When** | The server receives the multipart request |
| **Then** | The API returns `400` with `code: IMPORT_INVALID` and a message indicating the maximum file size is 2 MB |

#### Scenario 33: CSV import with partial errors

| Step | Detail |
|------|--------|
| **Given** | Admin uploads a CSV with 10 rows; rows 3 and 7 have invalid `startPrice` (negative values) |
| **When** | The server processes the file |
| **Then** | The API returns a response indicating `imported: 8` with `errors` listing row numbers 3 and 7 and their validation messages; 8 valid auctions are persisted |

### Lab Endpoints

#### Scenario 34: Lab endpoint returns timing data

| Step | Detail |
|------|--------|
| **Given** | Admin Dave is authenticated |
| **When** | He calls `POST /api/admin/lab/collections` |
| **Then** | The API returns `200` with timing tables comparing collection-operation performance (e.g., ArrayList vs. LinkedList insert/lookup times); response shape is `ApiResponse<T>` |

### Accessibility & Responsive Design

#### Scenario 35: Responsive layout at 375 px and accessibility audit

| Step | Detail |
|------|--------|
| **Given** | The BidGlass web UI is loaded in a viewport of **375 × 667 px** (iPhone SE equivalent) |
| **When** | An automated accessibility audit (axe-core / Lighthouse) is run, and manual keyboard navigation is performed |
| **Then** | ① No horizontal scroll overflow occurs; ② All interactive elements (bid button, login form, nav menu) are reachable via keyboard Tab/Enter; ③ The hamburger menu opens/closes correctly; ④ Colour contrast ratios meet WCAG 2.1 AA (≥ 4.5:1 for normal text); ⑤ All `<img>` elements have descriptive `alt` attributes; ⑥ ARIA roles on the live bid ticker are set to `role="status"` or `aria-live="polite"` so screen readers announce new bids |

---

## Manual UI QA Checklist

> Perform each item on **desktop (1440 px)** and **mobile (375 px)** viewports unless noted otherwise.

| # | Check | Pass / Fail | Notes |
|---|-------|:-----------:|-------|
| 1 | **Registration form** — submitting valid data creates account and redirects to the dashboard | ☐ | |
| 2 | **Login form** — wrong password shows inline error without page reload | ☐ | |
| 3 | **Google Sign-In button** — opens the Google consent popup; on success, redirects to dashboard with avatar displayed | ☐ | |
| 4 | **Auction listing page** — filter by `category` and `status` returns correct results; pagination controls advance pages | ☐ | |
| 5 | **Search bar** — typing a query (`q`) live-filters or debounces and updates the listing without full page reload | ☐ | |
| 6 | **Auction detail — English** — displays current price, bid count, countdown timer, and bid history list | ☐ | |
| 7 | **Auction detail — Sealed-Bid** — hides current price and individual bids; shows only the total bid count | ☐ | |
| 8 | **Place bid** — entering a valid amount and clicking "Bid" shows a success toast; the price and bid list update in real time via SSE without manual refresh | ☐ | |
| 9 | **Outbid toast / notification badge** — when another user outbids, a toast appears and the notification bell badge increments | ☐ | |
| 10 | **My Bids page** — tabs or filters for Winning / Outbid / Won / Lost display the correct auctions | ☐ | |
| 11 | **Admin — Create Auction form** — selecting `ENGLISH` or `SEALED_BID` toggles the relevant fields; saving creates the auction in `SCHEDULED` state | ☐ | |
| 12 | **Admin — CSV Import** — uploading a valid CSV shows a success summary; uploading an oversized or malformed file shows a descriptive error | ☐ | |
| 13 | **Admin — User list** — `GET /api/admin/users` data renders in a table with sortable columns; non-admin users see `403` if they navigate to the admin route | ☐ | |
| 14 | **Countdown timer** — when the auction ends, the UI transitions to "Auction Ended" state, disables the bid button, and shows the winner (English) or "Results pending" (Sealed-Bid) | ☐ | |
| 15 | **Responsive navigation** — at 375 px the nav collapses into a hamburger; opening the menu does not cause layout shift or horizontal scrollbar; all links are tappable with a minimum 44 × 44 px hit area | ☐ | |
