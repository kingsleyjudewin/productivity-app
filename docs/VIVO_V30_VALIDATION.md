# DAYZERO — Vivo V30 validation (Phase 8)

**How to read this file.** The *Actual result* and *Pass/fail* columns were filled **only** where a test was really run on the device; every other row says PENDING and must be completed by a person holding the phone. Nothing was inferred. 'Granted' is never recorded as 'works': a permission row passes only when the dependent behaviour was observed.

## Device under test (observed via adb, 2026-11-09)
| Item | Value |
|---|---|
| Model | vivo V2318 (V30) |
| Android | 14 (SDK 34) |
| OS | vivo `ro.vivo.os.version` = 5.0 (OriginOS) |
| Screen | 1260x2800 physical; the phone was set to a 1080x2400 override |
| RAM | 7.1 GB total |
| Build under test | DAYZERO 0.1.0 (1), commit 4b15225 + Phase 8 changes. Debug APK, and a release APK signed with a throwaway *measurement-only* key (not the production key) |

## Summary of what has actually been run
- Installed on the real device and launched: **yes**. No crash (`FATAL EXCEPTION` absent from logcat), no StrictMode log lines in the debug build over the session.
- Start-up, frame and memory measurements: **taken** (rows below, release vs debug).
- Every functional test that needs a permission grant, a real notification, a payment, a reboot or a waiting period: **PENDING**.
- Production readiness: **not claimed.**

Environment notes for repeating this: `adb shell input tap` was used to switch tabs (HOME 185,2262 · TASKS 421,2262 · SCREEN 659,2262 · MONEY 895,2262 on the 1080x2400 override). Startup used `am start -W`. Frame data came from `dumpsys gfxinfo com.dayzero.app` after `reset`.


## Fresh installation

### INS-1
- **Preconditions:** USB debugging authorised; app not installed
- **Steps:** `adb install app-debug.apk`
- **Expected:** Install succeeds; launcher icon appears; package com.dayzero.app, versionName 0.1.0, targetSdk 35
- **Actual result:** Installed OK via adb (debug build, then release-profile build with measurement key); package com.dayzero.app, versionName 0.1.0, versionCode 1, targetSdk 35. Observed 2026-11-09.
- **Pass/fail:** PASS

### INS-2
- **Preconditions:** INS-1
- **Steps:** Open the app with no permissions granted
- **Expected:** Opens on a tab without crashing; no permission dialog blocks the UI
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### INS-3
- **Preconditions:** INS-1
- **Steps:** `adb shell pm list packages -3 | grep dayzero`; uninstall and reinstall
- **Expected:** No residue; second install is again a clean first run
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### INS-4
- **Preconditions:** App holding data
- **Steps:** `adb install -r` a newer build
- **Expected:** Tasks, transactions, settings survive (Room migration path, no wipe)
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Permission setup

### PRM-1
- **Preconditions:** Fresh install
- **Steps:** Grant Notifications when asked
- **Expected:** POST_NOTIFICATIONS granted; Device Health shows Notifications OK
- **Actual result:** `dumpsys package` on fresh install: POST_NOTIFICATIONS granted=false, SCHEDULE_EXACT_ALARM granted=false, GET_USAGE_STATS mode default, no notification listener, not on the battery whitelist. Grants not yet performed; flows not exercised.
- **Pass/fail:** PENDING

### PRM-2
- **Preconditions:** Fresh install
- **Steps:** Open Settings > Alarms & reminders > DAYZERO > allow
- **Expected:** SCHEDULE_EXACT_ALARM granted (`dumpsys package` shows granted=true)
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### PRM-3
- **Preconditions:** Fresh install
- **Steps:** SCREEN tab > grant Usage access
- **Expected:** `appops get ... GET_USAGE_STATS` = allow; Device Health updates after return
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### PRM-4
- **Preconditions:** MONEY enabled
- **Steps:** MONEY > Payment apps > grant Notification access
- **Expected:** DAYZERO listed in `settings get secure enabled_notification_listeners`
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### PRM-5
- **Preconditions:** All granted
- **Steps:** Revoke each permission in turn from system Settings
- **Expected:** Device Health shows the matching row as needing attention within one refresh; no crash
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Application startup

### STA-1
- **Preconditions:** Installed, idle
- **Steps:** `am force-stop`; `am start -W -n com.dayzero.app/.MainActivity` x10
- **Expected:** Record TotalTime; first frame visible; no ANR
- **Actual result:** Debug: 1314/1618/—/876/791/817 ms (one run returned no TotalTime). Release (measurement-signed): 726, 454, 449, 420, 449, 449, 438, 846 ms; median 449 ms.
- **Pass/fail:** MEASURED

