# BidGlass — Setup Requirements & Multi-Account Workflow

## 1. Required Tools & Prerequisites
| Requirement | Minimum Version | Purpose |
|---|---|---|
| **Java JDK** | 17+ | Runs the Spring Boot backend (`java -version`) |
| **Apache Maven** | 3.9+ | Builds and runs backend + tests (`mvn -version`) |
| **Node.js & npm** | Node 18+ | Runs Vite dev server, production build, and `scripts/verify-workflow.mjs` |

> **Database:** Built-in **H2 file-mode database** (`./data/bidglass`) works out of the box with zero external DB setup. Optionally override `DB_URL`, `DB_USER`, `DB_PASSWORD` for PostgreSQL.

## 2. Environment Variables
Copy `backend/.env.example` → `backend/.env` and `frontend/.env.example` → `frontend/.env` as needed:
- `JWT_SECRET`: ≥ 32 random chars (has a local dev fallback in `backend/src/main/resources/application.yml`).
- `ADMIN_EMAILS`: Comma-separated admin identities reserved from self-service registration and Google sign-in. Provision production admins out of band; the `dev` profile seeds the local demo admin.
- `DEMO_MODE`: `true` by default; enables the `"Demo data"` badge and **Start/Stop demo bots** toggle in the Admin dashboard.
- `GOOGLE_CLIENT_ID` & `VITE_GOOGLE_CLIENT_ID`: Optional. Leave empty to hide the Google button and use email/password sign-in.
- `APP_CORS_ORIGINS`: Production frontend origins (default `http://localhost:5173,http://localhost:5500`).

## 3. Seeded Accounts & 30-Day Demo Auctions
On startup, `SeedLoader` loads `reference/seed/users.json`, `reference/seed/auctions.json`, and `reference/seed/auctions-extra.json` (including **6 live 30-day auctions** with `43200` minutes duration):
- **Admin:** `admin@bidglass.local` / `Admin@12345` *(can add/edit/close auctions, import CSV, manage demo bots; cannot bid)*
- **Bidder Account 1:** `aarav.sharma@bidglass.local` / `User@12345`
- **Bidder Account 2:** `priya.deshmukh@bidglass.local` / `User@12345`
- *(Additional demo bidders: `rohan.mehta@bidglass.local`, `ananya.iyer@bidglass.local`, `vikram.patil@bidglass.local`, or register any new account at `/register`)*

> **Bidding from two accounts at once in a browser:** Session cookies (`bg_session`) are shared across tabs in the same browser profile. To test two logged-in accounts simultaneously on `http://localhost:5173`, open Account 1 in a normal window and Account 2 in an **Incognito/Private window** (or a second browser profile).

## 4. End-to-End Verification Workflow
1. Start the app:
   ```powershell
   .\start-local.ps1
   ```
   *(Or manually run `mvn spring-boot:run` in `backend/` on `:8080` and `npm run dev` in `frontend/` on `:5173`.)*
2. Run the automated multi-account E2E check:
   ```powershell
   node scripts/verify-workflow.mjs
   ```
   This verifies the frontend Vite proxy, all 6 30-day seeded auctions, Admin listing creation & role guards (`401`/`403`), simultaneous bidding across 3 separate user accounts, `OUTBID` notifications, auto-bid proxy resolution, live SSE `VIEWERS` + `BID_PLACED` events, sealed-bid privacy, leaderboard, demo bots toggle, and clean logout.
