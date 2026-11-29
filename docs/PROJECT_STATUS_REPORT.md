# BidGlass Project Status Report

**Audit date:** 28 November 2026  
**Repository audited:** `C:\Users\prana\.gemini\antigravity\scratch\bidglass-auction`  
**Method:** Static review, clean backend test run, isolated frontend install/build/test, isolated in-memory backend + Vite startup, and HTTP/SSE flow checks. No source code was changed.  
**Evidence labels:** VERIFIED-RUN = directly executed; VERIFIED-CODE = source/spec reviewed only; NOT-VERIFIED = could not check.

## 1. Executive summary

| Finding | Evidence |
|---|---|
| Estimated completeness: **about 82%**. Core app flows, seeded data, bid rules, admin tools, SSE, auto-bid, watchlist, and demo bots are implemented and were exercised. Remaining gap weight is driven by the Java 17 runtime mismatch, disabled Google login, contract drift, UI/photo/design differences, no real 375 px visual pass, and no production deployment validation. This is an engineering estimate, not a measured metric. | VERIFIED-RUN / VERIFIED-CODE |
| Passed: backend clean tests (16/16), frontend tests (3/3), production Vite build, isolated startup, email auth, auction list/detail, bidding, admin create/close, notifications, anti-sniping, and both user and auction SSE. | VERIFIED-RUN |
| Top problems: Java 26 used while Java 17 is specified; Google login is unconfigured; OpenAPI is stale/inaccurate in several payload/status details; the required 375 px visual QA was not run; many auction images/credits are missing or mismatched; npm audit reports 7 vulnerabilities. | VERIFIED-RUN / VERIFIED-CODE |
| The current isolated run used API port **8081**, frontend port **5173**, and in-memory H2. It did not validate the normal file-backed database or a deployable production environment. | VERIFIED-RUN |

## 2. Environment and how to run

### Environment

| Item | Observed value | Evidence |
|---|---|---|
| OS | Windows 11, amd64 (Maven reports version 10.0) | VERIFIED-RUN |
| Java | Oracle Java `26.0.2.1`; project targets Java 17 | VERIFIED-RUN / VERIFIED-CODE |
| Maven | `3.10.0` | VERIFIED-RUN |
| Node / npm | Node `v24.21.0`; npm `11.19.0` | VERIFIED-RUN |
| Database used in audit | H2 in-memory on isolated backend; configured default is H2 file `./data/bidglass` | VERIFIED-RUN / VERIFIED-CODE |
| Backend configured environment names | `ADMIN_EMAILS`, `APP_CORS_ORIGINS`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DEMO_MODE`, `GOOGLE_CLIENT_ID`, `JWT_SECRET`: unset in process environment; `.env.example` documents them. | VERIFIED-RUN / VERIFIED-CODE |
| Frontend configured names | `VITE_API_BASE_URL`, `VITE_CURRENCY`, `VITE_GOOGLE_CLIENT_ID`: unset in process environment; frontend `.env.development`/`.env.liveserver` files provide API URL and currency. | VERIFIED-RUN / VERIFIED-CODE |
| `GOOGLE_CLIENT_ID` | Not configured. Google auth endpoint returned HTTP 400 with a not-configured response. | VERIFIED-RUN |
| `PEXELS_API_KEY` | Not configured; current photo pipeline uses Wikimedia Commons/local files, so Pexels is not required for the app’s present runtime. | VERIFIED-RUN / VERIFIED-CODE |
| User-facing sign-in | Email/password is available. Google button is conditional on client ID and unavailable in this environment. | VERIFIED-RUN / VERIFIED-CODE |

### Local run commands

Run these in two PowerShell terminals from the repository root. These are the documented development commands; the test run itself used Java 26 and an isolated in-memory DB.

```powershell
# Terminal 1
cd C:\Users\prana\.gemini\antigravity\scratch\bidglass-auction\backend
$env:JAVA_HOME = 'C:\path\to\jdk-17'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
mvn spring-boot:run
```

```powershell
# Terminal 2
cd C:\Users\prana\.gemini\antigravity\scratch\bidglass-auction\frontend
npm ci
npm run dev
```

Open `http://localhost:5173/`; backend default is `http://localhost:8080/`. Configure backend environment variables as needed using `backend/.env.example`; Spring Boot does not automatically load arbitrary `.env` files unless the project’s launcher loads them. The frontend has `.env.development` and `.env.liveserver` files. Do not place secrets in source files.

Seeded admin access is documented for development, but the credential is deliberately masked here: `admin@bidglass.local` / `***`. Change development credentials before any shared or online deployment. The app’s dev configuration/seed path contains fallback credentials and a development JWT secret fallback. **Do not use the checked-in development defaults in production.** VERIFIED-CODE.

The audit’s isolated servers were started on API `8081` and UI `5173`, with `DB_URL=jdbc:h2:mem:bidglass_audit;DB_CLOSE_DELAY=-1`. The backend logged successful Tomcat startup, H2 in-memory initialization, and loading both seed JSON files. Vite returned HTTP 200. The audit-owned sessions should be stopped after report generation; no persistent H2 data was mutated. VERIFIED-RUN.

Historical startup issue: a previous attempt to start the file-backed database failed because the H2 MVStore file was locked (`Database may be already in use` / `The file is locked`). On this audit, ports 5173 and 8080 were initially refusing connections, so that historical lock was **not reproduced**. Keep only one backend process pointed at the same H2 file. VERIFIED-RUN (historical log); NOT-VERIFIED (current reproducibility).

