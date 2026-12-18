#!/bin/sh
# Récepteur d'essai sur le Mac : le PlumeLink.swift de mFONTS, sans interface. ./recepteur.sh [--ble]
D="$(cd "$(dirname "$0")" && pwd)"; OUT="$D/../../work/liaison"; mkdir -p "$OUT"
swiftc -O -swift-version 5 -target arm64-apple-macos14 -o "$OUT/plume-recv" "$D/../../../../mFONTS/Sources/PlumeLink.swift" "$D/main.swift" "$D/L.swift" || exit 1
cd "$OUT" && exec ./plume-recv "$@"
