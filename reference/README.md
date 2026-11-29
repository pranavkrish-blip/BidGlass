# Reference Assets (`reference/`)

Generated supporting assets for BidGlass, following `docs/01_ARCHITECTURE.md` and `docs/03_DESIGN_SPEC.md`. Note: `docs/` remains authoritative if anything conflicts.

| File | Purpose | Consumed in Codex Phase |
|---|---|---|
| `reference/design/liquid-glass.css` | Complete liquid-glass stylesheet (tokens, blobs, glass recipe, Bid Lens refraction, components, responsive breakpoints, accessibility fallbacks) | Phase 6 (Frontend foundation) |
| `reference/design/GlassFilters.jsx` | Hidden SVG `<filter id="lens">` and `<filter id="noise">` definitions rendered once in `App.jsx` | Phase 6 (Frontend foundation) |
| `reference/seed/auctions.json` | 18 seed auctions across 6 categories (14 `ENGLISH`, 4 `SEALED_BID`, relative start/end times) | Phase 3 (SeedLoader) |
| `reference/seed/users.json` | 1 dev admin (`admin@bidglass.local`) + 5 dev users | Phase 3 (SeedLoader) |
| `reference/seed/generate_bids_csv.py` | Standard-library Python generator for up to 1M synthetic bids (`bids_large.csv`) | Phase 5 (Benchmark Lab / IoLab) |
| `reference/seed/items-import-sample.csv` | 10-row sample CSV for admin importer (includes 2 deliberately invalid rows for testing) | Phase 4 (Admin CSV import & tests) |
| `reference/api/openapi.yaml` | Full OpenAPI 3.0.3 contract for every REST & SSE endpoint | Phases 2–5 & 8 (API verification) |
| `reference/qa/test-scenarios.md` | 35 Given/When/Then scenarios + 15-item manual UI QA checklist | Phase 8 (Hardening & QA) |
| `reference/ui/copy.json` | User-facing UI copy, error messages, and notification templates | Phases 6–7 (Frontend components & pages) |
