# DAYZERO — Background reliability (Phase 5)

## How each feature stays alive
| Feature | Mechanism | After process death | After reboot | After force-stop |
|---|---|---|---|---|
| Task reminders | `AlarmManager` exact alarm per task (inexact if the user denies exact alarms) + 15-min `WorkManager` safety net | Alarms live in the OS and wake the app | `BootReceiver` → `RecoveryCoordinator` re-arms from the DB | Dead until DAYZERO is opened (Android rule) |
| Screen time | `UsageStatsManager` events recomputed from the OS (no counting in memory) + `MonitorService` (foreground, screen-on only) + one backup alarm at the predicted limit moment + 15-min worker | Service is `START_STICKY`; worker and alarm still reconcile | Boot → recovery syncs service (permitting) and reconciles today | Dead until opened |
| Payments | `NotificationListenerService` (system-managed binding) | Android rebinds an enabled listener; `requestRebind` is also requested on every recovery | Android binds it after boot | Dead until Android rebinds / app opened |
| Budget alert | DB state `exceededNotifiedAt` | Persisted — never repeats | Persisted | Persisted |

Usage is *derived* from OS events each time and reminders/alerts keep their "already fired" markers in Room, so
a killed process loses nothing and re-running recovery cannot duplicate notifications.

## RecoveryCoordinator
One idempotent routine (`data/repo/RecoveryCoordinator.kt`), run on: boot, app update, time/timezone change, the 15-minute worker,
backup restore, and the **Refresh diagnostics** button. Steps (each isolated; one failure does not stop the others):
reminders re-armed → screen time reconciled → monitor service synced → today's budget recalculated → listener rebind requested → housekeeping.
Runs are serialised by a mutex.

## Fixed in this phase (found by audit)
- Boot only re-armed reminders and restarted the service; it did not reconcile usage, budget or the listener → now one coordinator.
- `MonitorService` could be re-entered on every `start()` and never re-checked "monitoring enabled" → guarded; only one loop can run (`SingleFlight`).
- `BootReceiver` was exported without need → `exported=false` (system broadcasts are still delivered).
- Budget alert showed the overshoot amount on the lock screen → private channel/notification with a generic public version.
- The notification-fingerprint table was pruned only when `now % 20 == 0` (effectively never) → pruned on every recovery.
- **Corrupt database = silent total data loss.** Android's default deletes a corrupt DB and starts empty. Now the damaged file is renamed
  `dayzero.db.corrupt-<time>` (bytes kept), the app starts fresh, and Device Health shows *Database: Reset after damage* pointing to Backup & restore.
- History/transaction list queries were unbounded → capped at 1000 rows for the UI (exports read everything).

## Battery decisions
- No periodic wake-ups beyond the 15-min WorkManager minimum (×2 jobs, both cheap) and one alarm per pending task / predicted limit.
- The live-monitoring loop runs **only while the screen is on**, sleeps ~20 s (shorter only to land on a limit) and stops at screen-off.
- No wake locks, no polling of payments (event-driven), no network.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` is deliberately **not** requested (restricted on Play, intrusive); the status screen links to the system battery page instead.
- Known cost: one transaction scan per payment notification uses `amountMinor`+`timestamp` without a dedicated index. At personal volumes (thousands of rows) this is sub-millisecond-to-ms; adding an index would need schema v5 and was judged not worth the migration risk now.

## Vivo / Funtouch OS — what is known and what is not
Vivo (like Xiaomi, Oppo, Huawei) layers its own background killers on top of Android: a "background power consumption" manager, an **autostart**
allow-list, and aggressive clearing of recents. These are *documented community behaviour*, not something this project has observed on a V30.
- Apps are commonly prevented from starting after boot unless **Autostart** is allowed — `BOOT_COMPLETED` recovery depends on it.
- With "background power consumption" restricted, alarms and WorkManager jobs can be delayed or dropped, and a foreground service can be killed.
- "Clear all" in recents may kill the app (stock Android does not); locking the card helps.
- None of these settings can be read or changed by an app, which is why the status screen can only say the *standard* battery optimisation state and why `docs/DEVICE_TESTING.md` asks you to set them manually.
Therefore: **Vivo compatibility is unverified.** The code follows the platform rules; whether Funtouch lets it run is for the device test to answer.

## Remaining limitations
- Force-stop (and, on some OEMs, swipe-away) stops everything until DAYZERO is opened.
- Foreground-service start from the background can be refused by Android 12+; the 15-min worker still reconciles and the service resumes when the app is opened.
- Accuracy of "Active" for payments is limited to *connected + at least one real detection*; the parsers remain untested against real app notifications.
- Restore replaces all data (no merge). Backup files are not encrypted.
