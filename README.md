<div align="center">

# Lampan

### Stream Android audio directly to AirPlay speakers and TVs

No accounts, ads, subscriptions, or cloud relay—just your phone, your receiver,
and your local network.

[![Latest release](https://img.shields.io/github/v/release/obegron/lampan?style=flat-square&label=latest)](https://github.com/obegron/lampan/releases/latest)
![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
[![MIT license](https://img.shields.io/badge/license-MIT-green?style=flat-square)](LICENSE)

<img src="docs/images/lampan-main.png" alt="Lampan receiver and streaming screen" width="360">

</div>

Lampan captures playback audio from Android apps and streams it to AirPlay
receivers. It was built to make an **IKEA Symfonisk** useful as a general-purpose
speaker, and now supports AirPlay 1 speakers plus native encrypted AirPlay 2 on
compatible receivers such as Sony Bravia TVs.

## Highlights

- **Language settings** in both builds. Lampan follows your phone's language
  preferences by default. Choose a language under **Settings → Language**.
- **System-wide playback capture** for apps that allow Android audio capture.
- **AirPlay 1** support, tested with IKEA Symfonisk/Sonos receivers.
- **Native AirPlay 2** pairing (password or on-screen code) and encrypted realtime ALAC audio, tested with a
  Sony Bravia.
- **Automatic discovery** of AirPlay 1 and AirPlay 2 services, with duplicate
  receiver records merged into one device.
- **Known receivers** with remembered capabilities, protocol preference, secure
  password storage, and quiet identity/reachability checks.
- **Multi-receiver streaming** across AirPlay 1, AirPlay 2, or a
  mixture of both using one shared RTP/NTP start timeline.
- **Per-speaker audio channel**: play Stereo, Left only, Right only or Mono on
  each speaker, so two speakers can form a stereo pair.
- **Now-playing information** (title, artist, artwork) on AirPlay 1 and AirPlay 2
  receivers in the Now Playing build.
- **Player view** while streaming: artwork on a background tinted to match it
  (kept dark in dark mode), play/pause, next/previous and a seek bar for the
  app that is playing (Now Playing build), speaker volume, and Stop.
- **Background playback and volume control** while using other apps or with the
  phone locked.

## Quick start

 [<img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/com.egron.lampan/)

1. Or download the APK from the [latest GitHub release](https://github.com/obegron/lampan/releases/latest).
2. Install it on a phone running Android 10 or newer.
3. Put the phone and AirPlay receiver on the same Wi-Fi network.
4. Open Lampan and select a saved speaker, or tap **Find speakers** to discover
   one. If you already have saved speakers, tap **Add speaker** first. You can
   also enter an IP address and port manually.
5. Tap **Start streaming** and approve Android's audio-capture prompt.
6. Start playback in another app.

For password-protected AirPlay 2 receivers, enter the receiver password when
requested. Lampan stores it only after successful authentication and protects it
with Android Keystore.

## Receiver compatibility

| Receiver path | Status |
| --- | --- |
| AirPlay 1 / RAOP | Tested with IKEA Symfonisk; preferred automatically on dual-protocol Sonos devices. |
| AirPlay 2 realtime ALAC + NTP | Tested with a Sony Bravia, including password and on-screen code pairing, encrypted audio, and volume control. |
| AirPlay 2 receivers requiring PTP | Not available to an ordinary Android app because PTP uses privileged UDP ports 319/320. Lampan uses AirPlay 1 when the receiver also offers it. |
| Multiple receivers | Supported. Different receiver buffers can introduce a fixed audible offset; use Speaker timing or microphone calibration to correct it. |

## Build variants

GitHub releases provide two APKs:

- **`lampan-vX.Y.Z.apk`** is the `standard` variant. It contains the complete
  streaming implementation and does not declare Android Notification Access.
- **`lampan-vX.Y.Z-nowPlaying.apk`** is the opt-in media variant. It can also send
  the active title, artist, progress, and available cover art to compatible
  AirPlay 2 receivers, and show them with playback controls in Lampan's player
  view. It declares a notification-listener service and requires
  the user to grant Notification Access from Lampan's settings screen.

Both variants use the same application ID and signing key, so they update or
replace one another and cannot be installed side by side.

Build either development APK with:

```shell
./gradlew assembleStandardDebug
./gradlew assembleNowPlayingDebug
```

Outputs are written below `app/build/outputs/apk/standard/` and
`app/build/outputs/apk/nowPlaying/`. Android may require the signed GitHub build
to be uninstalled before installing a locally debug-signed build.

Run both unit-test variants with:

```shell
./gradlew testStandardDebugUnitTest testNowPlayingDebugUnitTest
```

## Permissions and privacy

- Playback capture uses Android's `MediaProjection` consent flow and audio-record
  permission.
- Nearby Devices access is used for receiver discovery on current Android
  versions.
- Notification Access exists only in the optional `nowPlaying` build and can be
  disabled independently inside Lampan.
- Receiver traffic stays on the local network. Lampan has no account system,
  analytics service, or cloud backend.

## Known limitations

- AirPlay buffering adds roughly two seconds of latency, making Lampan better for
  music, podcasts, and audiobooks than gaming or lip-synced video.
- DRM-protected apps can prohibit Android playback capture; Lampan cannot bypass
  that restriction.
- Native AirPlay 2 currently implements the realtime ALAC/NTP route, not buffered
  AAC/PTP playback.
- Mixed receiver groups can need a timing adjustment because different hardware
  can apply different fixed buffering delays.

## Project

- See the [changelog](CHANGELOG.md) for release history.
- Lampan requires Android 10 (API 29) or newer.
- Licensed under the [MIT License](LICENSE).
