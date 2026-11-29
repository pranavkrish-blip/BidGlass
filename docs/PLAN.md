# BidGlass — Implementation Plan

## 1. Goal
Build a full-stack live auction & bidding platform (React 18 + Vite frontend, Java 17 + Spring Boot 3.x backend, H2 file DB, SSE live updates, Google ID-token + email auth) that demonstrates every Core Java concept mapped in `docs/02_JAVA_CONCEPT_MAP.md` with `// CONCEPT [P<n>: <topic>]` tags and a liquid-glass UI per `docs/03_DESIGN_SPEC.md`.

## 2. Module & Phase Order
1. **Phase 1 — Scaffold & Core Domain**: `PLAN.md`, `ASSUMPTIONS.md`, Maven/Vite skeletons, `application.yml`, config (`AppProperties`, `WebConfig`, `SchedulingConfig`), enums, custom exceptions + `GlobalExceptionHandler`, `contract/` (`Biddable`, `Closable`), abstract `Auction` + `EnglishAuction`/`SealedBidAuction`, `Bid`, `User`, `Notification`, JPA repositories, `KeyedLockRegistry`, core `util/`. Verify `mvn -q test` compiles cleanly.
2. **Phase 2 — Auth & Security**: `JwtService`, `JwtAuthFilter`, `GoogleTokenVerifier`, `SecurityConfig` (cookie `bg_session`, CORS, `@PreAuthorize`, rate-limit guard on login), `AuthService`, `AuthController`, DTOs. Verify with `AuthControllerTest` (MockMvc).
3. **Phase 3 — Auctions, Bidding Engine, SSE & Seed**: `EventPublisher` (SSE emitters per auction and per user), `NotificationService`, `BidService` (per-auction `synchronized` lock + `TransactionTemplate` + anti-sniping + `Metrics`), `ClosingService` (polymorphic `resolveWinner()`), `AuctionClosingScheduler` (named thread, elevated priority, `join()` shutdown), `AuctionService`, `SeedLoader` (loads `reference/seed/*.json`), `AuctionController`, `BidController`, `MeController`, `StreamController`. Verify with `EnglishAuctionTest`, `SealedBidAuctionTest`, `BidServiceConcurrencyTest` (50 threads).
4. **Phase 4 — Admin & CSV Import**: `ImportService` (`BufferedInputStream` + `finally` stream close + `InvalidImportDataException` with line numbers), `AdminController` (dashboard, auction CRUD, manual close, CSV import, users list). Verify with `ImportServiceTest`.
5. **Phase 5 — Benchmark Lab & JVM Diagnostics**: `CollectionsLab`, `StringLab`, `IoLab`, `MemoryLab`, `GcDiagnostics`, `BidSimulator`, `RaceConditionDemo`, `LabController`. Standardized JSON result format with warm-up + 5 runs.
6. **Phase 6 — Frontend Foundation**: `liquid-glass.css`, `app.css`, `GlassFilters.jsx`, `api/client.js` (cookie credentials + error normalization), `AuthContext`, `ProtectedRoute`, `AdminRoute`, `Navbar`, `NotificationBell`, `ToastHost`, `ConfirmModal`, `FormField`, `Skeleton`, `StatusBadge`, `EmptyState`.
7. **Phase 7 — Frontend Pages**: `Login`, `Register`, `Home` (filters, search, live countdowns), `AuctionDetail` (Bid Lens + live SSE), `MyBids`, `Notifications`, and Admin pages (`Dashboard`, `AuctionForm`, `ManageAuctions`, `ImportItems`, `Users`, `BenchmarkLab` with SVG bars, `Diagnostics`).
8. **Phase 8 — Hardening & Verification**: Run `scripts/concept-index.sh` to build `docs/CONCEPT_INDEX.md`, write `README.md`, run full `mvn test` and `npm run build`, walk through `reference/qa/test-scenarios.md` and final checklist.

## 3. Risks & Mitigations
- **Concurrency / Lost Updates**: `synchronized(keyedLockRegistry.lockFor(auctionId))` wraps `TransactionTemplate` so DB commit finishes before lock release; JPA `@Version` provides optimistic locking backstop.
- **Sealed-Bid Leakage**: `AuctionService` & `BidController` check `auction.isBidVisible()` and `status` so sealed bid amounts are never returned to other users before close.
- **SSE Disconnects**: `EventPublisher` removes dead emitters cleanly; frontend `useSSE` implements exponential backoff reconnect.
- **Google OAuth Without Client ID**: Backend skips verifier or returns clear error if `GOOGLE_CLIENT_ID` is empty; frontend hides Google button when `VITE_GOOGLE_CLIENT_ID` is blank.

## 4. Verification Strategy
- Run `mvn -q test` after every backend phase (1–5) and `npm run build` after frontend phases (6–7).
- Prove concurrency correctness with a 50-thread test in `BidServiceConcurrencyTest`.
