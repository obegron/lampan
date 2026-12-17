#!/usr/bin/env python3
"""Inspect what the test speakers from scripts/test-speakers.sh received.

  analyze-test-speakers.py channels DIR [SECONDS]
      Per 0.25 s slice, which test tone each output channel carries:
      'lo' = 440 Hz (left test tone), 'HI' = 880 Hz (right test tone),
      '.' = silence. Run right after pressing "Play left/right test".
  analyze-test-speakers.py level DIR [SECONDS]
      Peak sample level per second, to check the stream isn't near-silent.
  analyze-test-speakers.py meta DIR
      Title, artist, album, artwork and progress received as metadata.
"""
import base64
import math
import os
import re
import struct
import sys

RATE = 44100


def tail_frames(path, seconds):
    size = os.path.getsize(path)
    with open(path, "rb") as f:
        # Align to the end: run.sh prints a startup line before the PCM.
        f.seek(max(0, size - int(seconds * RATE) * 4))
        data = f.read()
    data = data[len(data) % 4:]
    samples = struct.unpack("<%dh" % (len(data) // 2), data)
    return samples[0::2], samples[1::2]


def goertzel(x, hz):
    k = 2 * math.cos(2 * math.pi * hz / RATE)
    s1 = s2 = 0.0
    for v in x:
        s1, s2 = v + k * s1 - s2, s1
    return math.sqrt(max(s1 * s1 + s2 * s2 - k * s1 * s2, 0)) / max(len(x), 1)


def channels(directory, seconds):
    n = RATE // 4
    for side in ("left", "right"):
        left, right = tail_frames(os.path.join(directory, side + ".raw"), seconds)
        cells = []
        for i in range(0, len(left) - n + 1, n):
            def tone(x):
                lo, hi = goertzel(x[i:i + n], 440), goertzel(x[i:i + n], 880)
                return "." if max(lo, hi) < 2 else ("lo" if lo > hi else "HI")
            cells.append(tone(left) + "/" + tone(right))
        print(f"{side:5s} out L/R: " + " ".join(cells))


def level(directory, seconds):
    for side in ("left", "right"):
        left, right = tail_frames(os.path.join(directory, side + ".raw"), seconds)
        peaks = [max(map(abs, left[i:i + RATE] + right[i:i + RATE]), default=0)
                 for i in range(0, len(left), RATE)]
        print(f"{side:5s} peak per second: {peaks}")


ITEM = re.compile(
    r"<item><type>(\w+)</type><code>(\w+)</code><length>(\d+)</length>"
    r'(?:\s*<data encoding="base64">\s*([^<]*)</data>)?')


def meta(directory):
    for side in ("left", "right"):
        path = os.path.join(directory, side + ".meta.log")
        if not os.path.exists(path):
            print(f"{side}: no metadata log (run `test-speakers.sh meta` first)")
            continue
        print(f"== {side}")
        last = None
        for m in ITEM.finditer(open(path, errors="replace").read()):
            code = bytes.fromhex(m.group(2)).decode("latin1")
            if code not in ("minm", "asar", "asal", "PICT", "prgr"):
                continue
            data = base64.b64decode(m.group(4) or "")
            value = f"{len(data)} bytes" if code == "PICT" else data.decode("utf-8", "replace")
            line = {"minm": "title", "asar": "artist", "asal": "album",
                    "PICT": "artwork", "prgr": "progress"}[code] + ": " + value
            if line != last:
                print("  " + line)
                last = line


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    command, directory = sys.argv[1], sys.argv[2]
    seconds = float(sys.argv[3]) if len(sys.argv) > 3 else 10
    {"channels": lambda: channels(directory, seconds),
     "level": lambda: level(directory, seconds),
     "meta": lambda: meta(directory)}.get(command, lambda: sys.exit(__doc__))()
