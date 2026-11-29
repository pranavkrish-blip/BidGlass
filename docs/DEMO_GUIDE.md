# BidGlass Demo & Startup Guide

## 1. Exact Startup Commands (Windows PowerShell)

Ensure `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are set in your Windows user/environment variables before starting the backend if demonstrating Google login.

### Option A — Launch Both Servers via Helper Script
From the repository root:
```powershell
.\start-local.ps1
```

### Option B — Start Manually in Two Terminals
**Terminal 1 (Spring Boot Backend on `http://localhost:8080`, `dev` profile):**
```powershell
cd backend
mvn spring-boot:run
```

**Terminal 2 (React + Vite Frontend on `http://localhost:5173`):**
```powershell
cd frontend
npm.cmd install
npm.cmd run dev
```

Open **http://localhost:5173/** in your browser.

---

## 2. Seeded Demo Accounts (`dev` profile)

`SeedLoader` idempotently seeds one administrator and four bidder accounts using BCrypt (`PasswordEncoder`) on startup:

| Role | Name | Email | Password | Intended Access |
|---|---|---|---|---|
| `ADMIN` | BidGlass Admin | `admin@bidglass.local` | `Admin@12345` | Admin dashboard, create/edit/early-close auctions, CSV import, users & diagnostics (cannot bid or access buyer checkout) |
| `USER` | Bidder One | `bidder1@bidglass.local` | `Bidder1Pass!` | Browse, search, bid, watchlist, notifications, and winner checkout |
| `USER` | Bidder Two | `bidder2@bidglass.local` | `Bidder2Pass!` | Browse, search, bid, watchlist, notifications, and winner checkout |
| `USER` | Bidder Three | `bidder3@bidglass.local` | `Bidder3Pass!` | Browse, search, bid, watchlist, notifications, and winner checkout |
| `USER` | Bidder Four | `bidder4@bidglass.local` | `Bidder4Pass!` | Browse, search, bid, watchlist, notifications, and winner checkout |

> **Demo Auction Duration vs. Payment Window:** Normal demo auctions run for **30 days** from start time. To demonstrate auction completion and checkout during a live demo, log in as `admin@bidglass.local` and use **Close auction** under **Manage auctions** (`#/admin/auctions`). Once closed with a winning bid, the winning bidder sees **Proceed to Payment** with a server-enforced **4-minute** simulated GPay/UPI checkout countdown.

---

## 3. Google OAuth2 Setup & Behavior

BidGlass uses **Spring Security OAuth2 Client** on `:8080` while keeping its stateless `HttpOnly` JWT cookie (`bg_session`) architecture.

### Environment Variables & Google Cloud Console
- Environment variables (never committed to Git): `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`
- Authorized redirect URI: `http://localhost:8080/login/oauth2/code/google`
- Authorized JavaScript origins: `http://localhost:5173`, `http://localhost:8080`
- Scopes: `openid`, `profile`, `email`
- If your Google OAuth consent screen is in **Testing** mode, list your test Google account(s) under **Test users**.

### Security Rules
- Google users are mapped by Google's stable `sub` identifier (`google_sub`).
- New Google accounts are always assigned `Role.USER`; `ADMIN` privileges are never granted automatically.
- Existing `USER` accounts with a matching verified email safely link `google_sub` while keeping password login intact; existing `ADMIN` accounts cannot be entered via Google OAuth2.

### Google OAuth2 Verification Record (`2026-11-29`)
- **Manually verified (observed in backend log & H2 DB):**
  - Google OAuth2 login succeeded (`[AUTH] ... type=GOOGLE_OAUTH2_LOGIN ... result=OK`) and redirected to `http://localhost:5173/`.
  - A `Role.USER` account (`password_hash=NULL`, 21-char `google_sub`) was persisted with zero duplicate email or `google_sub` rows in H2 (`[REDACTED]` personal email & name removed from docs).
- **Verified via automated integration tests (`GoogleOAuth2LoginTest`, not individually logged at `INFO` level during the manual run):**
  - `bg_session` JWT `HttpOnly` cookie persistence, `/api/auth/me`, protected routes (`/api/me/bids` `200`, `/api/admin/users` `403`), repeat-login reuse without duplicates, and `/api/auth/logout` (`401` afterward).

---

## 4. Simulated Payment Checkout Notice

The post-auction payment screen (`#/auctions/:id/payment`) displays a **simulated** GPay / UPI demo QR (`frontend/public/gpay-demo-qr.svg`, fictional ID `demo.checkout@bidglass.sim`). It is **not bank-verified** and processes no real money; clicking **I've Paid** records a prototype `PAID` confirmation in `payment_sessions`.
