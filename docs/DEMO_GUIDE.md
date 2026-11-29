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

> **Demo Auction Duration vs. Payment Window:** Normal demo auctions run for **30 days** from start time. To demonstrate auction completion and checkout during a live demo, log in as `admin@bidglass.local` and use **Close auction** under **Manage auctions** (`#/admin/auctions`). Once closed with a winning bid, the winning bidder sees **Proceed to Payment** with a server-enforced **4-minute** UPI payment/reporting window.

---

## 3. Google OAuth2 Setup & Behavior

BidGlass uses **Spring Security OAuth2 Client** on `:8080` while keeping its stateless `HttpOnly` JWT cookie (`bg_session`) architecture.

### Environment Variables & Google Cloud Console
- Environment variables (never committed to Git): `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`
- Session cookies are `HttpOnly` and `SameSite=Lax`; `JWT_COOKIE_SECURE` defaults to `false` in `dev` and `true` in `prod` (serve production over HTTPS).
- Authorized redirect URI: `http://localhost:8080/login/oauth2/code/google`
- Authorized JavaScript origins: `http://localhost:5173`, `http://localhost:8080`
- Scopes: `openid`, `profile`, `email`
- If your Google OAuth consent screen is in **Testing** mode, list your test Google account(s) under **Test users**.

### Security Rules
- Google users are mapped by Google's stable `sub` identifier (`google_sub`); the ID-token flow requires a verified email claim.
- New Google accounts are always assigned `Role.USER`; `ADMIN` privileges are never granted automatically.
- Password registration and either Google sign-in flow reject configured `ADMIN_EMAILS`; provision production admin rows out of band, then use email/password. The `dev` profile seeds the local demo admin.
- Existing `USER` accounts with a matching verified email safely link `google_sub` while keeping password login intact; existing `ADMIN` accounts cannot be entered via Google OAuth2.

### Google OAuth2 Verification Record (`2026-11-29`)
- **Manually verified (observed in backend log & H2 DB):**
  - Google OAuth2 login succeeded (`[AUTH] ... type=GOOGLE_OAUTH2_LOGIN ... result=OK`) and redirected to `http://localhost:5173/`.
  - A `Role.USER` account (`password_hash=NULL`, 21-char `google_sub`) was persisted with zero duplicate email or `google_sub` rows in H2 (`[REDACTED]` personal email & name removed from docs).
- **Verified via automated integration tests (`GoogleOAuth2LoginTest`, not individually logged at `INFO` level during the manual run):**
  - `bg_session` JWT `HttpOnly` cookie persistence, `/api/auth/me`, protected routes (`/api/me/bids` `200`, `/api/admin/users` `403`), repeat-login reuse without duplicates, and `/api/auth/logout` (`401` afterward).

---

## 4. Post-auction UPI payment

The winner checkout (`#/auctions/:id/payment`) displays the supplied personal UPI QR for **Pranav krishna** (`pranavkrishnavp06@okicici`) and the exact winning amount. Scanning the static QR may require the bidder to enter that amount manually; the **Open UPI app** link also passes the amount and auction reference to a UPI app. The bidder must check the payee and amount in their UPI app before authorizing the transfer.

After the UPI app reports success, the winner can record the payment in BidGlass during the four-minute window. This is a buyer self-report: there is no bank/UPI integration, settlement verification, or automatic refund handling. The app records status `PAID` for the demo workflow and labels it **Payment reported**; that status alone is not proof that money arrived.

## 5. Restore the 12 demo auctions before a presentation

The reset script is dry-run by default. It previews the twelve exact admin-owned titles from `reference/seed/auctions.json` and does not modify the database unless `-Execute` and the confirmation code are supplied. Stop the Spring Boot backend first, then run from the project root in PowerShell:

```powershell
.\scripts\reset-demo-auctions.ps1
```

Review the preview. To execute the reset deliberately:

```powershell
.\scripts\reset-demo-auctions.ps1 -Execute -ConfirmationCode RESET-12-DEMO-AUCTIONS
```

Before any SQL changes, the script verifies there is exactly one matching row for each seeded title, confirms each belongs to `admin@bidglass.local`, copies `backend/data/bidglass.mv.db` to a timestamped `backup-bidglass-before-demo-reset-*.mv.db`, and verifies the SHA-256 hash matches. It then removes bids, auto-bids, and payment sessions only for those twelve lots, resets their bid/winner fields, image paths, LIVE statuses, and seed-derived start times with 30-day durations. It preserves all user rows (including Google-authenticated users), other auctions, watches, notifications, and existing backups. A final query verifies all twelve are LIVE with no bids, auto-bids, or payment sessions.

The reset has not been run against the presentation database during this handoff. If a restore is needed, stop the backend, first make another copy of the current database, then copy the chosen verified backup over `backend/data/bidglass.mv.db`. Never copy a live H2 database while Spring Boot is running.

## 6. College demonstration sequence

1. Start the backend and frontend using the commands above.
2. Log in as `admin@bidglass.local`; verify the dashboard and auction list.
3. Open two bidder sessions with `bidder1@bidglass.local` and `bidder2@bidglass.local`; browse, search, and filter the same item.
4. Bid from bidder 1, then submit a higher bid from bidder 2. A third bidder can enter a lower amount to show server/client validation. Confirm the bid history changes.
5. Log back in as admin and close the auction early from **Manage auctions**.
6. Confirm the non-winning bidder gets a forbidden response at the payment route. Open checkout as the winner and verify the supplied QR, payee, exact amount, and four-minute server deadline.
7. The winner scans the QR or opens a UPI app, confirms the recipient and exact amount, and authorizes the transfer. Refresh checkout to show the same deadline.
8. After the UPI app reports success, the winner can click **I’ve paid ₹…** to record their self-report. Explain that BidGlass does not independently verify the transfer.

