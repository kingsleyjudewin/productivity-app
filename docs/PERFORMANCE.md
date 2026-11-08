# DAYZERO performance report (Phase 7)

## How to read the numbers
**No physical device, emulator, profiler, Macrobenchmark, Perfetto or JankStats run was possible in this environment.**
Every measurement below comes from JUnit/Robolectric tests on the development machine (host JVM + host SQLite). They are valid for
*relative* before/after comparison and for SQLite query plans. They are **not Vivo V30 latencies**, they carry run-to-run noise
(e.g. the same `setStatus` benchmark measured 0.98 ms in one full run and 0.16 ms in another), and nothing here proves a device target.
Raw outputs: `docs/perf/baseline/*.txt` (before) and `docs/perf/after/*.txt` (after). Reproduce: `gradle :app:testDebugUnitTest --tests 'com.dayzero.app.perf.*'`
(writes `app/build/perf/`). Dataset: 60,000 transactions, 20,000 tasks, 100,000 history rows, 6,400 usage rows (≈400 days at 150 payments/day, deliberately far above real use).

## What the profiling found, and what was changed
| # | Finding (evidence) | Change | Result (host) |
|---|---|---|---|
| 1 | Tasks tab loaded **every task ever created** on each change (`observeAll`, 20,000 rows, 45.8 ms, ~1.9 MB) and filtered in Kotlin | New `TaskDao.observeBoard`: unfinished tasks + tasks finished in today's window (same rule as `TaskBoard.build`) | 45.4 ms → 2.8 ms, 20,000 → 67 rows, ~1.9 MB → ~0.02 MB. Equivalence proven by `OptimizationRegressionTest` |
| 2 | `observeForDay` (Home + Tasks) used `OR`; plan was a full `index_tasks_deadline` scan (5.5 ms) | Rewritten as two disjoint branches; plan is now `SEARCH deadline range` + `SEARCH status` | 5.5 ms → 1.0 ms. Row order proven identical |
| 3 | History lists hydrated up to 1,000 rows and re-emitted all of them on every table change | Paging: `observePage` / `observeAllPage`, 100 per page, `LoadMoreEffect` near list end; filter change resets the page | History "All": 88 ms → 6.6 ms. Transactions "All": 54 ms → ~45 ms (see remaining bottlenecks) |
| 4 | First attempt at paging made the *All* range slower (57 ms): the planner walks the dayKey index row by row | Benchmarked, then routed the *All* filter to an unfiltered paged query | Regression found and avoided before shipping |
| 5 | `ScreenTimeEngine.refresh` rewrote every usage row on every pass (~every 20 s while the screen is on), each write invalidating the Home/Screen flows | Skip `upsert` when the row is unchanged | Proven by `refreshWithNothingNew_doesNotRewriteUsageRows` (SQL trigger counts real writes). Not timed |
| 6 | `engine.refresh()` was called from `viewModelScope` (main thread) on Home resume; it does a blocking `UsageStatsManager.queryEvents` binder call plus aggregation | `refresh()` now runs on `Dispatchers.Default` | Code-level fix; the stall it removes was **not measured** (needs a device) |
| 7 | `DayZeroApp.onCreate` ran three WorkManager calls on the main thread, and WorkManager's own startup initializer ran before the first frame | WorkManager initialises on demand (`Configuration.Provider`, initializer removed in the manifest); the three calls run on a background thread; `BootReceiver` does the same inside `goAsync` | Startup effect **not measured** (no device). Same calls, same idempotent semantics |
| 8 | `DzSegmented` (one per task card) used `BoxWithConstraints`, which subcomposes | Thumb is sized/placed in the layout phase; the animated position is read only there | **No improvement was measurable** in the JVM recomposition benchmark (3.4 ms before, 3.0–4.2 ms after, within noise). Kept for lower subcomposition cost by design, not proven |
| 9 | `PaymentIngestor.fingerprint` formatted 32 bytes with `String.format`; `PaymentTextAnalyzer` rebuilt `Regex("\\s+")` three times per call | Table-lookup hex (byte-identical output, test-proven); regex hoisted | fingerprint 12.5 µs → ~2.5 µs. Analyzer unchanged within noise (~25 µs per notification). Both far below the 100 ms target already |
| 10 | Debug builds had no main-thread I/O detection | StrictMode (log-only, debuggable builds only) | — |
| 11 | No baseline profile | `src/main/baseline-prof.txt` + `profileinstaller`; verified packaged as `assets/dexopt/baseline.prof` in the release APK | See limits below |
| 12 | Gradle | `org.gradle.parallel` and the configuration cache enabled (cache reused on the second run) | no-op 0.84 s → 0.61 s, one-file edit 1.67 s → 1.57 s |

### Compose
Compiler report (`-PcomposeReports`): 208 composables, 3,037 of 3,080 arguments stable (98.6%); the 42 unstable ones are ViewModels
(compared by instance) and one `List`. Kotlin 2.0's strong skipping covers them, so **no state-model changes were made**; nothing
there justified them. Lists use `LazyColumn` with stable keys; animated values are read in `graphicsLayer`/layout lambdas, not in composition.

