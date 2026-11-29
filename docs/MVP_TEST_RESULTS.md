# BidGlass MVP Test Results (`2026-11-29`)

## 1. Automated Backend Suite (`mvn -q clean test`, JDK 17)
- **Result:** **PASS** (Exit code `0`, `47` tests run, `0` failures, `0` errors, `0` skipped; clean run recorded `2026-11-29`)
- **Test suites verified:**
  - `AuthControllerTest` — email/password registration, login, `/api/auth/me`, logout, Google ID-token verification
    - Security regression cases: configured admin emails cannot self-register or enter via Google sign-in; unverified Google email claims are rejected; a verified non-admin Google login receives only `USER`.
  - `JwtServiceTest` — session and logout cookies preserve the configured `Secure` flag.
  - `GoogleOAuth2LoginTest` — `/oauth2/authorization/google` (`openid profile email` scopes, `http://localhost:8080/login/oauth2/code/google`, stateless signed cookie `bg_oauth2_req` with no `JSESSIONID`), `GoogleOAuth2SuccessHandler` JWT cookie issuance (`Role.USER` only), `/api/auth/me`, protected route guards, safe email linking, admin/conflict/unverified-email rejection, repeat-login reuse, and logout
  - `PaymentControllerTest` — 4-minute server deadline, idempotent `/start`, winner-only authorization (`403` for admin & non-winner, `401` unauthenticated), duplicate confirmation rejection (`409`), expired confirmation rejection (`409`) & `EXPIRED` persistence, live auction guard (`409`)
  - `FlywayAndMvpWorkflowTest` — isolated in-memory H2 DB with `spring.flyway.enabled=true` (`V1__baseline_schema.sql`, `V2__create_payment_sessions.sql`) and `hibernate.ddl-auto=validate`; verified 5 demo accounts (`admin@bidglass.local`, `bidder1..4@bidglass.local`), 12 seeded 30-day auctions across all 7 categories, local image file existence, search (`q` + `category`), multi-account bidding & rejection, bid history persistence, admin early close, and full payment workflow
  - `EnglishAuctionTest`, `SealedBidAuctionTest`, `AutoBidTest`, `BidServiceConcurrencyTest`, `ImportServiceTest`, `LabAndAdminControllerTest`, `EnhancementFeaturesTest`, `Phase2Wave0AcceptanceTest`, `ProductionConfigurationCheckTest`, `TimedCacheTest`

## 2. Automated Frontend Suite & Production Build
- **Unit/Component Tests (`npm.cmd test` in `frontend/`):** **PASS** — `5` test files, `22` tests passed, including checkout assertions for the supplied QR, exact amount-prefilled UPI link, and buyer-reported status.
- **Production Build (`npm.cmd run build` in `frontend/`):** **PASS** — `vite build` transformed `68` modules; JavaScript `281.25 kB`, CSS `28.12 kB` (run `2026-11-29`).

## 3. Previously Recorded Live Browser End-to-End Verification (`http://localhost:5173`)
The following walkthrough was recorded by Gemini on `2026-11-29` against Spring Boot (`:8080`, `dev` profile) + Vite (`:5173`). Codex did not repeat browser E2E during this handoff; the current presentation database was preserved. The isolated automated workflow coverage is listed above.
1. **Demo Catalog & Images:** Confirmed `12` auctions rendered across `Electronics`, `Gadgets`, `Collectibles`, `Art`, `Books`, `Fashion`, and `Home`; all `12` card `<img>` tags loaded cleanly (`HTTP 200/304`, zero fallback SVGs, `alt` attributes matching auction titles).
2. **Search & Category Filtering:** Filtered `Electronics` (`2`), `Art` (`1`), `Books` (`2`), searched `"Keyboard"` (`1`), and cleared back to `12`.
3. **Multi-Account Bidding (`75% Hot-Swappable Mechanical Keyboard`):**
   - `bidder1@bidglass.local` placed `₹4,500.00` (Bid History `(1)`)
   - `bidder2@bidglass.local` outbid at `₹4,750.00` (Bid History `(2)`)
   - `bidder3@bidglass.local` blocked from placing `₹4,600.00` (`min="5000"` validation; Bid History unchanged)
4. **Admin Early Close:** `admin@bidglass.local` closed the auction from `#/admin/auctions`; status transitioned to `Ended` with winner `Bidder T.` (`₹4,750.00`).
5. **Winner-Only Checkout (previous simulated version):**
   - `bidder1@bidglass.local` received `403` (`"Only the winning bidder can access payment for this auction."`) on `#/auctions/68/payment`.
   - `bidder2@bidglass.local` opened `#/auctions/68/payment`, observed the then-current demo QR, four-minute countdown persistence, and prototype `PAID` report. The current checkout now uses the user-supplied personal QR and explicitly labels `PAID` as a buyer-reported, unverified status; this updated flow has automated frontend coverage but has not been manually exercised with a real UPI transfer.
6. **Google OAuth2 Sign-In:** Manually verified earlier in the live browser (`GOOGLE_OAUTH2_LOGIN` succeeded, `Role.USER` persisted in H2 without duplicate rows); automated integration coverage in `GoogleOAuth2LoginTest`.

## 4. Database Backup & Security Check
- **Local DB backup:** Created and verified `backend/data/backup-bidglass-pre-final-mvp.mv.db` (`17` users, `39` legacy auctions) prior to refreshing demo auction rows in `backend/data/bidglass.mv.db`.
- **Demo reset procedure:** **PASS** on a throwaway file-based H2 fixture under the system temp directory. Dry-run previewed 12 fake admin-owned lots; execute created a matching SHA-256-verified backup, reset the lots, and verified 12 `LIVE` rows with zero bids, auto-bids, or payment sessions. This procedure was not run against `backend/data/bidglass.mv.db`.
- **Security cleanup:** Removed personal UPI QR image (`gpay-demo-qr.jpg`, replaced by simulated `gpay-demo-qr.svg`), redacted personal email/name from `docs/DEMO_GUIDE.md`, and verified `backend/data/` and `.env*` remain excluded via `.gitignore`.
- **Role assignment audit:** Self-service password registration and Google ID-token sign-in cannot create or elevate admin accounts. Google ID-token sign-in requires Google's verified-email claim; configured admin identities must be provisioned out of band and use email/password. Seeded local demo admin remains available in `dev`.
- **JWT cookie:** `HttpOnly; SameSite=Lax`; `Secure` is off in `dev` and on by default in `prod` (`JWT_COOKIE_SECURE` can override), with regression coverage for both the session and clearing cookies.
