# 01 — ARCHITECTURE (BidGlass)

## 1. System overview (how the pieces connect)
```mermaid
flowchart LR
  U[User browser] -->|HTTPS| FE[React + Vite :5173]
  FE -->|/api via Vite proxy, cookies| BE[Spring Boot API :8080]
  FE -->|Google Identity button| G[Google OAuth]
  G -->|ID token| FE
  FE -->|POST /api/auth/google + ID token| BE
  BE -->|verify signature + audience| G
  BE -->|session JWT in HttpOnly cookie| FE
  BE <--> DB[(H2 file DB / PostgreSQL)]
  BE -->|SSE: bids, closes, notifications| FE
  SCH[Closing scheduler thread] --> BE
  ADM[Admin UI] -->|ROLE_ADMIN| BE
```

## 2. Secrets / keys: where each lives
| Name | Where | Public? | Purpose |
|---|---|---|---|
| GOOGLE_CLIENT_ID | backend env AND frontend `VITE_GOOGLE_CLIENT_ID` | Yes (not secret) | Google button + audience check. Create in Google Cloud Console -> APIs & Services -> Credentials -> OAuth client ID (Web). Authorized JS origin: http://localhost:5173 |
| GOOGLE_CLIENT_SECRET | backend env | YES | Spring Security OAuth2 authorization-code flow only; the Google ID-token flow needs only the client ID and verifies signatures with Google's public keys |
| JWT_SECRET | backend env only | NO | signs session JWT (>= 32 random chars) |
| ADMIN_EMAILS | backend env | NO | comma list of admin identities reserved from self-service registration and Google sign-in; provision production admins out of band |
| DB_URL / DB_USER / DB_PASSWORD | backend env | NO | default `jdbc:h2:file:./data/bidglass` |
| APP_CORS_ORIGINS | backend env | NO | production frontend origin(s) |
Ship `backend/.env.example` and `frontend/.env.example`; `.gitignore` must exclude `.env*` (not the examples), `data/`.

## 3. Auth sequence
```mermaid
sequenceDiagram
  participant B as Browser (React)
  participant G as Google
  participant S as Spring API
  participant D as DB
  B->>G: Click "Continue with Google"
  G-->>B: ID token (credential)
  B->>S: POST /api/auth/google {credential}
  S->>G: verify token (signature, aud, exp, verified email)
  S->>D: find by googleSub/email, else create USER; reject ADMIN identities
  S-->>B: 200 + Set-Cookie bg_session=JWT (HttpOnly, SameSite=Lax)
  B->>S: GET /api/auth/me (cookie)
  S-->>B: user {id,name,email,role,avatarUrl}
  B->>S: POST /api/auctions/42/bids {amount} (cookie)
  S-->>B: 201 or 4xx error JSON
```
Email login: POST /api/auth/register and /api/auth/login {email,password} -> same cookie. Registration always creates `USER`; configured admin identities require out-of-band provisioning and sign in with email/password.

## 4. Required file structure
```
auction-platform/
├─ AGENTS.md  README.md  .gitignore
├─ docs/            (these reference files + PLAN.md, ASSUMPTIONS.md, CONCEPT_INDEX.md)
├─ reference/       (Gemini outputs: design/ seed/ api/ qa/ ui/)
├─ scripts/concept-index.sh
├─ backend/
│  ├─ pom.xml  .env.example
│  └─ src/
│     ├─ main/resources/application.yml
│     ├─ main/java/com/bidglass/
│     │  ├─ BidGlassApplication.java
│     │  ├─ config/        SecurityConfig, WebConfig, SchedulingConfig, AppProperties, SeedLoader
│     │  ├─ constants/     AuctionConstants
│     │  ├─ domain/        Auction(abstract), EnglishAuction, SealedBidAuction, Bid, User, Notification
│     │  │  └─ enums/      AuctionStatus, AuctionType, Role, NotificationType
│     │  ├─ contract/      Biddable, Closable (interfaces: default/static/private methods)
│     │  ├─ exception/     AuctionException, InvalidBidException, AuctionClosedException,
│     │  │                 AuctionNotFoundException, UnauthorizedActionException,
│     │  │                 InvalidImportDataException, GlobalExceptionHandler
│     │  ├─ repository/    UserRepository, AuctionRepository, BidRepository, NotificationRepository
│     │  ├─ service/       AuthService, AuctionService, BidService, NotificationService,
│     │  │                 ClosingService, ImportService, EventPublisher (SSE hub)
│     │  ├─ concurrency/   KeyedLockRegistry<K>, AuctionClosingScheduler, BidSimulator, RaceConditionDemo
│     │  ├─ security/      JwtService, JwtAuthFilter, GoogleTokenVerifier
│     │  ├─ util/          ApiResponse<T>, TimedCache<K,V>, AuditLogFormatter, BidStatistics, Metrics
│     │  ├─ lab/           CollectionsLab, StringLab, IoLab, MemoryLab, GcDiagnostics
│     │  ├─ dto/           request/response records
│     │  └─ web/           AuthController, AuctionController, BidController, MeController,
│     │                    AdminController, LabController, StreamController
│     └─ test/java/com/bidglass/  EnglishAuctionTest, SealedBidAuctionTest, BidServiceConcurrencyTest,
│                                 ImportServiceTest, AuthControllerTest
└─ frontend/
   ├─ package.json  vite.config.js (proxy /api -> :8080)  index.html  .env.example
   └─ src/
      ├─ main.jsx  App.jsx
      ├─ api/client.js            fetch wrapper (credentials: 'include', error normalisation)
      ├─ auth/                    AuthContext.jsx, ProtectedRoute.jsx, AdminRoute.jsx
      ├─ hooks/                   useSSE.js, useCountdown.js, useToast.js
      ├─ components/              GlassFilters, Navbar, NotificationBell, ToastHost, AuctionCard, BidPanel,
      │                           Countdown, BidHistory, ConfirmModal, FormField, EmptyState, Skeleton, StatusBadge
      ├─ pages/                   Login, Register, Home, AuctionDetail, MyBids, Notifications, NotFound
      ├─ pages/admin/             Dashboard, AuctionForm, ManageAuctions, ImportItems, Users, BenchmarkLab, Diagnostics
      └─ styles/                  liquid-glass.css (tokens+components), app.css (layout)
```

