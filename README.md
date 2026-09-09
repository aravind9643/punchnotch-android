# Zoho Attendance — Android

Android port of the desktop app's approach: **no Zoho API**. The ESS page is
loaded into an off-screen `WebView` and driven by injected JavaScript, using
the same selectors verified against the live page on desktop.

> **Builds successfully in Android Studio.** From the command line it needs
> **JDK 17 or 21** — the Android Gradle Plugin rejects JDK 25, which is the
> only JDK some machines have. See *Building*.

## Screens

Four bottom tabs — **Status**, **Schedule**, **Log**, **Settings** — hosted
by a single activity. Tab views are built on first visit and cached, so
switching back is instant and keeps scroll position. Back returns to Status
before leaving the app.

**Status** — state, worked timer, manual punch, and the three most recent
log entries.

**Schedule** — enable/disable scheduled punches, pick times and days, and
the permission shortcuts (battery optimisation, exact alarms). Rejects a
check-out earlier in the day than check-in rather than scheduling an
inverted pair.

**Activity log** — total/info/error counts, level filter, text search, copy
to clipboard, clear.

**Settings** — Zoho ESS URL, confirm-before-punch, and session controls
(sign in, clear session).

## What it does

- **Status** — name, state, worked time, read live from the ESS page. The
  worked timer counts up locally between reads, and status is re-read every
  5 minutes while the app is foregrounded (and on resume).
- **Manual punch** — check in / check out, with a confirmation prompt. Both
  buttons stay disabled until a read establishes the real state, so a blind
  tap cannot double-punch.
- **Scheduled punches** — exact alarms at your chosen times and days
- **Login** — a visible WebView; the session persists in `CookieManager` and
  is reused by both the off-screen engine and the background receiver
- **Activity log** — kept in `SharedPreferences`, capped at 200 entries

## Read this before relying on scheduling

Windows gives the desktop app `WakeToRun` and `StartWhenAvailable`, so a
missed trigger still runs. **Android has no equivalent.** This app uses
`setExactAndAllowWhileIdle`, the strongest option available, and re-arms
after every firing and after reboot — but delivery is still best-effort:

- **Doze** can defer alarms when the phone is idle.
- **Vendor battery managers** (Xiaomi/MIUI, Samsung, OnePlus, Oppo, Vivo)
  kill background apps aggressively and may drop alarms entirely.
- **Android 12+** gates exact alarms behind a permission the app must
  request.
- A `BroadcastReceiver` has a finite execution budget, and loading the ESS
  page plus verifying the punch may exceed it on a slow connection.

Practical consequence: **a scheduled punch may fire late or not at all.**
For attendance records that is worse than not automating, because it looks
handled when it is not. So:

1. Exempt the app from battery optimisation (button in the Schedule card).
2. Grant the exact-alarm permission when prompted.
3. **Check the Activity log** to confirm each punch actually landed.

The Windows scheduled tasks remain the reliable path. Treat this app as a
convenient remote control, with scheduling as a bonus rather than a
guarantee.

## Building

**Android Studio** — open this folder and Build ▸ Make Project, or
Build ▸ Build App Bundle(s) / APK(s) ▸ Build APK(s). It supplies a
compatible JDK, so this is the path that works out of the box.

**Command line** — needs **JDK 17 or 21**; AGP rejects JDK 25:

```bash
export JAVA_HOME=/path/to/jdk-21
gradle wrapper --gradle-version 8.11.1   # once, to create ./gradlew
./gradlew assembleDebug
```

APK lands at `app/build/outputs/apk/debug/app-debug.apk`.

### Release builds

`./gradlew assembleRelease` works out of the box, signed with the debug key —
installable, but not suitable for distribution. For a real key, create
`keystore.properties` in the project root:

```properties
storeFile=/path/to/release.jks
storePassword=…
keyAlias=zoho
keyPassword=…
```

Generate the keystore with:

```bash
keytool -genkeypair -v -keystore release.jks -keyalg RSA \
        -keysize 2048 -validity 10000 -alias zoho
```

The build picks the real key automatically when that file exists and falls
back to the debug key when it does not. `keystore.properties` and `*.jks`
are gitignored.

### Icons

Launcher icons are committed as PNGs at the standard Android densities
(48/72/96/144/192px) under `app/src/main/res/mipmap-*`, so the build needs no
generation step.

They were originally produced by a code generator that lived in a companion
desktop app; that app has since been removed, so replacing the artwork now
means dropping new PNGs into those folders (or using Android Studio's
Image Asset tool).

Install to a connected device (`adb` is on the SDK's `platform-tools`):

```bash
adb devices                                       # confirm it is listed
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Android Studio's Run button does the same thing if the phone is connected
with USB debugging on.

`local.properties` points at the SDK; regenerate it if your SDK moves.

## First run

1. Launch the app → **Login** → sign in to Zoho once.
2. Return to the dashboard → **Refresh** to confirm your state reads.
3. Optionally set times/days and enable scheduled punches.

## How the page is driven

Selectors ported from the desktop engine, where they were verified live:

| Element | Selector |
| --- | --- |
| Punch button | `#ZPAtt_check_in_out` |
| Own status | `#att_status` |
| Worked timer | `#totalInTime` |
| Profile band | `#user_detailsBand` |

The same three traps are handled as on desktop:

- The button label names the **next** action, so "Check-out" means you are
  currently *in*.
- `#att_status` is used rather than `.zpl_msp-status`, which also matches the
  reporting manager's row.
- The confirmation-dialog click is scoped to a real dialog; a page-wide
  search would find the punch button itself and undo the punch.

The WebView also strips `Mobile`/`Android` from its user-agent, because these
selectors belong to Zoho's desktop layout.

## Files

```
app/src/main/java/dev/attendance/zoho/
  ZohoEngine.kt      off-screen WebView + injected JS
  MainActivity.kt    bottom-tab shell, setup gate, poll loop
  LoginActivity.kt   visible WebView for sign-in
  PunchScheduler.kt  exact alarms, next-trigger, skip dates, retries
  PunchReceiver.kt   fires a scheduled punch; BootReceiver re-arms
  Prefs.kt           settings + rolling log
  ui/
    AppState.kt      observable state; the only caller of the engine
    Theme.kt         Material 3 theme, dynamic colour on Android 12+
    SetupScreen.kt   first-run walkthrough
    StatusScreen.kt  status, worked timer, manual punches
    ScheduleScreen.kt  independent check-in/check-out scheduling
    LogScreen.kt     punch history, filters, today summary
    SettingsScreen.kt  connection, behaviour, session
```

Launcher icons are committed PNGs under `res/mipmap-*`.
