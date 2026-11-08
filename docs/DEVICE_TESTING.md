# DAYZERO — Real-device testing guide (Vivo V30)

**Status: nothing in this guide has been run.** Every automated test so far uses Robolectric on a PC. No
test has ever executed on a Vivo V30 (or any phone). Run this guide, tick the boxes, and treat every
"Expected" line as a hypothesis until you have seen it. Menu names below are the *typical* Funtouch OS
labels and move between OS versions — search the Settings app if one is missing.

## 0. Setup (once)
1. Install `app/build/outputs/apk/debug/app-debug.apk` (allow "install unknown apps" for your file manager/ADB).
2. Open DAYZERO → Settings → **DAYZERO system status**. Tap **Refresh diagnostics**. Note which rows are ▲ (needs attention).
3. Optional but recommended — a PC with ADB (`adb devices` shows the phone, USB debugging on). Useful read-only commands:
   - `adb shell dumpsys alarm | grep -i dayzero` — pending alarms
   - `adb shell dumpsys jobscheduler | grep -i dayzero` — WorkManager jobs
   - `adb shell dumpsys activity services com.dayzero.app` — is `MonitorService` alive
   - `adb shell dumpsys notification | grep -A6 -i dayzero` — posted notifications (**may contain payment text; never share unredacted**)
   - `adb shell cmd appops get com.dayzero.app GET_USAGE_STATS`
4. Grant the permissions the app asks for (each is explained in `docs/PRIVACY_AUDIT.md`):
   Notifications, Usage access, Alarms & reminders (exact alarms), and — only for MONEY — Notification access.