## 3. Build and test results

| Command | Result | Details | Evidence |
|---|---|---|---|
| `cd backend; mvn -q clean test` | PASS | 8 suites, 16 tests, 0 failures, 0 errors, 0 skipped. | VERIFIED-RUN |
| `cd frontend; npm ci` | PASS | Run in a temporary copy to avoid altering the live app’s `node_modules`; 216 packages added. npm reported 7 vulnerabilities: 4 moderate, 1 high, 2 critical. | VERIFIED-RUN |
| `cd frontend; npm run build` | PASS | Vite 5.4.21; 77 modules; CSS 28.82 kB, JS 254.95 kB. | VERIFIED-RUN |
| `cd frontend; npm test` | PASS | 1 test file, 3 tests passed. | VERIFIED-RUN |
| `npm audit --json` | FINDINGS | 7 vulnerabilities. Direct affected packages include `vite`, `vitest`, and `react-router-dom`; several suggested fixes require major-version upgrades. No `npm audit fix` was run. | VERIFIED-RUN |

Warnings: backend test/start logs included Spring Security’s generated development-password warning, Commons Logging discovery, ByteBuddy/JDK dynamic-agent warnings, and Java 26 restricted native-access warnings. The generated password value is omitted. Frontend tests emitted React Router v7 future-flag warnings; install warned that `whatwg-encoding` is deprecated and esbuild’s install script was not covered by the package allowlist. VERIFIED-RUN.

## 4. Feature status

Every requirement row carries an evidence tag. Status is limited to DONE, PARTIAL, BROKEN, or MISSING.

