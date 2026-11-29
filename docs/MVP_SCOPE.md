# BidGlass — College Project MVP Scope

BidGlass is a full-stack live auction and simulated post-auction checkout prototype built with **React (Vite)** and **Java 17 + Spring Boot 3.2.5 (H2 + Flyway)**.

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
- **Simulated Post-Auction Payment Flow:**
  - Persistent `payment_sessions` table (`V2__create_payment_sessions.sql`), winner-only access, server-enforced `4`-minute (`240` s) countdown surviving page refresh, simulated GPay/UPI QR preview (`gpay-demo-qr.svg`, clearly marked *Simulated · Not bank-verified*), `"I've Paid"` confirmation, and duplicate/expired confirmation rejection (`409 Conflict`).

## 2. Intentionally Out of Scope (Not Implemented)
- Real payment gateway / bank / UPI API verification or real money movement
- Production cloud deployment, Docker/PostgreSQL hosting, or public internet exposure
- Shipping, logistics, KYC, tax invoicing, or automated refunds