5. Vivo background settings (do these before judging reliability, then repeat the key tests *without* them to see the difference):
   - Settings → Battery → *Background power consumption management* (or *High background power consumption*) → DAYZERO → **Allow**.
   - i Manager / Settings → Apps → *Autostart* → DAYZERO → **On**.
   - Recent-apps screen → pull the DAYZERO card down / tap its lock icon so "clear all" does not kill it.
   - Settings → Battery → DAYZERO → *Unrestricted* (or the **Battery settings** button in DAYZERO's status screen).

Record the result of every step: ✅ / ❌ / notes.

## A. TASKS
| # | Step | Expected | Result |
|---|---|---|---|
| A1 | TASKS → New task, "Test A", start = now + 2 min, deadline = now + 40 min | Appears under NOW/UPCOMING | |
| A2 | Lock the phone, wait | At start time a **TIME TO EXECUTE** notification with DONE / IN PROGRESS / NOT STARTED, even on the lock screen | |
| A3 | Tap **NOT STARTED** from the shade without opening the app | Notification disappears; task stays NOT STARTED; History shows the action | |
| A4 | Wait for the follow-up (first reminder after 30 min by default; shorten it in Settings → *First reminder after* → 15 min) | One reminder, not duplicates | |
| A5 | Tap **IN PROGRESS**, later **DONE** | Status changes; no more reminders for that task | |
| A6 | New task "Test B" with a deadline 3 min away, leave it alone | One **OVERDUE** notification after the deadline with DONE / CONTINUE / RESCHEDULE; it does not repeat | |
| A7 | **Restart the phone** with "Test C" (start in 10 min) pending. After boot, *do not open DAYZERO* | The reminder still fires at its time (BootReceiver re-arms it) | |
| A8 | Restart while "Test C" is already past its start time | After boot (and unlocking) one check-in appears; not several | |
| A9 | After A7, open DAYZERO → status screen | "Task reminders: Ready", Last monitoring check is recent | |

## B. SCREEN TIME
| # | Step | Expected | Result |
|---|---|---|---|
| B1 | SCREEN → Usage access → grant. Turn **Live monitoring** on | Persistent silent "Watching your screen time" notification; status screen: Screen monitoring **Active** | |
| B2 | Select **Instagram**, limit **15 min** | Listed with its limit | |
| B3 | Use Instagram for 15+ minutes (or lower the limit to 2 min for a quick test) | At the limit one intervention with REMIND IN 5 MIN / DISMISS / I'M FINISHED | |
| B4 | Compare DAYZERO's number with Android's own Digital Wellbeing / Settings → Digital Wellbeing for Instagram | Within a few minutes of each other (they use the same OS data but may bucket differently) | |
| B5 | Tap **REMIND IN 5 MIN**, keep using Instagram | Silence for 5 minutes, then one more alert; also respects the *cooldown* in Settings | |
| B6 | Lock, wait 1 min, unlock; keep using it | Usage keeps counting only while the screen is on; no double counting | |
| B7 | Turn **Usage access** off in system settings, return to DAYZERO | **MONITORING PAUSED** notification; status screen: *Needs usage access*; no crash. Turn it back on → monitoring resumes, status **Active** | |
| B8 | **Restart the phone**; after unlocking do not open DAYZERO; wait up to ~15 min | The service may be back (check B1 notification) or the periodic check (≤15 min) reconciles today's total. Open DAYZERO: today's usage is correct | |
| B9 | Note *Last monitoring check* in the status screen | Recent. If it says "x h ago" with ▲, the OS is pausing DAYZERO | |

## C. MONEY
Safest first: **you never need a real payment to test the budget**, only to test automatic detection.
| # | Step | Expected | Result |
|---|---|---|---|
| C1 | MONEY → Set daily budget → ₹10 | Dashboard shows budget ₹10 | |
| C2 | Add expense ₹5 (manual) | Spent ₹5, remaining ₹5, **no** alert | |
| C3 | Add expense ₹20 (manual) | Exactly one **BUDGET EXCEEDED** notification: "You have crossed your daily spending limit by ₹15." On the **lock screen** the text is hidden ("Unlock to see details") | |
| C4 | Add another ₹3 | No second alert for the same crossing | |
| C5 | Delete the ₹20 entry, then add ₹20 again | Alert clears on delete; fires again on the new crossing | |
| C6 | Restart the phone | Spent/budget unchanged; **no** repeat alert | |
| C7 | Settings → Backup → Export; then add junk; then Restore | Confirmation dialog shows counts and warns it replaces everything; after confirming the junk is gone | |
| C8 | MONEY → Payment apps → *Turn on notification access* → enable DAYZERO → return | Status screen: Notification access *Granted*. Payment tracking shows **"Listening — not yet verified"** (not Active) | |
| C9 | Tick Google Pay or PhonePe | Listed as tracking | |
| C10 | **OPTIONAL — needs a real payment.** Send **₹1** to a friend/your other account in that app. (There is deliberately no fake-notification button: it would be a back door. `adb` cannot post a notification *as* Google Pay either.) | A history row "Spent · auto" with the right amount and name; status becomes **Active — last payment detected just now** | |
| C11 | Same payment — pull the notification and wait; restart the phone | Still one row (duplicates are fingerprinted) | |
| C12 | Money *received* or a *request* in the same app | Received shows as Received (not spent); requests/OTPs create nothing | |
| C13 | If a row shows **Unverified** or a wrong amount/merchant | Open it, correct it (original detection is kept). **Please send me the notification text with names/amounts redacted** — the parsers are tuned from synthetic samples only | |

## D. BACKGROUND RELIABILITY
| # | Step | Expected | Result |
|---|---|---|---|
| D1 | **Normal backgrounding**: use other apps for 30+ min, screen on and off | Reminders arrive on time; live-monitoring notification stays; status shows *Active* | |
| D2 | Swipe DAYZERO away from recents (without force-stop) | On stock Android nothing changes. On Vivo it may kill the process: check whether reminders/monitoring survive. Note it | |
| D3 | **Force-stop**: Settings → Apps → DAYZERO → Force stop | **Expected, by Android design: nothing runs (no reminders, no monitoring, no listener) until you open DAYZERO again.** Opening it re-arms everything. This cannot be worked around by any app | |
| D4 | Disable battery optimisation exemption (set Battery → *Optimised*/*Restricted*), leave overnight with a morning task | Compare with the "Unrestricted" run. Expect lateness or a missed alert if the OS restricts it — record exactly what happened | |
| D5 | Revoke each permission one at a time: Notifications, Usage access, Notification access, Alarms & reminders | The status screen updates after returning (ON_RESUME) and never shows Active for the revoked feature; no crash | |
| D6 | Restore the permissions | Status returns to Ready/Active; **Refresh diagnostics** shows "Checked just now" | |
| D7 | Turn the phone off for 10 minutes, on again, unlock | Nothing lost: tasks, history, transactions; reminders re-armed | |
| D8 | Let it run a full day on battery | Settings → Battery usage: DAYZERO should be small (it only polls while the screen is on, ~every 20 s, and only when live monitoring is enabled) | |

## What to send back
For every ❌: the step number, what you saw, Android/Funtouch version, and (if you used ADB) the relevant `dumpsys` lines. For MONEY mismatches, a **redacted** copy of the notification text.
