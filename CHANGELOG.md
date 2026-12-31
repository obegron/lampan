# Changelog

## v0.9.1

- Lampan now follows your phone's language preferences. Open Settings → Language
  to choose a language for Lampan or return to System default.
- In addition to English, both builds now support German, Spanish, French,
  Hindi, Indonesian, Japanese, Brazilian Portuguese, Russian, Swedish and
  Simplified Chinese.
- Fix a bug that hid saved speakers when you reopened Lampan after deselecting
  the last speaker.

## v0.9.0

- Add a player view while streaming. A "Now playing" bar on the main screen
  opens it, showing the artwork, title and artist, speaker volume and Stop.
  With several speakers, tap the speaker names to set each one's volume.
- In the Now Playing build, control the app that is playing from Lampan:
  play/pause, next and previous, shown only when that app supports them.
- Show the song's position and length, and drag to jump within the song when
  the app that is playing allows seeking.
- Tint the player background from the artwork, clamped so dark mode stays dark
  and light mode stays pale, whatever the cover's colours. Without artwork the
  Lampan logo is shown.
- The player fits landscape and large text, and stays open across rotation.
- Ignore a second play/pause tap within 1.5 seconds, since speakers keep
  playing briefly after a pause.
- The Stop streaming button on the main screen now matches the player's.

## v0.8.0

- Pair with TVs that show a code on screen. "Show code on speaker or TV" now
  keeps the connection open while you type the code, so TVs set to require a
  code (such as Sony Bravia set to "first time only") pair and stream. A wrong
  code offers a new one.
- Offer code pairing even when a password is saved, so switching a TV from
  password to code no longer requires forgetting the password first.
- When a receiver no longer accepts Lampan's saved pairing or password,
  forget it and explain how to pair again instead of showing an RTSP error.
- Show how long to wait when a receiver pauses pairing after wrong codes.

## v0.7.1