### STA-2
- **Preconditions:** App backgrounded
- **Steps:** Press Home; `am start -W` x10
- **Expected:** Record warm TotalTime
- **Actual result:** Debug: 123/134/127/98/94 ms. Release: 99/73/144/119/164/113 ms; median 116 ms.
- **Pass/fail:** MEASURED

### STA-3
- **Preconditions:** Release-signed build
- **Steps:** `dumpsys package com.dayzero.app | grep -A2 'Dexopt state'` before and after `cmd package compile -f -m speed-profile com.dayzero.app`
- **Expected:** Records whether the baseline profile is applied; start time re-measured
- **Actual result:** After install `dumpsys package` reported `arm64: [status=verify] [reason=start-app]`: the baseline profile had NOT yet been compiled in, so release timings are WITHOUT baseline-profile compilation. Not re-measured after `cmd package compile`.
- **Pass/fail:** PENDING


## HOME dashboard

### HOM-1
- **Preconditions:** Data exists
- **Steps:** Open HOME
- **Expected:** Shows today's tasks, screen time and spend; numbers match TASKS/SCREEN/MONEY
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### HOM-2
- **Preconditions:** HOME open
- **Steps:** Complete a task from TASKS and return
- **Expected:** Dashboard counts update without restart
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### HOM-3
- **Preconditions:** Empty install
- **Steps:** Open HOME
- **Expected:** Empty states shown; no crash
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## TASKS management

### TSK-1
- **Preconditions:** Notifications granted
- **Steps:** New task (start +2 min, deadline +40 min)
- **Expected:** Task listed under the right section
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### TSK-2
- **Preconditions:** TSK-1
- **Steps:** Edit name/deadline, mark IN PROGRESS then DONE
- **Expected:** Status changes immediately; history rows written
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### TSK-3
- **Preconditions:** Task due
- **Steps:** Lock phone; wait for start time
- **Expected:** TIME TO EXECUTE notification with DONE / IN PROGRESS / NOT STARTED
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### TSK-4
- **Preconditions:** TSK-3
- **Steps:** Tap NOT STARTED from the shade (app closed)
- **Expected:** Notification clears; status unchanged; history shows action; no app launch needed
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### TSK-5
- **Preconditions:** Deadline passes
- **Steps:** Leave task untouched
- **Expected:** One OVERDUE notification with DONE / CONTINUE / RESCHEDULE; not repeated every minute
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### TSK-6
- **Preconditions:** 20+ tasks
- **Steps:** Scroll task list; switch filters
- **Expected:** Smooth scrolling (see PERF-4)
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## SCREEN monitoring

### SCR-1
- **Preconditions:** Usage access granted
- **Steps:** Add a limit (2 min) for a test app; use that app for 3 min
- **Expected:** Usage row increments; no double counting after leaving/re-entering
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### SCR-2
- **Preconditions:** SCR-1
- **Steps:** Cross the limit
- **Expected:** Intervention notification once; cooldown suppresses repeats for the configured time
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### SCR-3
- **Preconditions:** Monitoring on
- **Steps:** `dumpsys activity services com.dayzero.app`
- **Expected:** MonitorService foreground while screen on; stops at screen off
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### SCR-4
- **Preconditions:** Monitoring on
- **Steps:** Revoke usage access
- **Expected:** Service stops cleanly; Device Health flags it; app does not crash
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### SCR-5
- **Preconditions:** Day boundary
- **Steps:** Use app near configured reset time
- **Expected:** Usage resets to new day; yesterday retained
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## MONEY tracking

### MON-1
- **Preconditions:** None
- **Steps:** Add expense manually
- **Expected:** Spent today updates; row in history
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### MON-2
- **Preconditions:** Daily budget set
- **Steps:** Spend past budget
- **Expected:** BUDGET EXCEEDED notification once; contains no merchant/payment text
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### MON-3
- **Preconditions:** Notification access + Google Pay selected
- **Steps:** Real Google Pay payment notification
- **Expected:** One transaction; correct amount/type; raw text not stored (inspect with `run-as` on debug build)
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### MON-4
- **Preconditions:** PhonePe selected
- **Steps:** Real PhonePe payment notification
- **Expected:** As MON-3
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### MON-5
- **Preconditions:** MON-3
- **Steps:** Same notification re-posted / app restart
- **Expected:** No duplicate transaction
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### MON-6
- **Preconditions:** Non-selected app
- **Steps:** Notification from other app
- **Expected:** Ignored
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### MON-7
- **Preconditions:** Ambiguous text
- **Steps:** Notification with unclear direction
- **Expected:** Stored as UNKNOWN, not counted as spend
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Device Health

