# Testing with Docker test speakers

Two AirPlay 1 receivers (shairport-sync classic) running in Docker, each with
its own IP on your LAN. A phone discovers them like real speakers, and each
one records the audio and metadata it receives, so you can check stereo
channels, test tones and now-playing info without real hardware.

## Requirements

- Docker on a Linux machine with a **wired** connection to the LAN. Docker
  macvlan networks generally don't work over Wi-Fi.
- Two free IPs on the LAN, outside or at the edge of the router's DHCP pool.
- The phone on the same network.

## Start

```sh
scripts/test-speakers.sh up      # "Lampan Test Rear Left/Right" at .240 / .241
scripts/test-speakers.sh meta    # start logging received metadata
```

Override the defaults with environment variables when your network differs:
`PARENT` (wired interface), `SUBNET`, `GATEWAY`, `LEFT_IP`, `RIGHT_IP`, and
`OUT` (where recordings go, default `build/test-speakers`).

In Lampan, tap **Find speakers**. Both test speakers should appear.

## Check

- **Stereo pair**: select both, accept "Play as a stereo pair?" (or set Left only
  and Right only from ⋮ → Audio channel), tap **Play left/right test**, then:

  ```sh
  scripts/analyze-test-speakers.py channels build/test-speakers 8
  ```

  Rear Left should show only `lo/lo` and Rear Right only `HI/HI`. A Mono speaker
  shows `lo` then `HI`; a Stereo speaker shows `lo/.` then `./HI`.

- **Level**: `scripts/analyze-test-speakers.py level build/test-speakers`. Peaks
  of a few thousand are normal; tens mean the phone's media volume is very low.
- **Now-playing**: play a song with artwork, then
  `scripts/analyze-test-speakers.py meta build/test-speakers`.

## Stop

```sh
scripts/test-speakers.sh down
```

## Notes

- The host can't reach its own macvlan containers, so test from the phone, not
  from the machine running Docker.
- shairport-sync classic answers `GET /info` with 501. Lampan treats that as
  reachable, so these speakers show as available.
- Recordings grow by about 10 MB per minute while streaming.
- **Emulator** testing is possible but awkward: the emulator's NAT hides the
  phone's UDP timing ports from the receiver, so they must be forwarded with
  `adb emu redir add udp:PORT:PORT`. Chrome's audio also isn't capturable
  there. Use a real phone when you can.