- Show AirPlay 1 receivers as available whenever they answer the status check,
  including shairport-sync 4.3, which replies with an error status. Streaming
  to them already worked (thanks lePaulo for the report, #72).

## v0.7.0

- Add a per-speaker audio channel: Stereo, Left only, Right only or Mono. Two
  speakers can now play as a stereo pair, for example a pair of rear speakers.
  Speakers named "left" and "right" get a one-tap pairing suggestion, the
  Volume card warns when a channel isn't playing on any speaker, and a
  left/right test tone checks the setup.
- Send now-playing title, artist, album, artwork and progress to AirPlay 1
  receivers. Receivers show "Lampan" until song information is available.
- Ask for notification access while streaming, so song information can be
  shown on speakers and TVs without visiting Settings first.
- Show legacy AirPlay 1 receivers that don't support status checks, such as
  shairport-sync, as available instead of unavailable.
- Fix speakers discovered at an IPv6 address failing to connect, and parse
  bracketed IPv6 addresses (thanks lePaulo, #71).
- Select several nearby speakers and add them together. Speakers already in
  your list aren't offered again.
- Show every saved speaker instead of a three-row list that scrolled on its own.
- Hide Connection options for speakers with no protocol choice.
- Multi-speaker playback is no longer marked experimental.

## v0.6.4

- Fix AirPlay 1 playback on Kodi/LibreELEC receivers by announcing an
  RSA-wrapped AES key and IV and encrypting audio packets when the receiver
  does not implement auth-setup.
- Report the actual app version in the AirPlay 1 User-Agent header.

## v0.6.3

- Fix AirPlay 1 connections to ShairportQt and other legacy receivers that
  return an empty response or report no support for the optional auth-setup
  request. Authentication failures and malformed public-key replies still
  report errors.
- Stop logging shared-secret bytes during AirPlay 1 connection setup.

## v0.6.2

- Add individual speaker volume controls alongside a group volume slider that
  preserves the relative balance between speakers.
- Add an optional "Mute phone while streaming" setting that restores phone
  media sound when streaming stops.

## v0.6.1

- Enable R8 optimization and resource shrinking for release APKs.
- Preserve Bouncy Castle provider classes used by AirPlay encryption.

## v0.6.0

- Anchor group playback and NTP responses to a shared monotonic clock with
  sample-level precision. Speaker joins preserve existing receiver timelines,
  and live delay changes shift the established mapping instead of resetting it.
- Add microphone calibration while streaming: move near each speaker, measure
  three quiet chirps, then verify the calculated delays in a second pass before
  saving. Cancellation restores previous settings and leaving the screen stops
  recording. Calibration remains experimental across phone/speaker combinations.
- Request the same two-second render latency on AirPlay 1 and AirPlay 2,
  removing the sender's 1.75-second latency mismatch in mixed groups. This also
  increases standalone AirPlay 1 buffering; acoustic alignment still needs
  verification on hardware.
- Start saved group timing corrections at zero for the corrected latency model.

## v0.5.2

- Exclude Android Gradle Plugin dependency metadata from APK signing blocks for
  F-Droid scanner compatibility.
- Publish both the Standard and opt-in Now Playing APKs in GitHub releases.

## v0.5.1

- Correct the Android version name and code after the `v0.5.0` tag retained
  the previous internal `0.4.9` version.
- Make source-revision metadata deterministic so independent builds of the same
  tag can be compared for reproducibility.
- Add upstream F-Droid/Fastlane listing metadata.

## v0.5.0

- Scope remembered receiver lists to the current Wi-Fi network while safely
  migrating reachable receivers saved by older versions.
- Add manual per-group receiver delay controls with a selectable timing
  reference for improving multi-device synchronization.
- Add long-press receiver management with configure and remove actions.
- Allow a selected receiver to be detached or added while streaming.
- Add a new adaptive lamp-and-audio application icon.

## v0.4.2

- Allow experimental groups containing AirPlay 1, AirPlay 2, or a mix of both.
- Map each receiver's independent RTP counter to one future NTP start anchor.
- Preserve that RTP-to-NTP mapping in periodic sync packets instead of losing
  the scheduled group offset after the first sync interval.

## v0.4.1

- Sign GitHub release APKs with one backed-up, long-lived Lampan release key
  instead of the temporary debug key created by each GitHub Actions runner.
- Verify the expected signing-certificate fingerprint before publishing the APK.
- Require one final reinstall for v0.4.1; later releases will install as normal
  updates because they retain the same signing identity.

## v0.4.0

- Add native AirPlay 2 audio streaming alongside the existing AirPlay 1 path.
- Discover both `_raop._tcp` and `_airplay._tcp` receivers, merge duplicate device records, and choose the appropriate streaming path automatically.
- Use one Stream action after device selection; keep the protocol choice only as a fallback for manually entered addresses.
- Prefer the broadly compatible AirPlay 1 route when a receiver advertises both
  transports, while allowing a remembered per-device AirPlay 2 choice for
  receivers such as the Sony Bravia. This keeps Sonos/Symfonisk on AirPlay 1
  because their native AirPlay 2 route requires privileged PTP ports.
- Allow selecting multiple known AirPlay 2 receivers, prepare every session before capture, and fan out identical PCM using one shared RTP/NTP start mapping.
- Remember multiple receiver capability records, restore the last selected transport, and list known receivers separately from the add-device scan/manual flow.
- Probe `GET /info` while idle to show receiver availability and verify the stable receiver identity before reusing a remembered address.
- Treat AirPlay `deviceID` and pairing identity (`pi`) as aliases for the same receiver, preventing false address-change warnings after discovery.
- Probe and display reachability independently for every selected receiver instead of showing status only for the primary group member.
- Complete HomeKit pair-setup and pair-verify, then establish encrypted RTSP control and reverse event channels.
- Add NTP session timing, RECORD/stream SETUP, fixed-frame ALAC encoding, encrypted realtime RTP, sync, feedback, and retransmission handling.
- Encrypt persisted AirPlay 2 receiver credentials and successfully authenticated receiver passwords with Android Keystore, and exclude them from backups.
- Show pairing, verification, encrypted-control, and failure checkpoints in Lampan's on-phone session log.
- Keep routine AirPlay 2 feedback exchanges quiet and report one compact stream-health message per minute.
- Send volume changes when the slider is released and suppress their routine wire dump.
- Announce initial DMAP track metadata before sending PCM for improved AirPlay 2 receiver compatibility.
- Try the standard `3939` transient setup value automatically when an AirPlay 2 receiver has no saved or entered password, remembering it only after successful authentication.
- Format AirPlay volume parameters with protocol-required decimal points regardless of the phone locale.
- Accept custom AirPlay passwords and normalize eight-digit displayed HomeKit codes.
- Repair AirPlay 1 startup on Sonos/Symfonisk by restoring the proven RECORD,
  volume, progress, sync, and silent-preroll sequence, with explicit timing-port
  health logging.

## v0.3.2

- Fix audio capture startup on current Android targets by registering the required `MediaProjection.Callback` before starting playback capture.
- Keep Android's required playback-capture audio permission flow, but avoid asking again once permission is already granted and clarify the denial message.
- Release `AudioRecord` more defensively when capture stops or startup fails.
