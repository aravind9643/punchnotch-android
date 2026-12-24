# Zoho Attendance

Check in and out of Zoho People from your phone — by hand in two taps, or on
a schedule so you stop losing time to a punch you forgot.

It drives the Zoho page you would use anyway, in a hidden browser view. No
private API, no third-party server, and your password is only ever typed
into Zoho's own sign-in page. Everything it records stays on the device.

**What you get**

- **Status at a glance** — checked in or out, hours worked today, and two
  buttons that stay disabled until the app knows which one is safe to press.
- **Schedule either punch, independently** — check-in only, check-out only,
  or both. Useful when you reliably arrive but forget to leave.
- **Days off** — skip a date without turning the schedule off and forgetting
  to turn it back on.
- **An honest record** — punches you make on Zoho's website are picked up
  too, and a scheduled punch that never fired is reported rather than
  passing as success.
- **Your hours, kept** — a day-by-day history with weekly totals and
  averages, shareable as plain text.

Android 8.0 or newer.

## Install

No Play Store listing. Download the APK from
[**Releases**](https://github.com/aravind9643/zoho-attendance/releases/latest)
and open it on your phone — Android will ask you to allow installing from
that source the first time.

If you would rather build it yourself, see [Building](#building).

> **Heads up:** this records real attendance against your employer's HR
> system. Automating it may not be acceptable where you work — that is your
> call to make, not the app's. And a scheduled punch is a convenience, not a
> guarantee: read
> [Read this before relying on scheduling](#read-this-before-relying-on-scheduling)
> before you depend on one.

## First run

On first launch a short walkthrough asks for the one thing the app cannot
work without — a signed-in session:

1. **Welcome** — what the app does.

2. **Sign in** — opens Zoho's own sign-in page in a visible WebView. The
   session is stored in Android's `CookieManager` and reused by both the
   off-screen engine and the background receiver, so you sign in once, and
   the app never sees your password.

   Your attendance URL is **detected here, not typed**: Zoho redirects to
   the overview page after login, so the app waits for the punch widget to
   appear and keeps the address it landed on. Nothing to copy from a
   browser. The address is shown read-only in Settings.

3. **Two preferences** — confirm-before-punch and notifications. Both have
   sensible defaults and can be changed later.

The walkthrough will not let you past step 2 until a status read actually
succeeds, so a broken session is caught immediately rather than at the
moment a scheduled punch matters.

## Screens

Four bottom tabs, each keeping its own scroll position. Back returns to
Status before leaving the app.

**Status** — who you are, whether you are checked in, and a worked-time
counter that ticks locally between reads. Manual check-in and check-out sit
here, disabled until a read establishes the real state so a blind tap
cannot double-punch; when a button is unavailable the reason is shown. Pull
down to refresh. If a read fails the counter stops and says so rather than
counting on from a stale figure. A red card appears if a scheduled punch
was due today and never ran.

**Schedule** — see *Scheduling* below.

**Log** — every punch, schedule change and failure. Counts for the last
seven days, a search box, and filters for **All**, **Punches** and
**Problems** (which includes punches that were skipped because the page
already reported the target state — those are recorded as informational, so
a severity filter would hide them). A **Today** card shows the day's punches
and Zoho's own worked figure; a **history** card lists the last 7 or 30 days
with hours, a total and an average. Consecutive identical entries collapse
with a `×n` badge. Copy exports whatever the current filter shows.

**Settings** — the detected attendance URL (read-only), reported location,
auto-refresh interval, notifications, confirm-before-punch, show-seconds, a
battery optimisation shortcut, and session controls.

## What gets recorded

Punches made **on Zoho's website** are caught too, not just the app's own.
Each status read compares against the previously seen state, and a change
means a punch happened whoever made it — logged as *"punched elsewhere"* and
counted the same. Without this a day worked entirely through the browser
would show as no activity at all.

Two stores, deliberately separate:

- **The log** is a rolling buffer of the most recent 200 events, capped so
  it cannot grow without bound. Good for "what happened just now".
- **The day history** keeps roughly a year: one row per day with first
  check-in, last check-out and worked seconds. Worked time comes from Zoho's
  own counter rather than being derived from punch timestamps, so it matches
  what payroll sees, including adjustments made on the website.

History accumulates from ordinary use — every status read folds into the
day's row — so a day when the app is never opened and no schedule runs will
show as a gap.

## Scheduling

Check-in and check-out are armed **independently**, because they answer
different situations: checked in by hand but away at going-home time, or
away at start time but present later. Either can be scheduled without the
other, and the screen names the manual half so a single-punch schedule does
not look broken.

Repeat options are specific days, Monday–Friday, daily, or once on a date.
Overnight shifts are allowed — a check-out earlier in the clock day than
check-in is taken to mean the following morning, and is called out
explicitly.

Other behaviour worth knowing:

- **Days off** — skip a date without disarming the schedule, so leave does
  not require remembering to switch it back on. Past dates are pruned
  automatically.
- **Retries** — a punch that fails (no network, expired session) retries up
  to three times, five minutes apart, instead of being lost until the next
  day.
- **Test now** — loads the page and reads your status exactly as a scheduled
  punch would, without clicking anything. Safe to press at any time; it
  confirms the URL, session and alarm permission are all in order.
- **Missed-punch detection** — arming an alarm records when it is due, and
  the receiver clears that when it fires. A due time still outstanding
  fifteen minutes later means the alarm never ran, which is reported on
  Status and in the log. The grace period is deliberately generous: a late
  punch still succeeds, and a false alarm would teach you to ignore real
  ones.

### Read this before relying on scheduling

Android has no equivalent of a desktop scheduler's wake-and-catch-up
guarantee. This app uses `setExactAndAllowWhileIdle` — the strongest option
available — and re-arms after every firing and after reboot, but delivery is
still best-effort:

- **Doze** can defer alarms while the phone is idle.
- **Vendor battery managers** (Xiaomi/MIUI, Samsung, OnePlus, Oppo, Vivo)
  kill background apps aggressively and may drop alarms entirely.
- **Android 12+** gates exact alarms behind a permission the app requests.
- A `BroadcastReceiver` has a finite execution budget, and loading the page
  plus verifying the punch may exceed it on a slow connection.

Practical consequence: **a scheduled punch may fire late or not at all.**
For attendance records that is worse than not automating, because it looks
handled when it is not. So:

1. Exempt the app from battery optimisation (button in Settings).
2. Grant the exact-alarm permission when prompted.
3. **Check the Log** to confirm each punch actually landed.

Missed-punch detection reports a dropped alarm rather than leaving it
silent, but it can only do so the next time the app reads your status — so
it tells you afterwards, it does not rescue the punch.

Treat scheduling as a convenience with a safety net, not a guarantee.

## Building

**Android Studio** — open this folder and Build ▸ Build App Bundle(s) /
APK(s) ▸ Build APK(s). It supplies a compatible JDK, so this works out of
the box.

**Command line** — needs **JDK 17 or 21**; the Android Gradle Plugin rejects
newer JDKs. There is no committed wrapper, so either generate one or use an
installed Gradle 8.14.3:

```bash
export JAVA_HOME=/path/to/jdk-21
gradle wrapper --gradle-version 8.14.3   # once, to create ./gradlew
./gradlew assembleDebug
```

The APK lands at `app/build/outputs/apk/debug/app-debug.apk`.

Install to a connected device (`adb` is in the SDK's `platform-tools`):

```bash
adb devices                                        # confirm it is listed
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` points at the SDK; regenerate it if your SDK moves.

### Release builds

`assembleRelease` works out of the box signed with the debug key —
installable, but not for distribution. For a real key, create
`keystore.properties` in the project root:

```properties
storeFile=/path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Generate the keystore with:

```bash
keytool -genkeypair -v -keystore release.jks -keyalg RSA \
        -keysize 2048 -validity 10000 -alias <alias>
```

The build picks the real key automatically when that file exists and falls
back to the debug key when it does not. `keystore.properties` and `*.jks`
are gitignored.

### Publishing a release

The APK the Install section links to comes from a GitHub release.

Create the signing key once, and keep it safe — Android identifies an app by
its signature, so a build signed with a different key cannot upgrade over an
earlier install. It has to be uninstalled first, taking its Zoho session and
recorded history with it. Losing this key means every existing install is
stranded.

```bash
keytool -genkeypair -v -keystore release.jks -keyalg RSA \
        -keysize 2048 -validity 10000 -alias release
```

Then point `keystore.properties` at it, as described above. Per release:

```bash
# 1. Bump versionCode and versionName in app/build.gradle.kts.
#    versionCode must strictly increase.

# 2. Build, and confirm it is signed with the real key rather than
#    the debug fallback.
./gradlew assembleRelease
keytool -printcert -jarfile app/build/outputs/apk/release/app-release.apk

# 3. Tag and publish, attaching the APK.
git tag v1.0.0 && git push --tags
gh release create v1.0.0 \
  app/build/outputs/apk/release/app-release.apk \
  --title "v1.0.0" --notes "First release"
```

The `keytool -printcert` step is worth not skipping: without
`keystore.properties` the build quietly falls back to the debug key, and a
release published that way cannot be upgraded later.

### Automated releases (GitHub Actions)

[`.github/workflows/release.yml`](.github/workflows/release.yml) builds
`app-release.apk` with JDK 17 and Gradle 8.14.3, uploads it as a workflow
artifact, and creates a GitHub Release with the APK attached:

- **Push a `v*` tag** (for example `git tag v1.0.1 && git push --tags`) to
  build and publish a release automatically.
- **Run manually** via *Actions → Build & Release APK → Run workflow*. Supply
  a tag to publish a release, or leave it blank to only upload the APK
  artifact.

To sign CI builds with your real release key, add these four repository
secrets under *Settings → Secrets and variables → Actions*:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded keystore (`base64 -w0 release.jks`) |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias |
| `KEY_PASSWORD` | Key password |

If none of these secrets are set, the workflow falls back to debug signing and
adds a warning to both the job summary and release notes. If only some are set,
the build fails to catch misconfiguration.

### Icons

Launcher icons are committed PNGs at the standard densities
(48/72/96/144/192 px) under `app/src/main/res/mipmap-*`, so there is no
generation step. To change the artwork, drop in new PNGs or use Android
Studio's Image Asset tool.

## How the page is driven

**No Zoho API.** The ESS page is loaded into an off-screen `WebView` and
driven with injected JavaScript — the same actions you would perform in a
browser, so nothing depends on private endpoints. Built with Jetpack Compose
and Material 3, including dynamic colour on Android 12+. Min SDK 26, target
SDK 35.

| Element | Selector |
| --- | --- |
| Punch button | `#ZPAtt_check_in_out` |
| Own status | `#att_status` |
| Worked timer | `#totalInTime` |
| Profile band | `#user_detailsBand` |

Four things about this page are easy to get wrong, and each is handled
deliberately:

- The button label names the **next** action, so "Check-out" means you are
  currently *in*.
- `#att_status` is scoped to your own row. A page-wide status match also
  catches the reporting manager and department members, whose states differ
  from yours.
- "Yet to check-in" contains the word *in*, so state detection matches whole
  phrases rather than substrings.
- The confirmation-dialog click is scoped to a real dialog. A page-wide
  search for a confirm button finds the punch button itself and undoes the
  punch.

The page is a single-page app, so elements appear before their text fills
in. Reads wait for real content and retry until the label and status agree,
because acting on a half-built widget is how a punch gets reported as
"already out". Every read is time-bounded: a WebView drops pending
JavaScript callbacks when the page navigates, which would otherwise hang
forever.

The WebView strips `Mobile`/`Android` from its user-agent, because these
selectors belong to the desktop layout.

Geolocation is answered from your setting without a prompt — a hidden
WebView cannot show one, and an unanswered request would stall the page.
`navigator.geolocation` is replaced before the page's own scripts run, so
Zoho receives the coordinate you configured rather than a real fix; the app
holds no location permission and never asks the device where it is. Leaving
the field blank denies location instead, and the page takes its
no-location path.

## Files

```
app/src/main/java/dev/attendance/zoho/
  ZohoEngine.kt        off-screen WebView + injected JS
  MainActivity.kt      tab shell, setup gate, poll loop
  LoginActivity.kt     visible WebView for sign-in
  PunchScheduler.kt    exact alarms, next-trigger, skip dates, retries
  PunchReceiver.kt     fires a scheduled punch; BootReceiver re-arms
  Prefs.kt             settings + rolling log (capped at 200 entries)
  History.kt           one row per day, kept for roughly a year
  ui/
    AppState.kt        observable state; the only caller of the engine
    Theme.kt           Material 3 theme, dynamic colour on Android 12+
    SetupScreen.kt     first-run walkthrough
    StatusScreen.kt    status, worked timer, manual punches
    ScheduleScreen.kt  independent check-in/check-out scheduling
    LogScreen.kt       punch history, filters, today summary
    SettingsScreen.kt  connection, behaviour, session
```

Settings and the log live in `SharedPreferences`; the Zoho session lives in
Android's `CookieManager`. Nothing is sent anywhere except Zoho itself.