| ID | Requirement | Status | Evidence | Where | Notes |
|---|---|---|---|---|---|
| F01 | Email register/login and session cookie | DONE | VERIFIED-RUN | `AuthController`, `AuthService`, `/api/auth/register`, `/api/auth/login` | Register/login succeeded; session `me` worked; logout cleared session. |
| F02 | Google sign-in | PARTIAL | VERIFIED-RUN | `/api/auth/google`, `GoogleTokenVerifier`, frontend Login | Endpoint returned HTTP 400 because client ID is unconfigured; not a code-path verification of a real Google token. |
| F03 | Logout and current-user endpoint | DONE | VERIFIED-RUN | `/api/auth/logout`, `/api/auth/me` | `me` returned 401 anonymously, 200 after login, 401 after logout. |
| F04 | Role protection (USER/ADMIN) | DONE | VERIFIED-RUN | `SecurityConfig`, `@PreAuthorize` controllers | Anonymous bid rejected 401; admin bid rejected 403; admin route flow succeeded. |
| F05 | English auction bidding, first bid and minimum increment | DONE | VERIFIED-RUN | `EnglishAuction`, `BidService` | First bid at start price succeeded; below increment rejected 400; valid next bid succeeded 201. |
| F06 | Prevent bidder raising own bid | DONE | VERIFIED-RUN | `BidService` | Same bidder’s follow-up bid rejected 400. |
| F07 | Admin cannot bid | DONE | VERIFIED-RUN | `BidService`, role check | Admin bid rejected 403. |
| F08 | Concurrent bidding serialization | DONE | VERIFIED-RUN | `KeyedLockRegistry`, `BidService`, `BidServiceConcurrencyTest` | Automated 50-thread test passed. |
| F09 | Sealed bid privacy before close | DONE | VERIFIED-RUN | `SealedBidAuction`, auction DTOs, bid endpoints | Public list/detail exposed no leader and start price; sealed bid list did not reveal amounts pre-close; after close history was visible. |
| F10 | Anti-sniping extension | DONE | VERIFIED-RUN | `BidService`, SSE | Bid with 45 seconds remaining extended end time by at least 120 seconds. |
| F11 | Close auction / resolve winner | DONE | VERIFIED-RUN | `ClosingService`, admin close endpoint | Admin close succeeded; winner visible after close. |
| F12 | Delete auction with bids rejected | PARTIAL | VERIFIED-RUN | `AdminController`, delete route | Correctly rejected, but actual status was 400 while OpenAPI says 409. |
| F13 | Outbid and won notification creation | DONE | VERIFIED-RUN | `NotificationService`, notification endpoints | Outbid/won records created on exercised close/bid flow; notification stream emitted NOTIFICATION. |
| F14 | Lost notification | PARTIAL | VERIFIED-CODE | `ClosingService`, `NotificationService` | Seed lifecycle and close logic support lost notices; no isolated live losing-user close scenario was separately observed. |
| F15 | Notification bell/toasts and read actions | PARTIAL | VERIFIED-CODE | `NotificationBell`, `ToastHost`, Notifications page | Components and API calls exist; browser interaction and accessibility were not tested. |
| F16 | Auction SSE | DONE | VERIFIED-RUN | `/api/auctions/{id}/stream`, `EventPublisher` | Separate HTTP client received `BID_PLACED`; EXTENDED/CLOSED event logic was exercised/observed in code. |
| F17 | User notification SSE | DONE | VERIFIED-RUN | `/api/me/notifications/stream` | Separate authenticated client received `NOTIFICATION` on outbid. |
| F18 | Admin create/edit/close/delete | PARTIAL | VERIFIED-RUN / VERIFIED-CODE | `AdminController`, admin pages | Create, close, and both delete cases tested. Edit path is present in code but not separately exercised. |
| F19 | CSV import with sample | PARTIAL | VERIFIED-RUN | `/api/admin/auctions/import`, `ImportService`, `items-import-sample.csv` | Invalid sample rejected atomically at line 8 because start price is negative. A valid CSV import unit test passes; this sample is not a successful import fixture. |
| F20 | Admin users page | PARTIAL | VERIFIED-CODE | `AdminController`, `Users.jsx` | Endpoint/page present; browser workflow not run. |
| F21 | Benchmark Lab experiments | PARTIAL | VERIFIED-RUN / VERIFIED-CODE | `/api/admin/lab/*`, `BenchmarkLab.jsx`, lab classes | Collections experiment endpoint returned structured 200; all six experiments not run live; no real paper numbers. |
| F22 | Diagnostics | DONE | VERIFIED-RUN | `/api/admin/diagnostics`, `Diagnostics.jsx` | Endpoint returned 200 structured diagnostics. |
| F23 | User pages (Home, detail, My Bids, notifications, login/register, watchlist) | PARTIAL | VERIFIED-RUN / VERIFIED-CODE | `frontend/src/pages` | API list/detail, auth and watchlist endpoints were exercised. No full browser QA for every page. |
| F24 | Admin pages | PARTIAL | VERIFIED-CODE | `frontend/src/pages/admin` | Dashboard, forms, management, imports, users, lab, diagnostics code exists; not all browser flows visually checked. |
| F25 | Seed inventory count | PARTIAL | VERIFIED-RUN / VERIFIED-CODE | `reference/seed/auctions*.json`, `SeedLoader` | 18 + 21 = 39 seeded auctions, while enhancement doc states 33. This is a specification inconsistency. |
| F26 | Ended history / ending soon / scheduled seed mix | PARTIAL | VERIFIED-RUN | SeedLoader and isolated `GET /api/auctions` | Clean startup returned 39 items: 30 LIVE, 8 ENDING_SOON (overlapping live), 5 ENDED, 4 SCHEDULED. Thresholds for ended/ending-soon are met; enhancement’s exact “3 live / 2 scheduled” counts are not. Counts change with time and scheduler. |
| F27 | Local auction photos and title matching | PARTIAL | VERIFIED-CODE | `frontend/public/auction-images`, `auctionPhotos.js`, `AuctionPhoto.jsx` | 51 local image files exist. Audit of filenames/credits and source mapping found primary image gaps and mismatches (see §8). Placeholder fallback exists. |
| F28 | Photo credits | PARTIAL | VERIFIED-CODE | `reference/seed/photo-credits.json` | Metadata covers 12 slug groups, fewer than the 39 seeded auction slugs; many source assets lack corresponding credit records. |
| F29 | Activity feed and demo bots | DONE | VERIFIED-RUN | `/api/activity/*`, `/api/admin/demo/*`, `ActivityTicker` | Recent activity/stream returned 200 and activity event received; demo start/status/stop transitioned as expected. |
| F30 | Watchlist | DONE | VERIFIED-RUN | `/api/me/watchlist`, `Watchlist.jsx` | Add, list, remove succeeded. |
| F31 | Viewer count | PARTIAL | VERIFIED-CODE | `EventPublisher`, auction stream | VIEWERS/CONNECTED events are emitted in implementation; count accuracy and multi-browser UI display not manually checked. |
| F32 | Auto-bid | DONE | VERIFIED-RUN | `/api/me/auctions/{id}/autobid`, `BidSimulator` | Configure placed opening bid; manual challenger at minimum increment was countered. |
| F33 | Leaderboard | PARTIAL | VERIFIED-RUN | `/api/leaderboard`, `Leaderboard.jsx` | Endpoint returned 200; ranking correctness and UI were not independently checked. |
| F34 | Related auctions | PARTIAL | VERIFIED-RUN / VERIFIED-CODE | `/api/auctions/{id}/related`, detail page | Route exists and returned 200; visual layout not inspected. |
| F35 | Sparkline | PARTIAL | VERIFIED-CODE | Home/detail components | Code review indicates present; no data accuracy or visual run check. |
| F36 | Quick-bid chips | PARTIAL | VERIFIED-CODE | `BidPanel.jsx` | Controls present, not browser-clicked. |
| F37 | Gallery/lightbox | PARTIAL | VERIFIED-CODE | `AuctionGallery.jsx` | Keyboard/listener and controls exist; browser interaction and image accuracy not validated end-to-end. |
| F38 | Win confetti | PARTIAL | VERIFIED-CODE | `AuctionDetail.jsx` | Component markup exists; winning browser state not tested. |
| F39 | Search suggestions | PARTIAL | VERIFIED-CODE | `Home.jsx` | Source contains suggestion behavior; no browser interaction test. |
| F40 | Recently viewed | PARTIAL | VERIFIED-CODE | Home/detail pages | Local-storage wiring present; browser persistence not tested. |

## 5. API coverage

Result notes are from isolated HTTP calls where marked. “Not called” means code/spec review only, not a failure.

