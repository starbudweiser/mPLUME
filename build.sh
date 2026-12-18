#!/bin/sh
# Compile mPLUME hors ligne. ./build.sh [install]
cd "$(dirname "$0")" || exit 1
T="$HOME/Library/Caches/mSYNCH-AndroidTools"
export JAVA_HOME="$T/jdk17/Contents/Home"
[ -d "$JAVA_HOME" ] || JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
GRADLE="$T/gradle-8.9/bin/gradle"
[ -x "$GRADLE" ] || GRADLE=$(ls -d "$HOME"/.gradle/wrapper/dists/gradle-8.*-bin/*/gradle-8.*/bin/gradle | tail -1)
"$GRADLE" --offline -q assembleRelease || exit 1
mkdir -p dev/work/apk && cp app/build/outputs/apk/release/app-release.apk dev/work/apk/mPLUME.apk
if [ "$1" = install ]; then
    adb install -r dev/work/apk/mPLUME.apk || exit 1
    adb shell cmd package compile -m speed -f fr.stephan.mplume
fi
