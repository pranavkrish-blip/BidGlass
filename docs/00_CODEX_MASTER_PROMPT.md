# MASTER PROMPT — BidGlass Auction Platform

## 0. Role and working style
You are a senior full-stack engineer building a complete, runnable auction & bidding website for a second-year CS student's Core Java project. Read `AGENTS.md`, then ALL files in `docs/` and `reference/` BEFORE writing code.
- Do not ask me questions. If something is ambiguous, pick the simplest reasonable option, and record it in `docs/ASSUMPTIONS.md`.
- Think first: create `docs/PLAN.md` (max 1 page: module order, risks, how you will satisfy every acceptance check below). Then build in the phases of section 9. After each phase: run build/tests, fix failures, then print a SHORT summary (what was done, how it was verified, what is next). Do not paste whole files into chat.
- Prefer correctness and clarity over cleverness. The code must be readable by a student: small classes, meaningful names, comments explaining WHY.

## 1. Product
A professional live-auction site. Visitors can browse. Registered users must LOG IN to bid. An ADMIN adds/edits/closes auction items. Bids update live for everyone watching. Users get notifications (outbid, won, lost, auction ending, new item). Visual style: "liquid glass" (see `docs/03_DESIGN_SPEC.md`).

## 2. Fixed technology decisions (do not change)
- Frontend: React 18 + Vite (JavaScript, not TypeScript), react-router-dom, @react-oauth/google, plain CSS (no Tailwind/UI kits). Minimal dependencies.
- Backend: Java 17, Spring Boot 3.x, Maven, Spring Web, Spring Security, Spring Data JPA, Validation, H2 (file mode, zero setup; DB URL configurable so PostgreSQL can replace it), BCrypt, JJWT (session token), Google API Client (ID-token verification).
- Live updates: Server-Sent Events (SSE), not WebSocket.
- Dev: Vite dev server :5173 proxies `/api` to Spring :8080 (no CORS pain; cookies work). Production CORS config must still exist, driven by env.
- Package root: `com.bidglass`. Structure EXACTLY as `docs/01_ARCHITECTURE.md` section 4 (you may add files, not rename top-level folders).

## 3. Features and business rules
Roles: `USER`, `ADMIN`. `ADMIN_EMAILS` reserves those identities from self-service registration and Google sign-in; provision production admins out of band. The `dev` profile seeds a local admin. Admins cannot bid.
Pages (all responsive, keyboard-accessible):
1. Login / Register (email+password AND "Continue with Google"). Required fields marked with * and validated inline.
2. Home: auction grid with search, category filter, status tabs (Live / Ending soon / Ended), live countdowns.
3. Auction detail: image, description, live bid panel (current price, min next bid, bid input, "Place bid" button), bid history, countdown, status badge. Logged-out visitors see "Log in to bid" button instead.
4. My Bids: auctions the user bid on, with state (Winning / Outbid / Won / Lost).
5. Notifications: bell in navbar with unread count + dropdown + full page; "Mark all as read".
6. Admin area (ADMIN only): Dashboard (counts), Add/Edit auction form, Manage auctions (close early, delete if no bids), Import items from CSV, Users list, Benchmark Lab, JVM Diagnostics.
Buttons required everywhere they make sense: Login, Register, Continue with Google, Logout, Place bid, Add item, Save, Cancel, Delete (with confirm modal), Close auction (confirm), Import CSV, Mark read / Mark all read, Run experiment.
Auction types (polymorphism): `ENGLISH` (open ascending bids) and `SEALED_BID` (bids hidden until close; one bid per user, may be raised; highest wins).
Bid rules (enforced SERVER-SIDE; UI only mirrors them):
- must be authenticated USER; auction must be LIVE (start <= now < end);
- English: first bid >= startPrice, later bids >= currentPrice + minIncrement; cannot outbid yourself while already highest;
- Sealed: amount >= startPrice; amounts never sent to other users before close;
- Anti-sniping (English): a bid in the last 60 s extends end time by 2 min (constants in `AuctionConstants`).
- Money uses `BigDecimal` in entities/DTOs (2 decimals). Never use double for stored money.
Closing: scheduled closer + admin manual close. Winner via polymorphic `resolveWinner()`. Notify winner, losing bidders, seller/admin.

