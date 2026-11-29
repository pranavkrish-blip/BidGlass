# BidGlass deployment: Vercel + Render

This keeps the React/Vite frontend on Vercel and hosts the Spring Boot API with PostgreSQL on Render. Vercel forwards API and Google OAuth requests through the frontend domain so the existing bg_session SameSite=Lax cookie stays same-origin.

## Free preview limits

render.yaml uses Render's free web and PostgreSQL plans to avoid selecting paid compute. This is for a short demo: the web service can sleep after 15 minutes without traffic, and the free PostgreSQL database expires after 30 days. Upgrade PostgreSQL before relying on stored accounts, bids, or auction data. See [Render free instance limits](https://render.com/docs/free).

## 1. Deploy the backend and database

1. Push this repository to GitHub main.
2. In Render, create a Blueprint from pranavkrish-blip/BidGlass; Render reads the root render.yaml.
3. Review the resources before applying: bidglass-api and bidglass-db. The Blueprint generates JWT_SECRET and creates PostgreSQL in Singapore.
4. Enter a strong, unique password for INITIAL_ADMIN_PASSWORD when prompted (at least 12 characters). Never commit it or paste it into chat.
5. Wait for /actuator/health to pass. Copy the backend HTTPS origin, e.g. https://bidglass-api.onrender.com.
6. Remove INITIAL_ADMIN_PASSWORD from the Render service environment after first startup. The admin record remains in PostgreSQL; later restarts do not reset its password.

The initial admin email is admin@bidglass.local, with the password entered in Render. It is reserved in ADMIN_EMAILS and cannot self-register as an ordinary user.

## 2. Connect Vercel to the backend

Set the Vercel project Root Directory to frontend, build command to npm run build, and output directory to dist.

In Vercel Settings → Environment Variables, add BIDGLASS_API_ORIGIN with the backend HTTPS origin and no trailing slash. Set it for Production (and Preview if used), then redeploy. frontend/vercel.mjs proxies /api/*, /oauth2/*, and /login/oauth2/*. Keep VITE_API_BASE_URL empty so browser API calls stay on the Vercel origin.

render.yaml configures CORS and post-login redirects for https://bidglass92.vercel.app. If the Vercel domain changes, update APP_CORS_ORIGINS and FRONTEND_URL in Render and redeploy the backend.

## 3. Add live listings

1. Register a normal bidder at https://bidglass92.vercel.app/#/register.
2. Log in as admin@bidglass.local using the bootstrap password.
3. In Admin → Import items, upload reference/seed/items-import-valid.csv.
4. Confirm auction cards appear on Home. Production deliberately does not load development demo users or auctions.

## Google login (optional)

Email/password registration works without Google credentials. To enable Google ID-token login, set VITE_GOOGLE_CLIENT_ID in Vercel and GOOGLE_CLIENT_ID in Render to the existing OAuth Web Client ID. The client ID is public; keep GOOGLE_CLIENT_SECRET only in Render if the authorization-code flow is used. Never put the secret in a VITE_ variable.

For the authorization-code flow, GOOGLE_REDIRECT_URI is set to https://bidglass92.vercel.app/login/oauth2/code/google. Add that exact redirect URI to the existing Google OAuth client's authorized redirect URIs.

## Troubleshooting

- Vercel 404 on API calls: set BIDGLASS_API_ORIGIN for Production and redeploy.
- Failed health check: inspect Render logs and verify the database URL and generated JWT_SECRET.
- Logged out after login: keep VITE_API_BASE_URL empty and use the same-origin proxy.
- No cards: import the sample CSV with the initial admin; no production demo auctions are seeded.
- Google button missing: set VITE_GOOGLE_CLIENT_ID in Vercel and redeploy.
