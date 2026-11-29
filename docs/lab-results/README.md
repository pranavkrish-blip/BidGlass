# BidGlass Benchmark Lab — Wave 0 sample run

Captured from the running BidGlass application through its authenticated Admin Benchmark Lab REST endpoints. These are machine-specific demonstration measurements, not generalized performance claims.

- Runtime: Microsoft OpenJDK 17.0.21.1 (Java 17)
- OS: Windows 11 (runtime reported OS description)
- Database: isolated in-memory H2; seeded development dataset
- API: local Spring Boot server at `http://localhost:8092`
- Endpoint parameters are recorded in each JSON file.
- Each JSON preserves the returned result and capture timestamp. Re-run on the target deployment hardware before citing numbers in the paper.

Files: `collections.json`, `strings.json`, `io.json`, `memory.json`, `race.json`, and `simulate.json`.
