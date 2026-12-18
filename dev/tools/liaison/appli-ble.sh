#!/bin/sh
# Récepteur d'essai emballé en appli (sans icône dans le Dock), pour que macOS demande l'accès Bluetooth à « Récepteur mPLUME (essai) ».
# ./appli-ble.sh [options de main.swift]  — journal : dev/work/liaison/recv.log
D="$(cd "$(dirname "$0")" && pwd)"; OUT="$(cd "$D/../../work" && pwd)/liaison"; APP="$OUT/Récepteur mPLUME (essai).app"
mkdir -p "$APP/Contents/MacOS"
swiftc -O -swift-version 5 -target arm64-apple-macos14 -o "$APP/Contents/MacOS/recepteur" "$D/../../../../mFONTS/Sources/PlumeLink.swift" "$D/main.swift" "$D/L.swift" || exit 1
cat > "$APP/Contents/Info.plist" <<PL
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleIdentifier</key><string>fr.stephan.mplume.recepteur-essai</string>
<key>CFBundleName</key><string>Récepteur mPLUME (essai)</string>
<key>CFBundleExecutable</key><string>recepteur</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>LSUIElement</key><true/>
<key>NSBluetoothAlwaysUsageDescription</key><string>Essai de mPLUME : recevoir l'écriture de la tablette par Bluetooth.</string>
<key>NSLocalNetworkUsageDescription</key><string>Essai de mPLUME : recevoir l'écriture de la tablette par le réseau local.</string>
<key>NSBonjourServices</key><array><string>_mplume._tcp</string></array>
</dict></plist>
PL
codesign --force -s - "$APP" 2>/dev/null
open -g -n "$APP" --args --dossier "$OUT" "$@"