## 5. Data model
- User(id, name, email UNIQUE, passwordHash NULL, googleSub NULL UNIQUE, role, avatarUrl, createdAt)
- Auction (SINGLE_TABLE inheritance, discriminator = type): id, title, description, category, imageUrl, startPrice, minIncrement, currentPrice, startTime, endTime, status, highestBidderId NULL, winnerId NULL, createdById, version(@Version)
- Bid(id, auctionId, bidderId, amount, placedAt)
- Notification(id, userId, type, message, auctionId NULL, read, createdAt)

## 6. API contract (all JSON; success wrapped as `ApiResponse<T> {success,data,message}`)
Error shape: `{timestamp,status,code,message,fieldErrors:[{field,message}]}`; codes: VALIDATION_ERROR, UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, INVALID_BID, AUCTION_CLOSED, IMPORT_INVALID, INTERNAL.
| Method & path | Role | Notes |
|---|---|---|
| POST /api/auth/register | public | {name,email,password(>=8)} |
| POST /api/auth/login | public | sets cookie |
| POST /api/auth/google | public | {credential} |
| POST /api/auth/logout | any | clears cookie |
| GET /api/auth/me | any | 401 if no session |
| GET /api/auctions | public | q, category, status(LIVE/ENDING_SOON/ENDED), page, size |
| GET /api/auctions/{id} | public | sealed: hides amounts |
| GET /api/auctions/{id}/bids | public | English only; sealed returns count only |
| POST /api/auctions/{id}/bids | USER | {amount} -> 201 |
| GET /api/auctions/{id}/stream | public | SSE events: BID_PLACED, EXTENDED, CLOSED |
| GET /api/me/bids | USER | with Winning/Outbid/Won/Lost |
| GET /api/me/notifications | USER | paged |
| POST /api/me/notifications/{id}/read, /read-all | USER | |
| GET /api/me/notifications/stream | USER | SSE |
| POST/PUT /api/admin/auctions, DELETE /api/admin/auctions/{id} | ADMIN | delete only if no bids |
| POST /api/admin/auctions/{id}/close | ADMIN | |
| POST /api/admin/auctions/import | ADMIN | multipart CSV, max 2 MB, columns in reference/seed/items-import-sample.csv |
| GET /api/admin/users | ADMIN | |
| GET /api/admin/diagnostics | ADMIN | heap, GC MXBeans, thread counts |
| POST /api/admin/lab/{collections|strings|io|memory|race|simulate} | ADMIN | returns timing tables |

## 7. Bid algorithm (BidService.placeBid)
1 get lock = KeyedLockRegistry.lockFor(auctionId) -> 2 synchronized(lock) -> 3 TransactionTemplate: load auction, auction.validateBid(...) (polymorphic; throws InvalidBidException/AuctionClosedException) -> save Bid -> auction.applyBid(bid) (polymorphic) -> anti-snipe extend (English) -> 4 after lock: publish SSE, create OUTBID notification for previous leader, update Metrics.