### DH-1
- **Preconditions:** Any
- **Steps:** Settings > DAYZERO system status > Refresh
- **Expected:** All rows render; no crash
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### DH-2
- **Preconditions:** Permission revoked
- **Steps:** Refresh
- **Expected:** Affected row marked; buttons open the right system screen
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Backup and restore

### BKP-1
- **Preconditions:** Data exists
- **Steps:** Export backup to a local file
- **Expected:** File created; no network used
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### BKP-2
- **Preconditions:** BKP-1
- **Steps:** Clear app data; restore the file
- **Expected:** All tasks, transactions, budgets, settings return; alarms re-armed
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### BKP-3
- **Preconditions:** None
- **Steps:** Restore a corrupted/edited file
- **Expected:** Rejected with a message; existing data untouched
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Device restart recovery

### RST-1
- **Preconditions:** Task due in 10 min
- **Steps:** Reboot; do not open the app
- **Expected:** Reminder still fires (BootReceiver + WorkManager)
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### RST-2
- **Preconditions:** Task past start
- **Steps:** Reboot, unlock
- **Expected:** One check-in, not several
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### RST-3
- **Preconditions:** Monitoring on
- **Steps:** Reboot
- **Expected:** MonitorService returns when appropriate; Device Health Ready
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Background operation

### BGD-1
- **Preconditions:** Vivo battery settings default
- **Steps:** Swipe app from recents; wait 30 min
- **Expected:** Record whether reminders and monitoring survive
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### BGD-2
- **Preconditions:** Vivo battery set to Unrestricted + Autostart
- **Steps:** Repeat BGD-1
- **Expected:** Record difference
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### BGD-3
- **Preconditions:** Screen off 1 h
- **Steps:** `dumpsys batterystats` / `dumpsys jobscheduler | grep dayzero`
- **Expected:** Record wakeups and job runs; no continuous polling
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Notification delivery

### NOT-1
- **Preconditions:** Lock screen
- **Steps:** Receive TASKS notification
- **Expected:** Shown on lock screen; actions work
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### NOT-2
- **Preconditions:** DND on
- **Steps:** Receive reminder
- **Expected:** Behaviour follows channel settings; recorded
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### NOT-3
- **Preconditions:** Any
- **Steps:** Inspect notification text
- **Expected:** No payment text, merchant names or secrets
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### NOT-4
- **Preconditions:** Notifications denied
- **Steps:** Trigger reminder
- **Expected:** No crash; Device Health flags
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING


## Performance (device)

### PERF-1
- **Preconditions:** Release-signed build
- **Steps:** Cold start x10 via `am start -W`
- **Expected:** Median / p95 / worst recorded
- **Actual result:** Release median 449 ms, worst 846 ms (n=8). Measurement-signed, not production key. Debug build was 0.8–1.6 s.
- **Pass/fail:** MEASURED

### PERF-2
- **Preconditions:** Same
- **Steps:** Warm start x10
- **Expected:** Median / p95 / worst recorded
- **Actual result:** Release median 116 ms, range 73–164 ms (n=6).
- **Pass/fail:** MEASURED

### PERF-3
- **Preconditions:** Same
- **Steps:** `dumpsys gfxinfo reset`; cycle 4 tabs x8; dump
- **Expected:** Janky %, p50/p90/p95/p99 recorded
- **Actual result:** Release: 1,220 frames, 5.08% janky, p50 15 ms, p90 26 ms, p95 38 ms, p99 81 ms, 1 missed vsync. Debug: 977 frames, 14.23% janky, p90 65 ms, p95 117 ms, p99 200 ms. Frames driven by adb `input tap` on the nav bar.
- **Pass/fail:** MEASURED

### PERF-4
- **Preconditions:** Same
- **Steps:** Scroll 100-task list; open Add Task / Add Expense dialogs; check gfxinfo
- **Expected:** Janky % recorded
- **Actual result:** _not yet run_
- **Pass/fail:** PENDING

### PERF-5
- **Preconditions:** Same
- **Steps:** `dumpsys meminfo com.dayzero.app` after opening all tabs/histories
- **Expected:** PSS recorded; no growth over repeated cycles
- **Actual result:** Release: TOTAL PSS 101 MB, Java heap 12 MB, Graphics 55 MB, after the tab cycle. Debug: 141 MB PSS. Single sample, no growth trend measured.
- **Pass/fail:** MEASURED