| Method and path | Implemented? | Tested? | Result / contract notes | Evidence |
|---|---|---|---|---|
| POST `/api/auth/register` | Yes | Yes | 201; JSON user and session cookie | VERIFIED-RUN |
| POST `/api/auth/login` | Yes | Yes | 200; cookie issued | VERIFIED-RUN |
| POST `/api/auth/google` | Yes | Yes | 400 when provider client ID is not configured | VERIFIED-RUN |
| POST `/api/auth/logout` | Yes | Yes | 200; cookie cleared | VERIFIED-RUN |
| GET `/api/auth/me` | Yes | Yes | 401 anonymous; 200 authenticated | VERIFIED-RUN |
| GET `/api/auctions` | Yes | Yes | 200, 39 seeded items; code supports `q/category/status/sort/page/size`; OpenAPI omits `sort` | VERIFIED-RUN / VERIFIED-CODE |
| GET `/api/auctions/{id}` | Yes | Yes | 200; sealed current price is start price before close, whereas spec says null | VERIFIED-RUN / VERIFIED-CODE |
| GET `/api/auctions/{id}/bids` | Yes | Yes | 200; sealed amounts hidden before close | VERIFIED-RUN |
| GET `/api/auctions/{id}/related` | Yes | Yes | 200; added route absent from OpenAPI | VERIFIED-RUN |
| POST `/api/auctions/{id}/bids` | Yes | Yes | 201 valid; 400 invalid; 401 anonymous; 403 admin | VERIFIED-RUN |
| GET `/api/auctions/{id}/stream` | Yes | Yes | 200; CONNECTED/VIEWERS/BID_PLACED observed; EXTENDED payload uses `endTime` while OpenAPI says `newEndTime`; sealed bid privacy is stricter than generic spec shape | VERIFIED-RUN / VERIFIED-CODE |
| GET `/api/me/bids` | Yes | No | Listed in architecture; not separately called | VERIFIED-CODE |
| GET `/api/me/watchlist` | Yes | Yes | 200; enhancement API not in original OpenAPI | VERIFIED-RUN |
| POST `/api/me/watchlist/{auctionId}` | Yes | Yes | 200; supports reminder query option | VERIFIED-RUN |
| DELETE `/api/me/watchlist/{auctionId}` | Yes | Yes | 200 | VERIFIED-RUN |
| GET `/api/me/notifications` | Yes | Yes | 200 when authenticated | VERIFIED-RUN |
| POST `/api/me/notifications/{id}/read` | Yes | No | Present in controller; not separately called | VERIFIED-CODE |
| POST `/api/me/notifications/read-all` | Yes | No | Present in controller; not separately called | VERIFIED-CODE |
| GET `/api/me/notifications/stream` | Yes | Yes | 200; NOTIFICATION event received | VERIFIED-RUN |
| PUT `/api/me/auctions/{id}/autobid` | Yes | Yes | 200; auto-bid opened at start price | VERIFIED-RUN |
| DELETE `/api/me/auctions/{id}/autobid` | Yes | No | Present in controller; not separately called | VERIFIED-CODE |
| POST `/api/admin/auctions` | Yes | Yes | 201 | VERIFIED-RUN |
| PUT `/api/admin/auctions/{id}` | Yes | No | Present in controller; not separately called | VERIFIED-CODE |
| POST `/api/admin/auctions/{id}/close` | Yes | Yes | 200 | VERIFIED-RUN |
| DELETE `/api/admin/auctions/{id}` | Yes | Yes | Empty auction 200; auction with bids 400, OpenAPI says 409 | VERIFIED-RUN |
| POST `/api/admin/auctions/import` | Yes | Yes | Invalid supplied sample 400 with line-specific validation; unit test covers valid import | VERIFIED-RUN |
| GET `/api/admin/users` | Yes | No | Route protected/admin page exists; not called | VERIFIED-CODE |
| GET `/api/admin/dashboard` | Yes | No | Exists in controller; omitted in OpenAPI | VERIFIED-CODE |
| GET `/api/admin/auctions/export` | Yes | No | Exists in controller; omitted in OpenAPI | VERIFIED-CODE |
| GET `/api/admin/demo/status` | Yes | Yes | 200; transitioned with demo start/stop | VERIFIED-RUN |
| POST `/api/admin/demo/start` | Yes | Yes | 200 | VERIFIED-RUN |
| POST `/api/admin/demo/stop` | Yes | Yes | 200 | VERIFIED-RUN |
| GET `/api/admin/diagnostics` | Yes | Yes | 200 structured JVM data | VERIFIED-RUN |
| POST `/api/admin/lab/collections` | Yes | Yes | 200 structured experiment output | VERIFIED-RUN |
| POST `/api/admin/lab/strings` | Yes | No | Lab controller takes query parameters; OpenAPI models JSON body | VERIFIED-CODE |
| POST `/api/admin/lab/io` | Yes | No | Same query/body contract mismatch | VERIFIED-CODE |
| POST `/api/admin/lab/memory` | Yes | No | Same query/body contract mismatch | VERIFIED-CODE |
| POST `/api/admin/lab/race` | Yes | No | Same query/body contract mismatch | VERIFIED-CODE |
| POST `/api/admin/lab/simulate` | Yes | No | Same query/body contract mismatch | VERIFIED-CODE |
| GET `/api/activity/recent` | Yes | Yes | 200 | VERIFIED-RUN |
| GET `/api/activity/stream` | Yes | Yes | 200; ACTIVITY event received | VERIFIED-RUN |
| GET `/api/leaderboard` | Yes | Yes | 200 | VERIFIED-RUN |

