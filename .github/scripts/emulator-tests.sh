#!/usr/bin/env bash
# Runs inside the emulator job. Installs the debug + test APKs, runs instrumentation tests,
# pulls screenshots, then smoke-tests the minified release APK.
set -x
OUT=emu-out
mkdir -p "$OUT"
adb wait-for-device
adb shell settings put global window_animation_scale 0
# The emulator's own launcher is slow on CI and can raise ANR dialogs over the app; hide system error dialogs.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb logcat -c

APP=$(ls apks/**/*x86_64*debug*.apk apks/*x86_64*debug*.apk 2>/dev/null | head -1)
[ -z "$APP" ] && APP=$(find apks -name '*x86_64*.apk' | grep -v androidTest | head -1)
TEST=$(find apks -name '*androidTest*.apk' | head -1)
echo "app=$APP test=$TEST"
adb install -r -g "$APP" || exit 1
adb install -r -g "$TEST" || exit 1

adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb shell am instrument -w -r \
  -e class com.loxry.browser.BrowserInstrumentedTest \
  com.loxry.browser.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/instrumentation.txt"
STATUS=$?
grep -q "FAILURES!!!\|INSTRUMENTATION_FAILED\|Process crashed" "$OUT/instrumentation.txt" && STATUS=1
grep -q "^OK (" "$OUT/instrumentation.txt" || STATUS=1

adb pull /sdcard/Android/data/com.loxry.browser.debug/files/screenshots "$OUT/screenshots" || true
adb logcat -d > "$OUT/logcat-debug.txt"

# Release (R8-minified, signed) APK smoke test: install, launch, open a site, make sure it stays alive.
REL=$(find release -name '*x86_64*.apk' | head -1)
if [ -n "$REL" ]; then
  adb logcat -c
  adb install -r -g "$REL" && echo "release install OK" | tee -a "$OUT/release-smoke.txt"
  adb shell am start -W -a android.intent.action.VIEW -d "https://example.com/" -n com.loxry.browser/.MainActivity | tee -a "$OUT/release-smoke.txt"
  sleep 25
  PID=$(adb shell pidof com.loxry.browser)
  echo "release pid after 25s: $PID" | tee -a "$OUT/release-smoke.txt"
  adb shell screencap -p /sdcard/release.png && adb pull /sdcard/release.png "$OUT/release-launch.png"
  adb logcat -d > "$OUT/logcat-release.txt"
  grep -E "FATAL EXCEPTION|AndroidRuntime: Process: com.loxry.browser" "$OUT/logcat-release.txt" | tee -a "$OUT/release-smoke.txt"
  [ -z "$PID" ] && STATUS=1
fi
exit $STATUS