## End-to-end local operation latency (host, after optimization; no "before" run exists for these)
| Operation | Target | Median | p95 | max |
|---|---|---:|---:|---:|
| Task status update (`setStatus`, one row + history) | < 50 ms | 0.16–0.98 ms | 0.35–1.7 ms | 0.6–2.3 ms |
| Payment ingest (parse + dedupe + insert + budget check) | < 100 ms | 0.9–2.4 ms | 1.3–3.6 ms | 2.0–5.4 ms |
| Budget calculation (`BudgetStatus.of`) | < 10 ms | < 0.001 ms | | |
| Screen-time refresh, nothing new / +2 events | — | 0.18–0.80 / 0.2–0.56 ms | | |
| Screen-time first refresh of the day (1,440 events) | — | 8.7–17.5 ms | | |
| Room open + first query (empty file) | < 50 ms | 2.2–2.7 ms | | 4.7 ms |
| Today's spend / count / board / forDay queries | < 50 ms | 0.1 / 1.1 / 2.9 / 1.0 ms | | |

(Ranges are two separate full runs; the spread is the noise.) These are host numbers: they show the code paths are cheap, not that the Vivo V30 meets any target.

## Targets
| Target | Status |
|---|---|
| Warm launch < 300 ms, cold < 1.5 s | **Not measured** (needs a device/Macrobenchmark). Startup work was reduced (items 6, 7), effect unknown |
| DB read/write < 50 ms | Met on host for every query except the unrealistic-volume cases below. Device unmeasured |
| Task update < 50 ms, budget < 10 ms, parsing < 100 ms | Met on host |
| Button feedback < 100 ms, 16.67 ms frames | **Not measured**. Press animation is 100 ms by design; frame times need JankStats on a device |
| Idle background CPU, battery, memory after navigation | **Not measured.** No profiler/battery data exists; no battery claim is made |

## Remaining bottlenecks and deliberate non-changes
* `transactions` "All" filter: still ~45 ms at 60,000 rows (wide-row top-N sort). An index on `timestamp` would fix it but needs a schema bump and migration; at realistic volume (a few payments a day, ~2k rows a year) the cost is ~1–2 ms, so **no index was added**. Revisit if a user keeps years of heavy history.
* `COUNT(*) WHERE type='UNKNOWN'` (4.2 ms) and `findByAmountBetween` (2.5 ms, runs only when a notification arrives) are full scans at this volume. Same reasoning: no index without evidence at real sizes. The only indexes in the schema are unchanged, so migrations 1→4 are untouched (`MigrationV3Test` etc. pass).
* **15-minute recovery workers** (`ReminderSyncWorker`, `UsageSyncWorker`): kept. 15 minutes is WorkManager's minimum period; they are the safety net behind exact alarms and the monitor service, and `docs/BACKGROUND_RELIABILITY.md` relies on them on Vivo. Lengthening or removing them would trade reliability for an unmeasured battery gain.
* **Monitor service ~20 s loop** while the screen is on (stops at screen-off, shortens to land on a limit): kept. Android has no app-switch callback; a longer base delay would delay detecting a limit crossing by up to that long. Not changed without battery data.
* Baseline profile: **hand-authored wildcard rules, not generated from a measured run.** It is packaged (4.7 KB `baseline.prof`), but comparing builds with and without my rules shows only +205 bytes, so how much of DAYZERO's code it actually covers is unverified. Regenerate with a Macrobenchmark `BaselineProfileRule` on a device; its startup benefit is unmeasured.
* No Macrobenchmark module, Perfetto trace, JankStats, Android Studio profiler or leak check was produced: all require a device/emulator (none available). Memory leaks were not tested; there is no evidence of one and none was claimed.
* Compose JVM benchmark cold numbers (first composition 0.7–1.8 s) are JIT/class-loading noise and say nothing about device launch.

## Offline / permissions
Merged-manifest permissions are unchanged and there is **no INTERNET**: POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, SCHEDULE_EXACT_ALARM, PACKAGE_USAGE_STATS, FOREGROUND_SERVICE(+_SPECIAL_USE) (ours, documented in `docs/PRIVACY_AUDIT.md`), plus WAKE_LOCK and ACCESS_NETWORK_STATE merged from WorkManager and a private signature permission for dynamic receivers.
New this phase: the `profileinstaller` library (adds an initializer that installs the baseline profile locally; its exported adb-only `ProfileInstallReceiver` is stripped, asserted by `ManifestAuditTest`) and an edit of `androidx.startup.InitializationProvider` that only removes WorkManager's auto-initializer (not exported). No network code, analytics or telemetry was added.

## Build
Full `:app:testDebugUnitTest :app:assembleDebug :app:assembleRelease`: ~80 s wall. Debug APK 11.9 MB (includes the Compose test manifest), release APK 1.55 MB unsigned (no signing config exists).
