# PunchNotch: notes for agents

Start with the shared rules in [android-core's AGENTS.md](https://github.com/aravind9643/android-core/blob/main/AGENTS.md)
(locally `../android-core/AGENTS.md`). This file only adds what is specific to PunchNotch.

- Package and application ID: `io.aravind9643.punchnotch`. Release files: `PunchNotch-<version>-<abi>.apk`.
- Build and test: `mise x java@21.0.13.1+2.0.LTS -- ./gradlew.bat assembleRelease testDebugUnitTest`
  (add `--max-workers=2 "-Dorg.gradle.jvmargs=-Xmx2g"` when other builds are running).

## Specific to PunchNotch

- PunchNotch signs in to a person's Zoho account and punches attendance for them. Never send anything to Zoho from
  tests, demos or the intro (the intro's practice card is checked not to). Never log credentials or cookies.
- Scheduled punches run from `service/PunchScheduler` and `PunchReceiver` with exact alarms; they must keep working
  while the app lock is on and after reboot (`BootReceiver`).
- Stored names: the `zoho` preferences file and the `punches` notification channel.
- Signing secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` (`punchnotch`),
  `RELEASE_KEY_PASSWORD`.
- Durations in charts and cards use the app's compact `duration()` ("6h 05m") on purpose.
