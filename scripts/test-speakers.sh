#!/bin/sh
# Run two AirPlay 1 test speakers (shairport-sync classic) on the LAN.
# Each gets its own IP via a Docker macvlan network, advertises itself over
# mDNS like a real speaker, and records what it receives:
#   $OUT/<id>.raw   raw 16-bit LE stereo PCM, 44.1 kHz
#   $OUT/<id>.meta  shairport-sync metadata pipe (read by `meta`)
# See docs/testing-with-test-speakers.md.
set -eu

PARENT=${PARENT:-$(ip route show default | awk 'NR==1 {print $5}')}
SUBNET=${SUBNET:-192.168.0.0/24}
GATEWAY=${GATEWAY:-192.168.0.1}
LEFT_IP=${LEFT_IP:-192.168.0.240}
RIGHT_IP=${RIGHT_IP:-192.168.0.241}
OUT=${OUT:-$(pwd)/build/test-speakers}
IMAGE=mikebrady/shairport-sync:5.8.2-classic
NETWORK=lampan-lan

speaker() { # id ip name
    cat > "$OUT/$1.conf" <<EOF
general = { name = "Lampan Test $3"; port = 5000; udp_port_base = 6100; udp_port_range = 50; mdns_backend = "avahi"; };
metadata = { enabled = "yes"; include_cover_art = "yes"; pipe_name = "/out/$1.meta"; };
EOF
    docker rm -f "lampan-sps-$1" >/dev/null 2>&1 || true
    # run.sh starts dbus and avahi inside the container, then shairport-sync.
    docker run -d --name "lampan-sps-$1" --network "$NETWORK" --ip "$2" \
        -v "$OUT:/out" --entrypoint sh "$IMAGE" \
        -c "./run.sh -c /out/$1.conf -o stdout > /out/$1.raw 2> /out/$1.log" >/dev/null
    echo "Lampan Test $3 -> $2:5000"
}

case "${1:-}" in
up)
    mkdir -p "$OUT"
    docker network inspect "$NETWORK" >/dev/null 2>&1 ||
        docker network create -d macvlan --subnet "$SUBNET" --gateway "$GATEWAY" \
            -o parent="$PARENT" "$NETWORK" >/dev/null
    speaker left "$LEFT_IP" "Rear Left"
    speaker right "$RIGHT_IP" "Rear Right"
    ;;
meta)
    # The metadata pipes only fill while someone reads them.
    for id in left right; do
        (cat "$OUT/$id.meta" >> "$OUT/$id.meta.log" &)
    done
    echo "Logging metadata to $OUT/{left,right}.meta.log"
    ;;
down)
    docker rm -f lampan-sps-left lampan-sps-right >/dev/null 2>&1 || true
    docker network rm "$NETWORK" >/dev/null 2>&1 || true
    pkill -f "cat $OUT/" 2>/dev/null || true
    echo "Test speakers removed"
    ;;
*)
    echo "usage: $0 up|meta|down   (env: PARENT SUBNET GATEWAY LEFT_IP RIGHT_IP OUT)" >&2
    exit 2
    ;;
esac
