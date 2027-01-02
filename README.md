# PunchNotch

Attendance for Zoho People, on Android.

<p align="center">
  <img src="store-assets/icon.png" alt="PunchNotch app icon: a time card marked with a Z, with a notch punched out of it" width="128" />
</p>

![PunchNotch feature graphic](store-assets/feature-graphic.png)

PunchNotch checks you in and out of Zoho People from your phone, and keeps a record of your hours. Built with **Jetpack Compose** and **Material 3**.

It is an independent app, not made by or connected with Zoho.

## Screenshots

| First launch | Today | Schedule | History | Dark theme |
| :---: | :---: | :---: | :---: | :---: |
| ![First launch](store-assets/screenshot-1-welcome.png) | ![Today](store-assets/screenshot-2-today.png) | ![Schedule](store-assets/screenshot-3-schedule.png) | ![History](store-assets/screenshot-4-history.png) | ![Dark theme](store-assets/screenshot-5-dark.png) |

These are rendered from the app's own code by `ScreenshotTest`, with sample data.

## Features

- **A tour to start**: four pages on first launch, with a practice card you can punch without touching Zoho; replay it from Settings
- **Today**
  - In or out at a glance, with time worked and the day drawn along a rail
  - One button, always the punch you need next, with a confirmation before anything is recorded
  - No punch button while your status is unknown, so you can't punch the wrong way
- **Schedule**
  - Check-in, check-out or both; on chosen days, Monday to Friday, daily, or once
  - Days off are skipped without turning the schedule off
  - Up to three retries, five minutes apart, if a punch fails
  - A check that confirms everything works without punching
- **History**
  - Each week drawn at the hours you worked, with totals and an average
  - Around a year of days, using Zoho's own worked time
  - An activity list you can search, filter and share as text
  - Includes punches made on Zoho's website, and scheduled punches that never ran
- **Private**
  - You sign in on Zoho's own page, so the app never sees your password
  - Optional app lock with your fingerprint, face or screen lock; scheduled punches still run while it's locked
  - Hours and activity stay on your phone; no analytics, ads or extra server
  - No location permission. If Zoho asks for a location, the app declines, or sends coordinates you typed in Settings
- **Looks like its siblings**: theme, colours, motion and components come from [android-core](https://github.com/aravind9643/android-core), shared with the author's other apps; choose light, dark or black, accent, palette, font and reduced motion in Settings
- **Updates itself**: Settings checks GitHub Releases and installs the APK for your phone, after verifying its checksum and signing key
- **Accessible**: status is always in words as well as colour, layouts adapt to large text, small phones and tablets, and times follow your 12/24-hour setting

## Before you rely on the schedule

**A scheduled punch can run late or not at all.** Android delays alarms to save battery, and some manufacturers stop background apps entirely. PunchNotch uses the strongest alarm Android offers and tells you afterwards if one never ran, but it can't guarantee it. Set the app to unrestricted battery use, and check that each punch landed.

Punches are real entries in your employer's attendance system. Whether automating them is acceptable is between you and your workplace.

## Installation

Download the latest APK from [Releases](https://github.com/aravind9643/punchnotch-android/releases) and install it on any Android 8.0+ (API 26+) device. The `universal` APK runs on everything; `arm64-v8a` suits almost all recent phones.

**Coming from an older build (app ID `io.github.aravind9643.punchnotch`)?** This one is `io.aravind9643.punchnotch`, so it installs as a separate app and can't take over the old one's data. Install it, sign in and set your schedule again, then uninstall the old one so the two don't both punch.

On first launch a short tour shows how it works, then you sign in to Zoho. PunchNotch finds your attendance page by itself.

## How it works

There is no Zoho API involved. PunchNotch loads your Zoho People page in a hidden WebView, reads the attendance widget and presses its button, then confirms that the status changed. If Zoho redesigns that page, the app will need an update.

| Layer | Technology |
| :--- | :--- |
| UI | Jetpack Compose, Material 3 Expressive, [android-core](https://github.com/aravind9643/android-core) |
| Zoho access | Android `WebView`, using the session from your sign-in |
| Scheduling | `AlarmManager` exact alarms, re-armed after restarts and updates |
| Storage | `SharedPreferences`, on the device only |
| Build | android-core's shared Gradle plugin and version catalog (AGP 9.5, Kotlin 2.5, `compileSdk 37.2`, R8) |

## Project structure

The code follows [android-core's app structure](https://github.com/aravind9643/android-core#app-structure), under `io.aravind9643.punchnotch`:

```
PunchNotchApplication.kt  theme store, updater and app lock, one of each
MainActivity.kt           theme, lock and AppRoot
app/                      AppRoot (tabs, Settings, tour) and AppState
data/                     local (hours), prefs (settings), remote (Zoho WebView engine), model (log entries)
feature/                  today, schedule, history, settings, setup, intro, login
ui/                       pieces several screens share: the notched card, day rail, panels
service/                  the punch and boot receivers, and alarm scheduling
util/                     clock, date and time wording, system settings
```

## Building locally

Needs JDK 21 or newer and Android SDK 37.

```bash
git clone https://github.com/aravind9643/punchnotch-android.git
cd punchnotch-for-zoho
./gradlew testDebugUnitTest assembleDebug
```

The tests run on the JVM with Robolectric, no emulator needed. They cover scheduling, history and formatting, drive the real interface against a stand-in for Zoho, and render every screen into `app/build/screens`.

## Release signing

`assembleRelease` signs with the key given by the environment variables `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`, or else the one named in `keystore.properties` (never committed), and stays unsigned without either:

```properties
storeFile=/path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Releases go through [android-core's shared workflow](https://github.com/aravind9643/android-core#releases): push a tag `v<versionName>` and it publishes `PunchNotch-<version>-{arm64-v8a,armeabi-v7a,x86,x86_64,universal}.apk` with the notes in `.github/release-notes/v<version>.md`. It needs the secrets `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`; without them it only tests and builds.

## License

MIT License — see [LICENSE](LICENSE).
