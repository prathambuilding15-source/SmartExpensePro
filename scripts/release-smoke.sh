#!/usr/bin/env bash
# Installs the optimised release APK on the emulator, launches it and fails if it crashes.
set -u
PKG=com.smartexpense.pro
adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install -r SmartExpensePro.apk
adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 12
# Random taps on the first screens (setup / language) to shake out crashes
adb shell monkey -p "$PKG" --pct-syskeys 0 --throttle 150 -s 42 400 || true
sleep 3
echo "----- crash buffer -----"
adb logcat -d -b crash | tail -80
if adb logcat -d -b crash | grep -q "$PKG"; then
  echo "RELEASE_SMOKE: CRASH DETECTED"
  adb logcat -d | grep -B2 -A40 "FATAL EXCEPTION" | head -120
  exit 1
fi
echo "RELEASE_SMOKE: OK"
