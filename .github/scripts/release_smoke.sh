#!/usr/bin/env bash
# Installs the minified release APK on the emulator, opens it, and fails if it crashes or quits.
# Debug builds don't shrink, so only this catches code the shrinker (R8) removed by mistake.
# Usage: release_smoke.sh <package> <apk>
set -u
PKG="$1"; APK="$2"
adb wait-for-device
adb logcat -c || true
adb install -r "$APK" || { echo "::error::The release APK didn't install"; exit 1; }
# The launcher entry, whatever the activity's class is called.
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 30
# Rotate and come back once, which recreates the screens.
adb shell settings put system accelerometer_rotation 0 || true
adb shell settings put system user_rotation 1 || true
sleep 6
adb shell settings put system user_rotation 0 || true
sleep 6
adb shell input keyevent KEYCODE_HOME; sleep 3
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 8
CRASHES=$(adb logcat -d -b crash | grep -c "$PKG" || true)
ALIVE=$(adb shell pidof "$PKG" | tr -d '\r')
if [ "$CRASHES" != "0" ] || [ -z "$ALIVE" ]; then
  echo "::error::The release build crashed or quit (crash lines: $CRASHES, running: ${ALIVE:-no})"
  adb logcat -d -b crash | tail -80
  exit 1
fi
echo "The release build opened and kept running (pid $ALIVE), with no crash."
