# DAYZERO — Privacy & permission audit (Phase 5)

Enforced by tests: `ManifestAuditTest` (exact permission set, exported components, no INTERNET), `AndroidHardeningTest`, `MoneyEngineTest` (no raw text stored), `BackupTest` (backup holds structured fields only).

## Permissions (all of them)
| Permission | Why | Fails safely if denied |
|---|---|---|
| `POST_NOTIFICATIONS` | Show reminders, interventions, budget alert | Nothing is posted; status screen says Denied |
| `RECEIVE_BOOT_COMPLETED` | Re-arm reminders/monitoring after restart | Recovery happens when the app is next opened or the worker runs |
| `SCHEDULE_EXACT_ALARM` | On-time task reminders | Falls back to inexact alarms; status shows *Limited* |
| `PACKAGE_USAGE_STATS` (Usage access, user-granted) | Per-app foreground time for limits | Screen module pauses and says so |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Live limit detection while the screen is on (declared with a subtype justification) | Periodic checks continue |
| Notification access (a *special access* via `BIND_NOTIFICATION_LISTENER_SERVICE`, user-enabled) | Read payment notifications from apps the user ticks | Money still works manually |

Not requested by DAYZERO: INTERNET, SMS, contacts, storage, location, camera/mic, overlay, accessibility, `QUERY_ALL_PACKAGES`, ignore-battery-optimisation.
**Merged in by libraries (found by auditing the built APK with `aapt2`, not the source manifest):**
`WAKE_LOCK` and `ACCESS_NETWORK_STATE` come from AndroidX WorkManager (it holds a wake lock while running a job and can observe network
constraints; DAYZERO schedules no network-constrained work). `com.dayzero.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is an internal AndroidX Core
signature permission. None of these gives network access; `INTERNET` is absent from both the debug and release APK (verified).
Library components that are exported: WorkManager `DiagnosticsReceiver` and `ProfileInstallReceiver` (both protected by the system `DUMP` permission) and,
in **debug builds only**, Compose's `PreviewActivity` (absent from release, verified).
`ManifestAuditTest` guards the *source* manifest only; the merged-APK check is a manual step recorded in the Phase 5 report.

Backup/restore uses the Storage Access Framework (the user picks the file), so no storage permission is needed.

## Data inventory
Everything is in the app's private Room database (`allowBackup=false`, so no Android/Google cloud backup). Stored: tasks and their history; chosen apps and limits;
per-app daily usage totals; per-day budgets; transactions (amount in paise, merchant text, category, timestamp, source app, optional payment reference);
selected payment apps; preferences; one-way SHA-256 fingerprints of already-seen notifications (14 days).
**Never stored:** raw notification text, OTPs, SMS, bank credentials, screen content, keystrokes, contacts. `SharedPreferences` holds only five timestamps for Device Health.

## Notification listener scope
Android delivers every notification to an enabled listener. DAYZERO compares the package to the user's selection **first** and discards the rest unread; selected-app text is parsed in memory and dropped.

## Network
No INTERNET permission, no HTTP/analytics/ads/crash libraries in the dependency list. Nothing can leave the device. The only export is a JSON file the user saves; it is **not encrypted** and includes payment history, so store it accordingly.

## Lock screen
Budget alert: private channel, `VISIBILITY_PRIVATE`, generic public version ("Unlock to see details"). Task and screen-time notifications show task names / app names (not financial data).
