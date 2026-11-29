# BidGlass Demo & Authentication Guide

## 1. Local Demo Accounts (`dev` profile)

When running in local development (`dev` profile), `SeedLoader` idempotently seeds one admin account and four bidder accounts using `PasswordEncoder` (BCrypt):

| Role | Name | Email | Password |
|---|---|---|---|
| `ADMIN` | BidGlass Admin | `admin@bidglass.local` | `Admin@12345` |
| `USER` | Bidder One | `bidder1@bidglass.local` | `Bidder1Pass!` |
| `USER` | Bidder Two | `bidder2@bidglass.local` | `Bidder2Pass!` |
| `USER` | Bidder Three | `bidder3@bidglass.local` | `Bidder3Pass!` |
| `USER` | Bidder Four | `bidder4@bidglass.local` | `Bidder4Pass!` |

- **Bidder accounts (`USER`)** can browse auctions, place manual/proxy bids, manage watchlist items, and complete demo post-auction GPay/UPI checkout within the 4-minute payment window.
- **Admin account (`ADMIN`)** can create/edit/close auctions, import CSV items, view diagnostics, and inspect users, and cannot place bids or access bidder payment checkout.

---

## 2. Google OAuth2 Login Setup

BidGlass uses Spring Security OAuth2 Client on the backend (`:8080`) while preserving its stateless JWT `HttpOnly` cookie (`bg_session`) architecture.

### Required Environment Variables

Configure these environment variables in your OS/shell before starting the backend (never commit credentials or secrets into Git):

- `GOOGLE_CLIENT_ID` — OAuth 2.0 Web Application Client ID from Google Cloud Console
- `GOOGLE_CLIENT_SECRET` — OAuth 2.0 Client Secret from Google Cloud Console

### Google Cloud Console Configuration

1. Open **APIs & Services → Credentials** in Google Cloud Console.
2. Create an **OAuth 2.0 Client ID** of type **Web application**.
3. Add **Authorized redirect URI**:
   ```text
   http://localhost:8080/login/oauth2/code/google
   ```
4. Add **Authorized JavaScript origins**:
   ```text
   http://localhost:5173
   http://localhost:8080
   ```
5. If the OAuth consent screen is in **Testing** mode, add your test Google account(s) under **Test users**.

### How the Flow Works

1. On the React Login page (`http://localhost:5173/#/login`), click **Continue with Google**.
2. The browser navigates to `http://localhost:8080/oauth2/authorization/google` with scopes `openid`, `profile`, `email`.
3. A short-lived signed `HttpOnly` cookie (`bg_oauth2_req`) stores the OAuth2 state/nonce without creating a server `JSESSIONID`.
4. After Google redirects back to `http://localhost:8080/login/oauth2/code/google`, `GoogleOAuth2SuccessHandler`:
   - Maps the user by Google's stable `sub` identifier (or safely links an existing `USER` account with a verified matching email).
   - Always assigns `Role.USER` to new Google accounts and never automatically grants `ADMIN` privileges.
   - Issues the standard `bg_session` JWT `HttpOnly` cookie and redirects to `http://localhost:5173/`.
5. React calls `/api/auth/me` with `credentials: 'include'`, recognizing the Google-authenticated user across reloads until logout (`/api/auth/logout`).