**Contract defects confirmed:** OpenAPI omits list `sort`; sealed detail nullability does not match implementation; `EXTENDED` event field is `endTime` rather than spec `newEndTime`; SSE payload schema is incomplete and does not distinguish sealed/public payload; delete-with-bids status is 400 rather than documented 409; lab request JSON schema conflicts with query-parameter implementation. Additional implemented routes listed above are missing from the OpenAPI document. VERIFIED-RUN / VERIFIED-CODE.

## 6. Java concept coverage

The concept map defines the expected work below. The concept index contains 108 entries, and source contains 108 `// CONCEPT [P1..P5: ...]` tags. A tag confirms an annotation exists; the “evidence” column distinguishes code review from live execution. Detailed per-line mapping can be generated from `docs/CONCEPT_INDEX.md`. VERIFIED-RUN / VERIFIED-CODE.

| Portion | Concept | Expected implementation | Coverage | Used by feature / evidence |
|---|---|---|---|---|
| P1 | static/final | AuctionConstants, Metrics, DTO final fields | Present/tagged | Constants/metrics in app; code reviewed. VERIFIED-CODE |
| P1 | primitive arrays vs object overhead | MemoryLab int[] vs Integer[] | Present/tagged | Lab class and endpoint reviewed; not run. VERIFIED-CODE |
| P1 | JVM GC behavior | GcDiagnostics / diagnostics endpoint | Present/tagged | Diagnostics endpoint returned 200. VERIFIED-RUN |
| P2 | abstract class | Auction | Present/tagged | Used by live English and sealed flows. VERIFIED-RUN |
| P2 | inheritance/overriding | EnglishAuction, SealedBidAuction | Present/tagged | Bidding and sealed privacy flows exercised. VERIFIED-RUN |
| P2 | interface default/static/private methods | Biddable, Closable | Present/tagged | Bid validation exercised; helper methods reviewed. VERIFIED-RUN / VERIFIED-CODE |
| P2 | dynamic method dispatch | ClosingService/BidService over Auction | Present/tagged | Close and bid flows exercise type-specific behavior. VERIFIED-RUN |
| P3 | custom exceptions | exception package, GlobalExceptionHandler | Present/tagged | Invalid bid/import response mappings exercised. VERIFIED-RUN |
| P3 | try/catch/finally, throw/throws | ImportService/BidService | Present/tagged | CSV import tests passed; invalid sample returned line error. VERIFIED-RUN |
| P3 | StringBuilder | AuditLogFormatter/export/notifications | Present/tagged | Code reviewed, no dedicated runtime check. VERIFIED-CODE |
| P3 | String vs StringBuilder benchmark | StringLab | Present/tagged | Not run in live lab. VERIFIED-CODE |
| P4 | synchronization | BidService, Metrics, RaceConditionDemo | Present/tagged | 50-thread bid test passed; race lab endpoint not run. VERIFIED-RUN / VERIFIED-CODE |
| P4 | thread creation, join, priorities | AuctionClosingScheduler, BidSimulator | Present/tagged | Demo bot lifecycle exercised; priorities are advisory JVM/OS hints. VERIFIED-RUN / VERIFIED-CODE |
| P4 | buffered vs unbuffered I/O | ImportService, IoLab | Present/tagged | Import path tested; benchmark not run. VERIFIED-RUN / VERIFIED-CODE |
| P4 | enums and switch | domain enums | Present/tagged | Code reviewed; auction types used in runtime flows. VERIFIED-RUN / VERIFIED-CODE |
| P4 | wrappers/autoboxing | BidStatistics, lab benchmark | Present/tagged | Code reviewed, benchmark not run. VERIFIED-CODE |
| P5 | generics | ApiResponse, KeyedLockRegistry; map expects TimedCache | PARTIAL | KeyedLockRegistry used in tested concurrency path; `TimedCache<K,V>` expectation was not found during review and is a concept-map deviation. VERIFIED-RUN / VERIFIED-CODE |
| P5 | ArrayList / LinkedList / Deque | bid lists and activity feed | Present/tagged | Activity stream and bidding exercised. VERIFIED-RUN |
| P5 | HashSet vs TreeSet | unique bidders / sorted leaderboard | PARTIAL | HashSet present; expected TreeSet leaderboard comparator was not confirmed; leaderboard endpoint works but implementation/data ordering requires follow-up. VERIFIED-RUN / VERIFIED-CODE |
| P5 | HashMap vs TreeMap | id lookup / bid amount map | PARTIAL | HashMap patterns present; expected TreeMap floor/last-entry logic was not confirmed. VERIFIED-CODE |
| P5 | Iterator removal | cache expiry/notification cleanup | PARTIAL | Expected explicit iterator pattern not confirmed in source scan. VERIFIED-CODE |
| P5 | collection benchmark | CollectionsLab | Present/tagged | Endpoint passed and output returned; all configured N/runs not recorded for paper. VERIFIED-RUN |

No source tag alone proves execution. Implementations not directly executed: MemoryLab, GcDiagnostics optional GC action, StringLab, IoLab, RaceConditionDemo, wrapper benchmark, and some collection variants. The documented `TimedCache<K,V>` and several specific collection contrasts need class-by-class reconciliation with the map. VERIFIED-CODE.

## 7. UI and design review

