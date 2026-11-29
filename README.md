# BidGlass — Live Auction & Bidding Platform

Full-stack auction house built with **Java 17 + Spring Boot 3.x** (backend) and **React 18 + Vite** (frontend) using a custom **Liquid Glass** UI, **Server-Sent Events (SSE)** for real-time bids and notifications, **Google ID-token + email/password** authentication, and a built-in **Benchmark Lab** covering Core Java Portions 1–5.

## Prerequisites
- **Java 17+** (`java -version`)
- **Maven 3.9+** (`mvn -version`)
- **Node.js 22.12+** & **npm** (`node -v`, `npm -v`)

## Quick Start

### 1. Environment Variables
Copy the example env files (never commit `.env` files):
- `backend/.env.example` → `backend/.env` (or export variables in your shell)
- `frontend/.env.example` → `frontend/.env`

Key variables:
- `JWT_SECRET`: Random string ≥ 32 chars (local `dev` profile has a development-only fallback; production requires this variable).
- `JWT_COOKIE_SECURE`: Defaults `false` in `dev`, `true` in `prod`; set production deployments behind HTTPS.
- `ADMIN_EMAILS`: Comma-separated admin identities reserved from self-service registration and Google sign-in. Provision production admins out of band. The `dev` profile seeds `admin@bidglass.local` for local demonstrations.
- `GOOGLE_CLIENT_ID` & `VITE_GOOGLE_CLIENT_ID`: Optional. Leave blank to hide the Google button and use email/password login. `GOOGLE_CLIENT_SECRET` is only needed for the Spring Security OAuth2 authorization-code flow.
- `DEMO_MODE`: Optional (`true` by default). Enables the `"Demo data"` badge and **Start/Stop demo bots** toggle in the Admin dashboard.

### 2. Run Backend (`:8080`)
```bash
cd backend
mvn spring-boot:run
```
On first startup, `SeedLoader` loads `reference/seed/users.json` and `reference/seed/auctions.json` into H2 (`./data/bidglass`).

### Production database profile (PostgreSQL)

Production does not use the development H2 database or demo seed credentials. Configure `SPRING_PROFILES_ACTIVE=prod`, `DB_URL=jdbc:postgresql://localhost:5432/bidglass`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (at least 32 characters), `ADMIN_EMAILS`, and `APP_CORS_ORIGINS`. Start the database with `docker compose -f compose.db.yml up -d`; the Compose file requires `DB_USER` and `DB_PASSWORD`. The application runs Flyway migrations and validates the mapped schema on startup. `GOOGLE_CLIENT_ID` remains optional.

### 3. Run Frontend (`:5173`)
```bash
cd frontend
npm install
npm run dev
```
Open http://localhost:5173. Vite proxies `/api/*` requests to `:8080` so HttpOnly session cookies work seamlessly in development.


### One-command Windows launch

Do **not** use the VS Code Live Server extension for this full-stack app. It only serves static files and does not start Spring Boot or Vite's `/api` proxy. From the project folder, run:

```powershell
.\start-local.ps1
```

The script opens separate PowerShell windows for the backend (`:8080`) and frontend (`:5173`). Keep both open and browse to `http://localhost:5173`. Close both server windows to stop the app. You can also start each server manually using the commands above.

### Run the app with VS Code Live Server

Live Server can serve the built frontend, while Spring Boot handles the API and SSE. Open the **project root** (`bidglass-auction`) in VS Code; `.vscode/settings.json` points Live Server at `frontend/dist` and uses `localhost` so the session cookie works across the frontend and API ports.

1. In one terminal, start the backend:

   ```powershell
   Set-Location .\backend
   mvn spring-boot:run
   ```

2. In another terminal, build the Live Server version:

   ```powershell
   Set-Location .\frontend
   npm run build:liveserver
   ```

3. In VS Code, run **Live Server: Open with Live Server** (or click **Go Live**). Open `frontend/dist/index.html` if prompted. Visit `http://localhost:5500`.

Keep Spring Boot running on port 8080. Rebuild with `npm run build:liveserver` after frontend code changes. Don’t serve `frontend/index.html` directly; it contains Vite source modules that need the build step. The Live Server build uses hash routes and calls the API and SSE at `http://localhost:8080` with credentials.

If Google sign-in is enabled, add `http://localhost:5500` to the Google OAuth client's authorized JavaScript origins.
## Default Dev Credentials (Local Only)
From `reference/seed/users.json`:
- **Admin**: `admin@bidglass.local` / `Admin@12345`
- **User**: `aarav.sharma@bidglass.local` / `User@12345`

## Setting up Google Sign-In (Optional)
1. Open Google Cloud Console → **APIs & Services** → **Credentials**.
2. Create an **OAuth client ID** of type **Web application**.
3. Add `http://localhost:5173` under **Authorized JavaScript origins** (no client secret is needed — BidGlass verifies Google ID tokens server-side).
4. Set both `GOOGLE_CLIENT_ID` (backend) and `VITE_GOOGLE_CLIENT_ID` (frontend) to that Client ID.

## Running Tests & Builds
```bash
# Backend unit, MockMvc, CSV import, and 50-thread concurrency tests
cd backend && mvn test

# Frontend tests and production build
cd frontend && npm test && npm run build

# Full multi-account live workflow check (with backend :8080 and frontend :5173 running)
node scripts/verify-workflow.mjs
```

## Project Tour & Concept Index
- `docs/WORKFLOW_AND_REQUIREMENTS.md`: Full prerequisites checklist, multi-account bidding workflow, and E2E verification steps.
- `docs/01_ARCHITECTURE.md`: System diagram, data model, API endpoints, concurrency algorithm.
- `docs/02_JAVA_CONCEPT_MAP.md` & `docs/CONCEPT_INDEX.md`: Course concepts mapped to exact `file:line` locations.
- `docs/03_DESIGN_SPEC.md` & `docs/04_ENHANCEMENT_PROMPT.md`: Liquid Glass tokens, Bid Lens SVG displacement filter, accessibility rules, and Phase A–D enhancements.
- **Photos**: Local auction photos live in `frontend/public/auction-images/` (fetched via `node scripts/fetch-images.mjs` with attributions in `photo-credits.json`, falling back to peach SVG placeholders when unavailable).
- **Live & Interactive Features**: Real-time SSE viewer counts (`VIEWERS`), live activity ticker (`/api/activity/recent` & `/api/activity/stream`), Watchlist + 5-min ending alerts (`/api/me/watchlist`), Proxy Auto-bid (`/api/me/auctions/{id}/autobid`), Leaderboard (`/api/leaderboard`), Related items (`/api/auctions/{id}/related`), and Admin Demo Bots (`/api/admin/demo/start|stop`).
- **Benchmark Lab**: Log in as `ADMIN` → **Admin → Benchmark lab** (and **JVM diagnostics**) to run live timing tables for `ArrayList` vs `LinkedList`, `String` vs `StringBuilder`, `BufferedInputStream` vs `FileInputStream`, `int[]` vs `Integer[]`, `RaceConditionDemo`, and `BidSimulator`.


