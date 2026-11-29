# 02 — JAVA CONCEPT MAP (course portions -> code)
Tag format (mandatory): `// CONCEPT [P<n>: <topic>] — <why used here>`

## Portion 1 — GC, primitive arrays vs objects, static/final
| Topic | Implement in | Notes |
|---|---|---|
| static & final | `constants/AuctionConstants` (static final), `util/Metrics` (static counter + `static synchronized` increment), final fields in DTO/records | |
| Primitive arrays vs object overhead | `lab/MemoryLab`: `int[]` vs `Integer[]` of N elements; record used heap before/after | report ms + MB |
| JVM GC behaviour | `lab/GcDiagnostics`: `Runtime` total/free/max, `GarbageCollectorMXBean` count/time, optional `System.gc()` button (documented as a hint) | exposed at /api/admin/diagnostics |

## Portion 2 — Abstract classes, interfaces (default/static/private), dynamic dispatch
| Topic | Implement in |
|---|---|
| Abstract class | `domain/Auction`: abstract `validateBid(...)`, `applyBid(...)`, `resolveWinner()`, `isBidVisible()`; concrete shared fields/methods |
| Inheritance + overriding | `EnglishAuction`, `SealedBidAuction` |
| Interface default method | `contract/Biddable.canAcceptBids(now)` default |
| Interface static method | `Biddable.minimumNext(BigDecimal cur, BigDecimal inc)` static helper |
| Interface private method | private helper inside `Biddable` used by the default method |
| Dynamic Method Dispatch | `ClosingService` loops `List<Auction>` and calls `auction.resolveWinner()`; `BidService` calls `auction.validateBid()` on the Auction reference |

## Portion 3 — Custom exceptions, String vs StringBuilder
| Topic | Implement in |
|---|---|
| User-defined exceptions | `exception/*` (base `AuctionException extends RuntimeException`; subclasses carry `code`), mapped in `GlobalExceptionHandler`; `InvalidImportDataException` carries line number |
| try/catch/finally, throw vs throws | `ImportService` (finally closes stream), `BidService` |
| StringBuilder | `util/AuditLogFormatter` (build audit lines), CSV export, notification message building |
| String vs StringBuilder performance | `lab/StringLab`: concatenation in loop vs StringBuilder for N lines; tokenization of CSV line with `split` vs `StringTokenizer` vs manual char scan |

## Portion 4 — Multithreading, buffered I/O, enums, wrappers
| Topic | Implement in |
|---|---|
| Thread synchronization | `BidService` (`synchronized` per-auction lock), `Metrics.incrementBids()` (`static synchronized`), `RaceConditionDemo` (unsafe vs synchronized counter) |
| Thread creation | `AuctionClosingScheduler` (extends Thread or Runnable + named Thread), `BidSimulator` bot threads |
| join() | `BidSimulator` joins all bots then reports; scheduler shutdown joins with timeout |
| Thread priorities | simulator bots get MIN/NORM/MAX priority; scheduler MAX; document that priority is a scheduler hint |
| BufferedInputStream vs FileInputStream | `service/ImportService` reads CSV via `BufferedInputStream`; `lab/IoLab` times unbuffered byte-by-byte `FileInputStream` vs `BufferedInputStream` vs buffer sizes (1 KB, 8 KB, 64 KB) on a generated file (`reference/seed/generate_bids_csv.py`) |
| Enums | `AuctionStatus`, `AuctionType`, `Role`, `NotificationType` (enum with fields, constructor, method e.g. `NotificationType.template()`), `switch` on enum |
| Wrapper classes, autoboxing/unboxing | `util/BidStatistics`: `List<Integer>/List<Double>` stats, `Integer.parseInt/valueOf/intValue`; `lab` experiment comparing boxed vs primitive summation |

## Portion 5 — Generics, Collections
| Topic | Implement in |
|---|---|
| Generic class `<K, V>` | `util/TimedCache<K,V>` (leaderboard/auction snapshot cache with TTL); `ApiResponse<T>`; `concurrency/KeyedLockRegistry<K>` |
| ArrayList | bid lists, DTO lists |
| LinkedList / Deque | bounded "recent activity" feed (addFirst/removeLast) |
| HashSet vs TreeSet | unique bidders per auction (HashSet); sorted leaderboard of bidders (TreeSet with Comparator) |
| HashMap vs TreeMap | id lookups (HashMap); bids by amount (TreeMap: `floorEntry`, `lastEntry`) |
| Iterator | explicit `Iterator` loop with `remove()` in cache expiry and notification cleanup |
| Collections benchmarking | `lab/CollectionsLab`: ArrayList vs LinkedList (insert/get/iterate), HashSet vs TreeSet, HashMap vs TreeMap for N=10k/100k/1M; warm-up + 5 runs, report mean/stddev |

## Lab output format (all experiments)
`{experiment, n, runs, rows:[{variant, meanMs, stdDevMs, minMs, maxMs, extra}], jvm:{version, heapMaxMb}}`; frontend `BenchmarkLab` page renders it as a glass table + simple bar chart (plain SVG/CSS, no chart library). Add a note on-page: results depend on hardware/JIT warm-up.