| Check | Finding | Evidence |
|---|---|---|
| Palette | Current CSS contains `#111111`, `#303030`, `#FFFFFF`, `#FFB58A`, `#FFC9A8`, `#FFE3D3`, `#9A330A`, and `#C2410C`. This diverges from `03_DESIGN_SPEC.md`’s indigo/violet/tide/coral palette, while aligning with the later `04_ENHANCEMENT_PROMPT.md` instruction to keep the white/peach/black direction. | VERIFIED-CODE |
| Glass surface | Liquid-glass tokens, background blobs/noise, backdrop filtering, and bid-lens filter implementation exist. Actual browser rendering quality not visually inspected in this audit. | VERIFIED-CODE |
| Bid Lens | `GlassFilters` and BidPanel use the SVG displacement filter; browser rendering and reduced-transparency mode were not visually checked. | VERIFIED-CODE |
| 375 px layout | No viewport screenshot or interaction run at 375 px; responsive CSS exists but the specific acceptance check remains open. | NOT-VERIFIED |
| Accessibility | Code contains labels/ARIA on key controls and reduced-motion CSS; keyboard-only navigation, focus visibility across all controls, contrast, screen reader announcements, and reduced-transparency behavior were not run. | VERIFIED-CODE / NOT-VERIFIED |
| Photos | `AuctionPhoto` has a placeholder fallback, not the documented category-specific SVG fallback. Several images do not appear title-matched; seven seed slugs lack a usable primary image by filename inventory. | VERIFIED-CODE |

## 8. Bugs and defects

| # | Severity | Area | Reproduction / expected | Actual | Error/log excerpt | Suspected files |
|---|---|---|---|---|---|---|
| 1 | High | Runtime compatibility | Run with specified Java 17 | This audit executed with Java 26; Java 17 runtime was not available/selected, so Java 17 startup compatibility remains unverified. | No failure reproduced; observed `java 26.0.2.1`. | Maven config, environment, README |
| 2 | High | Google auth configuration | Configure Google client ID and use real token | Not configured; endpoint rejected request. | `Google sign-in is not configured.` (HTTP 400) | `GoogleTokenVerifier`, `application.yml`, frontend env |
| 3 | High | Image matching/credits | Open seeded auction cards and verify title-accurate image and attribution | Inventory/source mapping shows mismatched external Commons subjects, and six extra auction slugs plus one primary slot lack a usable local image. Some credits absent. | No HTTP error; visual defect is wrong/missing content. | `auctionPhotos.js`, `auction-images`, `photo-credits.json`, `AuctionPhoto.jsx` |
| 4 | Medium | OpenAPI delete status | Delete an auction after bids; spec says 409 conflict | API returns 400. Flow is rejected, but client contract differs. | `HTTP 400` | `AdminController`, exception mapping, `openapi.yaml` |
| 5 | Medium | OpenAPI SSE contract | Compare event payloads to schema | EXTENDED actual uses `endTime`; schema says `newEndTime`; BID_PLACED/CLOSED shapes also differ; CONNECTED/VIEWERS are additional events. | No error; schema mismatch. | `EventPublisher`, `openapi.yaml` |
| 6 | Medium | Lab API schema | Send documented JSON body | Controller reads query params (`n`, `bytes`, `threads`, `bots`); schema documents request body. | No request failure reproduced; contract mismatch confirmed in code. | `LabController`, `openapi.yaml` |
| 7 | Medium | Java concept curriculum | Compare Portion 5 expected concepts with code | Expected TimedCache/TreeSet/TreeMap/explicit Iterator patterns were not confirmed in reviewed source, despite index tags elsewhere. | No runtime error; curriculum coverage gap. | `02_JAVA_CONCEPT_MAP.md`, utility/lab classes |
| 8 | Medium | Dependency security | Run `npm audit --json` | Seven advisories: 2 critical, 1 high, 4 moderate. Remediations include major upgrades. | Exact audit summary: `7 vulnerabilities (4 moderate, 1 high, 2 critical)` | `frontend/package-lock.json`, `package.json` |
| 9 | Medium | Deployment validation | Start with normal file H2 and deploy-like env | Only isolated memory DB app was started now. Historical file H2 startup logged a lock; not reproduced on this run. | `Database may be already in use` / `The file is locked` (historical). | `application.yml`, local launcher |
| 10 | Low | Seed documentation drift | Compare count requirement with seed files | 39 items supplied, enhancement doc says 33. | No runtime error. | `auctions.json`, `auctions-extra.json`, `04_ENHANCEMENT_PROMPT.md` |
| 11 | Low | Mobile QA | Test at 375 px | No viewport test performed. This is a verification gap, not a reproduced defect. | None. | responsive styles and page components |
| 12 | Low | External image URL policy | Import/use external image URL with network monitoring | Source accepts non-local external URLs from admin/import; this can hotlink despite docs’ local-only image rule. | Not executed with network interception. | `auctionPhotos.js`, `ImportService` |

Exact error excerpt from invalid sample import: `Line 8: Start price must be greater than 0 (found -500).` Command/action: isolated `POST /api/admin/auctions/import` using `reference/seed/items-import-sample.csv`; HTTP 400; auction count unchanged. This is correct validation, not a product defect. VERIFIED-RUN.

Security observations: authentication uses HttpOnly/SameSite=Lax cookie, BCrypt password hashing, role checks, and login rate limiting. Source includes development-only seed/fallback credentials and a JWT fallback; values are masked. No secrets are reproduced here. Before deployment, require explicit strong secrets and external provider configuration. VERIFIED-CODE.

## 9. Test gaps

