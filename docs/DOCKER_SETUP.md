# BidGlass Docker Setup

This runs the existing React/Vite and Spring Boot application locally in Docker. It keeps the existing H2 file database and does not add PostgreSQL or a payment provider. GPay/UPI remains a demo flow and BidGlass does not verify transfers.

## Prerequisites

- Docker Desktop with Docker Compose v2.
- Java 17 and Maven for running the backend outside Docker.
- Node.js 22 or newer and npm for frontend development.

## Secrets

The backend receives Google OAuth and JWT signing credentials only as Compose secrets. They are mounted at /run/secrets/google_client_id, /run/secrets/google_client_secret, and /run/secrets/jwt_secret. No credentials go into frontend variables, build arguments, Dockerfile layers, or .env.docker.

Set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET in your Windows user environment, then from the repository root run:

    .\scripts\setup-docker-secrets.ps1

The script reads the existing Windows user/process variables without printing them and writes ignored local files under secrets/. It creates a non-secret .env.docker with localhost settings if missing and generates a random JWT signing secret the first time. Existing files are preserved. To refresh the Google files from the Windows environment, run .\scripts\setup-docker-secrets.ps1 -ForceGoogle. To rotate JWT signing keys, run .\scripts\setup-docker-secrets.ps1 -RotateJwt; this invalidates existing sessions. Back up the secret files securely outside Git if you need to preserve sessions across machine changes.

.env.docker contains only non-secret runtime settings and is loaded by Compose. .env.docker.example documents the setting names without values. Keep Google and JWT credentials only in secrets/.

## Build and start

Run from the repository root:

    docker compose config
    docker compose build
    docker compose up -d
    docker compose ps

Open http://localhost:5173. The API is proxied by Nginx to the backend service, so browser requests use the same origin and HttpOnly JWT cookies are included. The backend is also available at http://localhost:8080.

The Google login button redirects the browser to http://localhost:8080/oauth2/authorization/google. The registered callback remains http://localhost:8080/login/oauth2/code/google, and successful login returns to http://localhost:5173/. Add the callback URI to the existing Google OAuth client; do not create a new client.

## Database persistence and backup

The backend uses H2 at /app/data/bidglass inside the container, bind-mounted to backend/data/ on the host. Stop the host Spring Boot process before starting the Docker backend; H2 cannot safely share its database file between two application processes.

Before first startup or risky changes, make a timestamped copy of backend/data/bidglass.mv.db while the backend is stopped. Also copy any other bidglass* database files if present. For example:

    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    Copy-Item .\backend\data\bidglass.mv.db ".\backend\data\backup-bidglass-$stamp.mv.db"

Restore only while both backend processes are stopped: copy the backup over backend/data/bidglass.mv.db. Never use docker compose down -v for normal shutdown.

## Logs, restart, and shutdown

    docker compose logs -f
    docker compose logs --tail=100 backend
    docker compose logs --tail=100 frontend
    docker compose restart
    docker compose down

docker compose down stops and removes containers/network but leaves the bind-mounted H2 files intact. docker compose restart tests persistence without deleting the database.

## Troubleshooting

- Missing secret files: run the setup script; it reports missing environment variable names without showing values.
- Backend unhealthy: run docker compose logs --tail=100 backend, confirm ports 8080 and 5173 are free, and check that the H2 file is writable.
- Google redirect mismatch: ensure the existing OAuth client allows http://localhost:8080/login/oauth2/code/google, then retry from the frontend Google button.
- Blank or 404 page after refresh: Nginx falls back to index.html for client-side routes; rebuild with docker compose build frontend.
- API or live updates fail: inspect backend and frontend logs. Nginx disables response buffering for /api/ to support SSE.
- Port conflict: stop the other service using 8080 or 5173 before starting Compose.

Do not share secrets/ or copy it into a source archive. Both secrets/ and .env.docker are ignored by Git and excluded from Docker build context.