## 4. Authentication (Google + email)
Flow in `docs/01_ARCHITECTURE.md` section 3. Summary: React gets a Google ID token -> POST /api/auth/google -> backend verifies signature + audience (GOOGLE_CLIENT_ID) -> finds/creates user -> issues OUR session JWT in an HttpOnly, SameSite=Lax cookie. Email/password uses BCrypt. If GOOGLE_CLIENT_ID is empty the Google button is hidden and the app still works with email login. Provide `.env.example` files and README steps for getting a Google OAuth Web Client ID (authorized JS origin http://localhost:5173). Never hard-code or commit keys.

## 5. Java concept requirements (IMPORTANT)
The student must be able to point to each course topic in the code. Implement EXACTLY the mapping in `docs/02_JAVA_CONCEPT_MAP.md`, and tag every use with this comment format on the line above (or inside the Javadoc of) the construct:
`// CONCEPT [P<n>: <topic>] — <one-line why it is used here>`
Example: `// CONCEPT [P2: Dynamic Method Dispatch] — auction.resolveWinner() runs the subclass version at runtime`
Also generate `docs/CONCEPT_INDEX.md` (a table: concept -> file:line -> explanation), built by a small script `scripts/concept-index.sh` that greps for `CONCEPT [`. Do not fake usage: each concept must be genuinely used by a feature or by the Benchmark Lab. Core domain/logic must be plain Java classes where possible; Spring is only the delivery mechanism.

## 6. Concurrency correctness (must be proven by tests)
- Per-auction lock: `KeyedLockRegistry<Long>`; `BidService.placeBid` does `synchronized(lock)` and runs the DB transaction INSIDE the synchronized block (TransactionTemplate) so commit happens before the lock is released. Also keep a JPA `@Version` field as a second safety net.
- Test: 50 threads bid concurrently on one auction; assert exactly one winner state, strictly increasing accepted amounts, no lost updates. Include a deliberate unsafe counter in `RaceConditionDemo` to show the difference.
- Scheduler thread: `AuctionClosingScheduler` uses a named thread with elevated priority (document that priority is only a hint). Shutdown path uses `join()` with timeout.

## 7. Notifications, live updates
- Notification entity persisted; SSE stream per user for new notifications; SSE stream per auction for bid/close events.
- Frontend: toast on every event relevant to the user (bid accepted, outbid, won), bell badge count, auto-reconnect SSE with backoff.

## 8. Quality bar
- Validation on both sides; consistent JSON error shape (section 6 of architecture); friendly UI messages (use `reference/ui/copy.json` if present).
- Security: JWT cookie HttpOnly, role checks with `@PreAuthorize`, input validated, no stack traces to clients, rate-limit-ish guard on login (simple in-memory attempt counter ok), file upload size/type limits for CSV.
- Accessibility: visible focus, labels, aria-live for toasts/bid updates, `prefers-reduced-motion`, `prefers-reduced-transparency` fallbacks.
- Seed data: on first run load `reference/seed/*.json` if present, else generate 12 sample auctions in code. Use relative end times so items are live.
- Tests: JUnit for EnglishAuction/SealedBidAuction rules, BidService concurrency, ImportService (valid/invalid CSV), auth endpoints (MockMvc). Frontend: at least build passes + 3 component tests optional.
- README.md: prerequisites, setup, env vars, run commands, default admin credentials (dev only), Google setup, project tour, how to run the Benchmark Lab.

## 9. Phases (stop and summarize after each; I will say "continue")
1. Scaffold + PLAN.md + ASSUMPTIONS.md; backend skeleton, config, enums, exceptions, domain (abstract Auction + subclasses), repositories, `application.yml`. Verify: `mvn -q test` compiles.
2. Auth: register/login/google/logout/me, JWT cookie, security config, role guard. Verify with MockMvc tests.
3. Auctions + bidding engine: services, KeyedLockRegistry, closing scheduler, SSE, notifications, seed loader. Verify with concurrency test.
4. Admin APIs: create/edit/close/delete, CSV import with BufferedInputStream, users list.
5. Lab + diagnostics: CollectionsLab, StringLab, IoLab, MemoryLab, concurrency demo/simulator, GC diagnostics endpoint.
6. Frontend foundation: Vite app, liquid-glass styles (use `reference/design/liquid-glass.css` if present), routing, auth context, API client, protected/admin routes, navbar, toasts, bell.
7. Frontend pages: all pages in section 3, SSE hooks, countdown, bid panel, admin forms/tables, lab UI.
8. Hardening: end-to-end manual run, README, CONCEPT_INDEX, `reference/qa/test-scenarios.md` walkthrough (if present), fix issues, final checklist below.

## 10. Final self-review checklist (do this before saying "done")
[ ] A logged-out user cannot place a bid (UI and API 401). [ ] Admin cannot bid. [ ] Two browsers see the same live price within ~1 s.
[ ] Outbid user gets a toast + bell notification. [ ] Closing picks the right winner for both auction types.
[ ] Google login works with a real client ID; email login works without one. [ ] Logout clears cookie and SSE.
[ ] Every concept in 02_JAVA_CONCEPT_MAP.md appears with a CONCEPT tag and is used. [ ] Tests pass; `npm run build` passes.
[ ] No secrets in repo; `.env.example` present. [ ] UI matches 03_DESIGN_SPEC.md and works at 375 px width.
