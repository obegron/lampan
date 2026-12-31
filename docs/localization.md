# Lampan localization (i18n)

## Goals

* Follow the phone's ordered language preferences by default; offer a per-app override in Settings (including English and System default). On Android 13+ the Android Settings language selection and Lampan must agree. On Android 10–12 retain the override across restarts. A language change must not stop background audio capture or lose saved receivers.
* Use Android resources, not cloud translation, telemetry, custom resource loaders or network requests. English remains the complete default. Both standard and Now Playing variants share resources.
* Localize setup, connection and pairing instructions, settings, playback, volume/channel controls, calibration, notifications, errors and accessibility labels. Preserve raw receiver, network and song names. Leave engineering/diagnostic logs in English so copied logs can be searched and compared. Preserve trademarks and protocol names, and never broaden claims about compatibility or capture restrictions.

## Language roadmap

The first target batch is English, Spanish, German, Simplified Chinese, Russian, Swedish, French, Brazilian Portuguese, Hindi, Indonesian and Japanese. These languages cover several regions and major language communities; existing reviews are not the selection criteria. Next evaluate Bengali, Tamil, Telugu, Korean, Traditional Chinese, Arabic (including actual right-to-left layout tests), Turkish and Italian. Ship a language only after review, including the F-Droid listing. Do not equate language with country or assume that a user speaks the language used by their device.

## Implementation and review

1. Audit the UI, services, Android manifest, notification channel, accessibility semantics and both feature variants. Extract meaningful resource keys with translator context; use positional Android formatting, plurals when appropriate and no concatenated sentences. Keep IP/port, protocol and internal ID formatting independent of locale.
2. Use native locale configuration and AndroidX compatibility for pre-33 devices. Display language names in their own language. Test language switching in a running activity and while a foreground capture exists; retain streaming state, don't request fresh capture permission as a side effect of changing language.
3. Translate complete sentences in context (not a word replacement pipeline). Assign language-specialized agents independent files; have separate agents review against English and actual screen context. Have the developer review Swedish and invite optional human corrections later; AI-agent review is not human native-speaker certification. Record corrections and unresolved uncertainties; don't advertise unsupported languages.
4. Maintain conventional Android resource directories, localized Fastlane short/full descriptions and a complete resource set. Keep the existing English listing and historical changelogs as source of truth.
5. Check every translatable key, placeholder type/order and quantity handling, XML/AAPT compilation, no blank values, accessibility strings, clipping on small screens and expanded text/pseudolocales. Build, run lint and unit tests on both flavors. Test switching system/default/English/other language, persistence, restarting UI and preserving foreground streaming on API 29–32 and 33+. Document device or toolchain checks that cannot be run.
6. Review existing release reproducibility, version, signing and permissions. Do not bump version, release or change signing as part of this feature branch.

## Translator guidance

Use natural mobile UI phrasing, standard Android terminology, approachable concise commands and consistently distinguish speaker/receiver, AirPlay pairing code vs password, sharing/capturing playback audio, per-speaker volume/channel, synchronization/delay and Now Playing. Do not translate Lampan, AirPlay 1/2, device names, Wi-Fi, protocol tokens or diagnostic values arbitrarily. Preserve placeholders (%1$s, %2$d, etc.) and use Android XML quoting. Don't transliterate when a familiar localized term is clearer; prefer common loanwords for genuinely technical terms. Make no claims about DRM bypass, media capture permissions, cloud usage or supported devices beyond what the English text says.

## Implementation handoff

The implementation branch is based on `acd0e44b08963655e9d54a2e22ac54f26b978df2` (main, 2026-12-31).

* Ten new UI locales and Fastlane store listings are implemented. Each has 262 translatable resource keys. Language-specialized AI agents wrote locale files and independently cross-reviewed them: Swedish/German, Spanish/Brazilian Portuguese, French/Indonesian, Russian/Hindi, Simplified Chinese/Japanese. Reviewers made concrete corrections, particularly for audio capture vs screen recording, pairing and receiver terminology, calibration, accessibility descriptions, natural Android terms and exact feature claims. These are AI linguistic reviews; no human native speaker certification is claimed.
* The Android 13 native language setting is backed by the same locale list as Lampan's picker. AndroidX AppCompat handles the older supported Android versions. The existing stream remains owned by AudioCaptureService, the recreated UI re-queries its receiver state, and the notification is refreshed. Physical audio continuity has **not** been verified.
* The translation checker passes all ten languages (262/262 each); it checks advertised locales, missing/extra resource keys, positional placeholder signatures, nonblank entries, plural defaults and store metadata lengths. Android SDK 37 AAPT2 resource compilation and static Kotlin resource-reference coverage checks passed. There are no missing local string/plural references.
* The full Gradle build, Kotlin compile, lint, unit/instrumentation tests and real-device/pseudolocale visual checks are outstanding. The Android SDK could be downloaded, but the Gradle wrapper's JVM download failed with Network is unreachable / connection refused in the cloud. No emulator or AirPlay receiver was available. A pull-request/workflow-dispatch CI definition is included to run resource validation, both builds, both unit test sets and lint. No remote branch or PR was created because the GitHub integration returned read-only HTTP 403. No version bump, publish, merge or signing change was made.

### Local verification on 2026-12-31

The Standard and Now Playing debug builds passed. AAPT2 confirmed all 262 keys in English and the ten translations in each APK. Each variant passed 111 unit tests and skipped nine opt-in receiver tests. Lint reported zero errors, with 47 warnings for Standard and 44 for Now Playing. Lint flags the Indonesian resource qualifier `in` against the locale tag `id`. Both APKs contain the Indonesian resources. Verify language selection on a device.

The existing `MuteCaptureSpikeTest` references three missing classes. Both instrumentation APKs compiled with that test excluded through a temporary Gradle script. The API 34 emulator stayed offline with software emulation and this machine lacks KVM. Device tests, visual checks, Android 10–12 persistence and audio continuity during language changes remain unverified.

### Apply and verify from a local checkout

Save the attached `lampan-i18n.patch` somewhere outside the repository. Start from the exact base SHA above, or carefully rebase the patch onto a later main after checking local changes.

```sh
git switch -c feat/localization acd0e44b08963655e9d54a2e22ac54f26b978df2
git am /path/to/lampan-i18n.patch
python3 scripts/check-translations.py
./gradlew testStandardDebugUnitTest testNowPlayingDebugUnitTest \
  assembleStandardDebug assembleNowPlayingDebug lintStandardDebug lintNowPlayingDebug
# With an emulator/device attached:
./gradlew connectedStandardDebugAndroidTest connectedNowPlayingDebugAndroidTest
```

Before release, run the app on Android 10–12 and 13+, select a non-English language in Lampan and system Settings, choose English and System default, kill/reopen the app, and exercise both flavors. Test real AirPlay while streaming: choose a different language from Lampan's Settings or the system app-language menu, ensure audio does not stop or request a new MediaProjection permission, verify controls and notification remain usable, then stop normally. Check discovery, pairing, multiple speakers, errors, calibration, Now Playing and dark/light UI at 320 dp width, large font and a pseudolocale (temporary debug config if necessary). No language is release-certified until these checks are complete.
