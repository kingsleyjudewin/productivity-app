# DAYZERO — Release signing & build

A release APK is a **production artifact only when signed with your own release key**. `app-release-unsigned.apk` is not installable and is not a release.

## 1. Generate a keystore (once, outside the repo)
```bash
mkdir -p ~/dayzero-keys && chmod 700 ~/dayzero-keys
keytool -genkeypair -v -keystore ~/dayzero-keys/dayzero-release.jks -alias dayzero \
  -keyalg RSA -keysize 4096 -validity 10000
```
`keytool` prompts for the passwords and your name; type them yourself. Do not paste them into chat, scripts, or the repo.

## 2. Give Gradle the credentials (never in source)
Either export variables for the shell:
```bash
export DAYZERO_KEYSTORE=$HOME/dayzero-keys/dayzero-release.jks
export DAYZERO_KEYSTORE_PASSWORD='…'   # read -s to avoid history: read -s DAYZERO_KEYSTORE_PASSWORD; export DAYZERO_KEYSTORE_PASSWORD
export DAYZERO_KEY_ALIAS=dayzero
export DAYZERO_KEY_PASSWORD='…'
```
or put the same four names in `~/.gradle/gradle.properties` (user-level, untracked). `app/build.gradle.kts` reads them only from there; if `DAYZERO_KEYSTORE` is unset or missing, release stays unsigned.

## 3. Build, verify, checksum
```bash
gradle :app:assembleRelease
BT=$ANDROID_HOME/build-tools/35.0.0
$BT/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
sha256sum app/build/outputs/apk/release/app-release.apk
$BT/aapt2 dump badging app/build/outputs/apk/release/app-release.apk | head -3
adb install -r app/build/outputs/apk/release/app-release.apk
```
## 4. Back up the keystore
Android requires the same key for every update; **if you lose it you can never update the installed app** (you would have to uninstall, losing local data). Copy `dayzero-release.jks` to at least two offline locations (encrypted USB drive, password manager attachment) and store the passwords separately from the file. Never commit it (`*.jks`, `*.keystore`, `keystore.properties`, `signing.properties` are git-ignored).

## 5. Recovery
Lost password with the file intact: not recoverable (use your password manager). Lost file: generate a new key; users must uninstall and reinstall (after using the app's backup export).

## Device profiling commands (for the pending measurements)
```bash
adb shell am start -W -n com.dayzero.app/.MainActivity           # cold/warm start
adb shell dumpsys gfxinfo com.dayzero.app reset; …use app…; adb shell dumpsys gfxinfo com.dayzero.app framestats
adb shell dumpsys meminfo com.dayzero.app
adb shell cmd package compile -f -m speed-profile com.dayzero.app   # apply the baseline profile, then re-measure
adb shell perfetto -o /data/misc/perfetto-traces/dz.pftrace -t 15s sched freq gfx view am wm binder_driver  # then adb pull; open at ui.perfetto.dev
```
Macrobenchmark / JankStats / Android Studio Profiler were **not** set up (no benchmark module exists). They need Android Studio on this project; the commands above give the same startup/frame/memory data from the shell.