| Gap | Why it matters | Evidence |
|---|---|---|
| Only 3 frontend automated tests in one file | Most page actions, errors, SSE reconnect, admin flows and responsive states have no automated coverage. | VERIFIED-RUN |
| No browser-driven 375 px pass | Responsive CSS alone does not prove layout or usability on a narrow phone. | NOT-VERIFIED |
| Google real-token flow untested | Client ID and provider credentials unavailable. | NOT-VERIFIED |
| All six benchmark experiments not run | Research data must come from actual UI/runtime runs; no paper figures can be inferred from source. | VERIFIED-RUN / NOT-VERIFIED |
| CSV sample is intentionally invalid at line 8 | Successful import of the exact sample cannot be used as acceptance evidence; valid fixture test passes separately. | VERIFIED-RUN |
| Edit, read/read-all notifications, auto-bid delete, related ranking and some admin screens not separately exercised | Endpoint/page presence does not prove full UI behavior. | VERIFIED-CODE |
| SSE multi-browser visual experience not opened in browser | HTTP clients proved event delivery; reconnect/backoff, display, and two-window interaction remain unverified. | VERIFIED-RUN / NOT-VERIFIED |
| No production packaging/deployment run | Vite dev server + Boot dev server are not production deployment validation. | NOT-VERIFIED |
| No tests were skipped in current Maven/frontend runs | No flaky/skipped cases observed in these runs; this does not prove absence in other environments. | VERIFIED-RUN |

## 10. Deviations and assumptions

| Spec/assumption | Implementation / observation | Evidence |
|---|---|---|
| `04_ENHANCEMENT_PROMPT.md` says 33 auctions | Seed files contain 39 total (18 + 21). | VERIFIED-CODE |
| Seed mix target says 3 live and 2 scheduled | Clean runtime showed 30 LIVE and 4 SCHEDULED; 8 ENDING_SOON overlap LIVE. | VERIFIED-RUN |
| `03_DESIGN_SPEC.md` specifies indigo/violet/tide/coral | Current CSS is black/white/peach, aligning with later enhancement prompt. | VERIFIED-CODE |
| Sealed detail contract says null current price before close | Runtime DTO uses start price and no leader; privacy of actual bid amounts remains intact. | VERIFIED-RUN / VERIFIED-CODE |
| API document models delete-with-bids as 409 | Runtime returns 400. | VERIFIED-RUN |
| API lab schema uses JSON request bodies | Controller receives query params. | VERIFIED-CODE |
| Local images/no external hotlinking | Source can accept arbitrary external image URL from admin/import; seed display maps local image assets with fallback. | VERIFIED-CODE |
| Java 17 target | Audit host executes Java 26; test pass does not prove Java 17 execution. | VERIFIED-RUN |
| Database is file backed by default | Audit server was isolated with in-memory H2 to avoid touching/locking user data. | VERIFIED-RUN |

## 11. Technical debt and cleanup candidates

| Candidate | Detail | Evidence |
|---|---|---|
| Dependency upgrades | Seven npm audit findings, including critical Vitest/tinypool advisories and high Vite advisory; review compatible upgrades and lockfile. | VERIFIED-RUN |
| API schema drift | Bring OpenAPI into agreement with controller query/body fields, SSE payload variants, added endpoints, and error status. | VERIFIED-CODE / VERIFIED-RUN |
| Runtime matrix | Verify CI/local with Java 17, and document supported JDK. | VERIFIED-RUN |
| Image source/credit manifest | Audit all 39 seed entries and files, replace wrong subject photos, ensure attribution per asset, make external URLs disallowed or explicitly proxy/cache them. | VERIFIED-CODE |
| Seed count authority | Pick 33 or 39 as intended and update requirements/fixtures. | VERIFIED-CODE |
| User data exposure review | Check detail DTO winner name and admin/user exports for PII minimization before public deployment. | VERIFIED-CODE; no exploit demonstrated |
| Local H2 lock handling | Avoid running multiple server instances against same file; consider external DB for deployment. | VERIFIED-RUN (historical) / VERIFIED-CODE |
| Frontend test breadth | Add component/API tests for bid errors, sealed privacy, auth gating, SSE, watchlist, auto-bid and admin CSV. | VERIFIED-RUN |
| Lab reproducibility | Capture exact parameters, JVM/runtime, warm-up and raw results; browser output alone is not a controlled experiment record. | VERIFIED-CODE |
| Image fallback | Replace textual generic placeholder with the required category-specific fallback and verify accessible alt text. | VERIFIED-CODE |

## 12. Remaining work ordered by priority

