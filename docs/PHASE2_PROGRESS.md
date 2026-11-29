# BidGlass Phase 2 Progress — Wave 0

Updated: 2026-11-28. Scope: GPT-owned Wave 0 packages WP-01 through WP-06 only. The implementation-plan DOCX supplied with the request was used because `docs/BidGlass_Phase2_Implementation_Plan.md` is not present. `docs/05_STATUS_REPORT_PROMPT.md` is also absent; docs/00–04 and `AGENTS.md` were read.

| WP | status | evidence |
|---|---|---|
| WP-01 | complete | Default `dev` profile keeps H2 file storage and demo seeds; `prod` requires PostgreSQL settings, ≥32-character JWT secret, admin emails and CORS origins, disables demo seeding/H2 console; production configuration fails fast; `/actuator/health` is public; public winner name masked. `ProductionConfigurationCheckTest` and `Phase2Wave0AcceptanceTest` cover checks and privacy. |
| WP-02 | partial — local PostgreSQL runtime unavailable | Flyway V1 baseline migration, `ddl-auto: validate`, PostgreSQL runtime + Flyway database module, and `compose.db.yml` added. Fresh in-memory H2 migrated and Hibernate validated during Java 17 app startup and test suite. Docker is not installed in this environment, so a real PostgreSQL startup/migration could not be exercised. |
| WP-03 | complete | Delete-with-bids returns 409; springdoc/OpenAPI generated from controllers/DTOs; response annotations document 201 bid/register and 409 bid/delete cases. Generated JSON replaces the hand-maintained YAML under `reference/api/`. Runtime OpenAPI acceptance test verifies API paths; live generated JSON has 40 paths and documents 201 for registration/bids and 409 for bid conflicts/deletion. |
| WP-04 | complete | TimedCache TTL/expiry, trending snapshot cache, TreeSet leaderboard, TreeMap bid-range statistics, and explicit Iterator expiry/notification cleanup are present and tagged. `TimedCacheTest` and the acceptance suite pass; `docs/CONCEPT_INDEX.md` regenerated with 110 source references. |
| WP-05 | complete | Added valid reference CSV fixture and import test; added auction edit, notification read/read-all, auto-bid cancel, losing-bid notice and acceptance coverage. Frontend has 15 passing tests, including auth gating, bid error state and sealed-bid privacy. Captured all six Admin Lab JSON results and README in `docs/lab-results/`; added CSV export. |
| WP-06 | complete | Upgraded Vite 8.4.0, Vitest 5.1.2, `@vitejs/plugin-react` 6.3.0 and React Router DOM 7.18.7; these major upgrades are recorded in `docs/ASSUMPTIONS.md`. `npm audit` reports zero vulnerabilities; production build and frontend tests pass. Node 22.12+ is required. |

## Verification evidence

- Backend: `JAVA_HOME=<temporary Microsoft OpenJDK 17.0.21.1>; mvn -q clean test` — 36 tests, 0 failures, 0 errors, 0 skipped (2026-11-28).
- Frontend: `npm test` — 15 tests passed.
- Frontend: `npm run build` — Vite 8.4.0 production build passed.
- Dependencies: `npm audit --json` — 0 vulnerabilities.
- Lab artifacts: `collections.json`, `strings.json`, `io.json`, `memory.json`, `race.json`, `simulate.json`, plus `README.md`; captured through authenticated local admin APIs on Microsoft OpenJDK 17.0.21.1 / Windows 11 with isolated in-memory H2.
- Docker / PostgreSQL: not verified because `docker` is unavailable.
- Git: no repository metadata exists in the BidGlass project directory. The plan lists Git initialization as a human prerequisite; no repository was initialized and no commit was created.

Wave 0 is complete except for the environment-dependent PostgreSQL runtime acceptance check. No Wave 1 packages were started.
