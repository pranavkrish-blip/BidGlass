# BidGlass MVP Test Results (`2026-11-29`)

## 1. Automated Backend Suite (`mvn -q test -f backend/pom.xml`)
- **Result:** **PASS** (Exit code `0`, `43` tests run, `0` failures, `0` errors, `0` skipped)
- **Test suites verified:**
  - `AuthControllerTest` — email/password registration, login, `/api/auth/me`, logout, Google ID-token verification
  - `GoogleOAuth2LoginTest` — `/oauth2/authorization/google` (`openid profile email` scopes, `http://localhost:8080/login/oauth2/code/google`, stateless signed cookie `bg_oauth2_req` with no `JSESSIONID`), `GoogleOAuth2SuccessHandler` JWT cookie issuance (`Role.USER` only), `/api/auth/me`, protected route guards, safe email linking, admin/conflict/unverified-email rejection, repeat-login reuse, and logout
  - `PaymentControllerTest` — 4-minute server deadline, idempotent `/start`, winner-only authorization (`403` for admin & non-winner, `401` unauthenticated), duplicate confirmation rejection (`409`), expired confirmation rejection (`409`) & `EXPIRED` persistence, live auction guard (`409`)
  - `FlywayAndMvpWorkflowTest` — isolated in-memory H2 DB with `spring.flyway.enabled=true` (`V1__baseline_schema.sql`, `V2__create_payment_sessions.sql`) and `hibernate.ddl-auto=validate`; verified 5 demo accounts (`admin@bidglass.local`, `bidder1..4@bidglass.local`), 12 seeded 30-day auctions across all 7 categories, local image file existence, search (`q` + `category`), multi-account bidding & rejection, bid history persistence, admin early close, and full payment workflow
  - `EnglishAuctionTest`, `SealedBidAuctionTest`, `AutoBidTest`, `BidServiceConcurrencyTest`, `ImportServiceTest`, `LabAndAdminControllerTest`, `EnhancementFeaturesTest`, `Phase2Wave0AcceptanceTest`, `ProductionConfigurationCheckTest`, `TimedCacheTest`

## 2. Automated Frontend Suite & Production Build
- **Unit/Component Tests (`npm.cmd test` in `frontend/`):** **PASS** — `4` test files, `20` tests passed (`labResultsCsv.test.js` 3, `Login.test.jsx` 2, `Payment.test.jsx` 3, `App.test.jsx` 12)
- **Production Build (`npm.cmd run build` in `frontend/`):** **PASS** — `vite build` transformed `68` modules (`dist/assets/index-BFliyPEc.js` `280.21 kB`, `dist/assets/index-BaHVzvnv.css` `28.12 kB`) in `438ms`

## 3. Live Browser End-to-End Verification (`http://localhost:5173`)
Verified against running Spring Boot (`:8080`, `dev` profile) + Vite (`:5173`):
1. **Demo Catalog & Images:** Confirmed `12` auctions rendered across `Electronics`, `Gadgets`, `Collectibles`, `Art`, `Books`, `Fashion`, and `Home`; all `12` card `<img>` tags loaded cleanly (`HTTP 200/304`, zero fallback SVGs, `alt` attributes matching auction titles).
2. **Search & Category Filtering:** Filtered `Electronics` (`2`), `Art` (`1`), `Books` (`2`), searched `"Keyboard"` (`1`), and cleared back to `12`.
3. **Multi-Account Bidding (`75% Hot-Swappable Mechanical Keyboard`):**
   - `bidder1@bidglass.local` placed `₹4,500.00` (Bid History `(1)`)
   - `bidder2@bidglass.local` outbid at `₹4,750.00` (Bid History `(2)`)
   - `bidder3@bidglass.local` blocked from placing `₹4,600.00` (`min="5000"` validation; Bid History unchanged)
4. **Admin Early Close:** `admin@bidglass.local` closed the auction from `#/admin/auctions`; status transitioned to `Ended` with winner `Bidder T.` (`₹4,750.00`).
5. **Winner-Only Simulated GPay Checkout:**
   - `bidder1@bidglass.local` received `403` (`"Only the winning bidder can access payment for this auction."`) on `#/auctions/68/payment`.
   - `bidder2@bidglass.local` opened `#/auctions/68/payment`, observed simulated QR (`/gpay-demo-qr.svg`, `"SIMULATED · NOT BANK-VERIFIED"`), 4-minute countdown (`03:59` -> `03:37` persisted across page reload with identical reference `BG-PAY-68-B494F2E3`), and confirmed payment via `"I've Paid"` (`PAID` receipt rendered).
6. **Google OAuth2 Sign-In:** Manually verified earlier in live browser (`GOOGLE_OAUTH2_LOGIN` succeeded, `Role.USER` persisted in H2 without duplicate rows); automated integration coverage in `GoogleOAuth2LoginTest`.

## 4. Database Backup & Security Check
- **Local DB backup:** Created and verified `backend/data/backup-bidglass-pre-final-mvp.mv.db` (`17` users, `39` legacy auctions) prior to refreshing demo auction rows in `backend/data/bidglass.mv.db`.
- **Security cleanup:** Removed personal UPI QR image (`gpay-demo-qr.jpg`, replaced by simulated `gpay-demo-qr.svg`), redacted personal email/name from `docs/DEMO_GUIDE.md`, and verified `backend/data/` and `.env*` remain excluded via `.gitignore`.