| Priority | Work not DONE | Effort | Likely files | Evidence |
|---|---|---:|---|---|
| P0 | Validate startup/build/test on Java 17 (or change declared target deliberately) and fix any incompatibility. | M | `backend/pom.xml`, local/CI setup | VERIFIED-RUN |
| P0 | Configure production `JWT_SECRET`, DB, CORS origins, admin identity and Google client ID; remove reliance on development fallbacks for deployment. | M | `application.yml`, auth/security config, env templates | VERIFIED-CODE |
| P1 | Correct OpenAPI: `sort`, sealed detail fields, SSE `endTime` and actual payloads, DELETE 400/409 decision, lab query/body schema, all enhancement routes. | M | `reference/api/openapi.yaml`, controllers/DTOs | VERIFIED-RUN / VERIFIED-CODE |
| P1 | Fix/replace mismatched photos; fill missing primary images and credits; enforce image URL policy; build category fallback. | L | `frontend/public/auction-images`, `photo-credits.json`, `auctionPhotos.js`, `ImportService`, `AuctionPhoto.jsx` | VERIFIED-CODE |
| P1 | Reconcile 33 vs 39 seed specification and required initial live/scheduled status mix. | S | seed JSON and `04_ENHANCEMENT_PROMPT.md` | VERIFIED-RUN / VERIFIED-CODE |
| P1 | Run manual browser QA at 375 px, focus/keyboard, reduced motion/transparency, full auth/bid/admin flows, and two windows for SSE. | M | frontend pages/components/CSS | NOT-VERIFIED |
| P1 | Run all six Admin Benchmark Lab experiments and save real raw outputs/environment details for paper analysis. | M | admin Lab page, `docs` paper | VERIFIED-RUN (only one lab endpoint run) |
| P1 | Add or execute missing tests for edit, notifications read/read-all, auto-bid cancel, losing bidder notice, CSV success via UI, and related/watchlist UI. | M | backend/frontend test trees | VERIFIED-RUN / VERIFIED-CODE |
| P1 | Review and update npm dependencies to remediate advisories without unreviewed major-version changes. | M | `frontend/package.json`, lockfile | VERIFIED-RUN |
| P2 | Check detail DTO and admin export for personal-data exposure; document intended public fields. | S | DTOs, controllers, OpenAPI | VERIFIED-CODE |
| P2 | Verify leaderboard ordering/cache/collection concept coverage and add missing `TimedCache`/TreeSet/TreeMap/Iterator examples if still course requirements. | M | utility/domain/lab classes, `02_JAVA_CONCEPT_MAP.md` | VERIFIED-CODE |
| P2 | Improve frontend automated coverage and make SSE UI resilient under reconnect/disconnect. | M | frontend tests, `useSSE.js` | VERIFIED-RUN / VERIFIED-CODE |
| P2 | Test production build served by a production server and deployment environment, not only Vite dev. | M | frontend/backend deployment configuration | NOT-VERIFIED |

## 13. File inventory

Repository tree (depth 4; generated dependency/build/data directories omitted):

```text
bidglass-auction/
  .vscode/                       editor tasks and launch settings
  backend/                       Spring Boot API, domain, security, services, tests
    src/main/java/com/bidglass/  application code (72 Java files)
    src/main/resources/          configuration and seed resources
    src/test/java/               backend test suites (8 test files)
  docs/                          project plan, architecture, concepts, design and reports
  frontend/                      React 18 + Vite UI and tests
    public/auction-images/        51 local image assets
    src/components/               16 JSX component files
    src/pages/                    17 JSX page files (including admin pages)
    src/App.test.jsx              frontend test file (3 tests)
  reference/                     OpenAPI, QA scenarios, copy, seeds, image credits
  scripts/                       seed/image/concept helper scripts
  .gitignore                     ignored files
  AGENTS.md                      project instructions
  GEMINI_PROMPT.md               project generation/reference instructions
  GEMINI_PROMPT_2_data_and_photos.md data and image instructions
  README.md                      project run/setup overview
  start-local.ps1                local startup helper
```

Counts observed: 72 main Java files; 16 JSX components; 17 JSX pages; 8 backend test files with 16 passing test cases; 1 frontend test file with 3 passing tests; 51 local auction image files. No `.git` repository metadata was present at the supplied project location during this audit. VERIFIED-RUN.

## 14. Open questions and limits

| Unknown | Why it could not be verified / what is needed | Evidence |
|---|---|---|
| Java 17 runtime result | Host selected Java 26. Run with an installed JDK 17 and repeat Maven tests/startup. | NOT-VERIFIED |
| Real Google sign-in | Requires valid configured `GOOGLE_CLIENT_ID` and browser token flow. | NOT-VERIFIED |
| 375 px visual/accessibility acceptance | Requires actual browser viewport interaction and screenshots; no visual browser pass performed. | NOT-VERIFIED |
| Production DB/deployment behavior | Current run intentionally used isolated in-memory H2; production DB/host/environment not provided. | NOT-VERIFIED |
| Paper result values | Need user to run all six experiments and provide raw numbers with selected sizes/runs and JVM metadata. | NOT-VERIFIED |
| Photo correctness for every auction | Static names/credits/source mapping reviewed; visual proof is still required for all cards and gallery images. | PARTIAL |
| Exact API behavior for endpoints marked “not called” | Controllers/spec reviewed; call each endpoint with role-appropriate fixtures for runtime confirmation. | NOT-VERIFIED |
| Prior H2 file-lock failure | Historical log existed; current service wasn’t running at audit start, so it could not be reproduced. | NOT-VERIFIED |

## Consistency check

- Feature matrix rows F01–F40 each include an evidence tag.
- Every confirmed broken contract/defect is listed in §8 with expected/actual behavior and reproduction or review basis.
- §12 includes all PARTIAL, BROKEN, and unverified feature/design/build items from §§4–7 that require action.
- No password, API key, JWT secret value, or generated security password is included; development credentials are masked.
- Sections partially filled: Java concept “genuinely used” classification is source-based for unexecuted labs; UI/accessibility/375 px review was not visually run; production deployment and provider login were not verified; only one of six live benchmark experiments was executed.

**REPORT COMPLETE**
