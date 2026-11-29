# BidGlass — College Project MVP Scope

BidGlass is a full-stack live auction and UPI payment-reporting prototype built with **React (Vite)** and **Java 17 + Spring Boot 3.2.5 (H2 + Flyway)**.

## 1. Included in MVP Scope
- **Authentication & Role Separation:**
  - Email/password login and registration (`POST /api/auth/login`, `/register`, `/logout`, `/me`) issuing `HttpOnly` JWT cookies (`bg_session`).
  - Google OAuth2 Sign-In via Spring Security OAuth2 Client (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, redirect URI `http://localhost:8080/login/oauth2/code/google`, scopes `openid`, `profile`, `email`) issuing the same `bg_session` JWT `HttpOnly` cookie and mapping users by stable `google_sub` with `Role.USER` only.
  - Seeded local demo accounts (`1` `ADMIN`, `4` `USER` bidders) in `dev` profile (`SeedLoader`).
- **Curated Demo Catalog:**
  - `12` realistic fictional auction listings across `Electronics`, `Gadgets`, `Collectibles`, `Art`, `Books`, `Fashion`, and `Home`, with visually verified matching product images and a `30`-day default auction duration.
  - Keyword search (`q`), category filtering, status tabs (`LIVE`, `ENDING_SOON`, `SCHEDULED`, `ENDED`), sorting, and pagination.
- **Real-Time Bidding:**
  - English (`ENGLISH`) and Sealed-Bid (`SEALED_BID`) auctions with per-auction lock serialization, minimum increment validation, proxy auto-bid, SSE live updates, starting price display, clear validation error feedback, and bid history.
- **Admin Controls:**
  - Create/edit/close auctions early (`/admin/auctions`), CSV import, user listing, and diagnostics.
- **Post-Auction UPI Payment Flow:**
  - Persistent `payment_sessions` table (`V2__create_payment_sessions.sql`), winner-only access, server-enforced `4`-minute (`240` s) countdown surviving page refresh, the supplied personal UPI QR, exact winning amount, and an amount-prefilled UPI app link. The bidder records a self-reported payment; BidGlass has no bank/UPI verification, so the record is not proof of settlement. Duplicate/expired reports are rejected (`409 Conflict`).

## 2. Final Architecture & Demo Assets
- **Frontend:** React 18 + Vite, single light Liquid Glass theme, React Router, Vite dev proxy for `/api`, and local auction image assets served from `frontend/public/auction-images/`.
- **Backend:** Java 17 + Spring Boot 3.2.5, stateless HttpOnly `bg_session` JWT authentication, email/password login, and Spring Security Google OAuth2. Google sign-in requires verified email and creates/reuses `USER` accounts by verified provider subject; configured admin identities cannot self-register or sign in with Google. Admins are provisioned out of band and use email/password. Session cookies use `Secure` in the `prod` profile.
- **Persistence:** H2 file database in the `dev` profile, migrated by Flyway V1 baseline and V2 payment-session schema. H2 is local demo storage; the project MVP does not require Docker or PostgreSQL.
- **Live behavior:** per-auction synchronized bidding, persisted bid history, Server-Sent Events for auction/notification updates, scheduled auction closure, and winner-only simulated payment sessions.
- **Images:** all 12 seed entries point to local assets. The painting and six-volume clothbound book images are synthetic AI-generated illustrations; all listings are fictional and make no provenance/authenticity claim.

## 3. Demo Data & Reset
The five presentation accounts and passwords are listed in `docs/DEMO_GUIDE.md` and are local-only development credentials. Never reuse them outside this demonstration. Seeded listings, account examples, and the in-memory/temporary test workflows are not production customer data. Use `scripts/reset-demo-auctions.ps1` as documented in the demo guide; it previews by default and requires a fresh SHA-256-verified backup plus a confirmation code before applying changes.

## 4. Intentionally Out of Scope (Not Implemented)
- Automated payment gateway / bank / UPI API verification or settlement reconciliation
- Production cloud deployment, Docker/PostgreSQL hosting, or public internet exposure
- Shipping, logistics, KYC, tax invoicing, or automated refunds
