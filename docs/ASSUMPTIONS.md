# BidGlass — Assumptions Log

Recorded per `docs/00_CODEX_MASTER_PROMPT.md` section 0 when specifications allow multiple simple choices:

1. **Currency**: Default currency is INR (`₹`), formatted with 2 decimal places using `BigDecimal` on the backend and `VITE_CURRENCY` (default `₹`) on the frontend.
2. **CSV Import Row Timing**: `reference/seed/items-import-sample.csv` uses `startsInMinutes` and `endsInMinutes` relative offsets (matching `auctions.json`), so `ImportService` interprets them relative to import time (`Instant.now()`). If a row uses `startsInMinutes <= 0`, its initial status becomes `LIVE`; if `> 0`, `SCHEDULED`.
3. **Seed Data Loading**: `SeedLoader` checks `UserRepository.count() == 0` and `AuctionRepository.count() == 0` on startup before loading `reference/seed/users.json` and `reference/seed/auctions.json`, falling back to 12 in-code sample auctions if the JSON files are absent.
4. **Google OAuth Optionality**: When `GOOGLE_CLIENT_ID` / `VITE_GOOGLE_CLIENT_ID` is empty, the Google Sign-In button is hidden on the UI and `POST /api/auth/google` returns `400 VALIDATION_ERROR` explaining Google login is not configured.
5. **Login Rate Limiting**: A simple in-memory `ConcurrentHashMap<String, AttemptInfo>` tracks failed login attempts per IP/email (e.g. 10 failures within 5 minutes triggers temporary lock) to satisfy security hygiene without external dependencies.
6. **Sealed-Bid `currentPrice` Display**: For `SEALED_BID` auctions while `LIVE`, `currentPrice` in public DTOs stays equal to `startPrice` (or hidden), and `bidCount` is returned instead of individual bid amounts. Once `ENDED`, the winning bid amount becomes the final `currentPrice` and `winnerId` is populated.
7. **Admin CSV Import Atomicity**: `ImportService` validates all rows before persisting (or runs in a single transaction) so a CSV containing an invalid row rejects cleanly with `InvalidImportDataException` reporting the offending line number.
8. **Lab Experiment Bounds**: `CollectionsLab`, `StringLab`, `IoLab`, and `MemoryLab` cap input sizes `N` safely (e.g. up to 1,000,000 for collections/strings where safe, smaller cap for byte-by-byte unbuffered `FileInputStream` so HTTP requests don't time out) while documenting exact sizes in the response.

9. **Wave 0 production configuration**: `dev` remains the default local profile with H2 file storage and demo seed data. Production explicitly activates `prod`, uses PostgreSQL via `DB_URL`/`DB_USER`/`DB_PASSWORD`, disables demo seeding, and fails fast unless JWT secret, admin email(s), and CORS origins are supplied.
10. **Wave 0 benchmark evidence**: the six Admin Benchmark Lab runs were captured on Microsoft OpenJDK 17.0.21.1 and Windows against isolated in-memory H2; values are machine-specific examples and must be rerun on final deployment hardware before research claims are made.
11. **Wave 0 frontend dependency security**: the vulnerable Vite/Vitest/React Router toolchain was upgraded to exact current security-fixed releases (Vite 8.4.0, Vitest 5.1.2, `@vitejs/plugin-react` 6.3.0, React Router DOM 7.18.7). These are major-version upgrades documented here; they pass the current build and test suite and `npm audit` reports zero findings. Node 22.12+ is required by this toolchain.

12. **Brand update**: Use the supplied shield-and-gavel artwork as the BidGlass mark; remove the source checkerboard to provide a transparent background. The black logo sits within the established white, peach, and black theme.
