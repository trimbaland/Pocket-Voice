#!/usr/bin/env bash
# Boot a headless emulator, install the emulator build, run DeviceTest and collect screenshots.
set -euo pipefail
SDK="${ANDROID_HOME:?}"; OUT=qa/build/device; IMAGE='system-images;android-34;google_apis;x86_64'
mkdir -p "$OUT"
export PATH="$SDK/emulator:$SDK/platform-tools:$SDK/cmdline-tools/latest/bin:$PATH"
export ANDROID_AVD_HOME="${RUNNER_TEMP:-/tmp}/avd"; mkdir -p "$ANDROID_AVD_HOME"
(yes || true) | sdkmanager --licenses >/dev/null 2>&1 || true
sdkmanager --install emulator platform-tools "$IMAGE" >/dev/null
echo no | avdmanager create avd --force -n pocket -k "$IMAGE" -d pixel_6
emulator -avd pocket -no-window -no-snapshot -no-boot-anim -gpu swiftshader_indirect -no-metrics >"$OUT/emulator.log" 2>&1 &
trap 'adb emu kill >/dev/null 2>&1 || true' EXIT
timeout 300 adb wait-for-device
timeout 300 bash -c 'until [[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" == 1 ]]; do sleep 2; done'
for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $s 0; done
adb shell settings put secure show_ime_with_hard_keyboard 0
adb install -r -g app/build/outputs/apk/phone/debug/app-phone-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/phone/debug/app-phone-debug-androidTest.apk
adb logcat -c
timeout 900 adb shell am instrument -w com.ollie.pocket.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/device-test.txt" || true
adb logcat -d >"$OUT/logcat.txt" || true
adb pull /sdcard/Android/data/com.ollie.pocket/files/shots "$OUT/" || true
grep -q '^OK (' "$OUT/device-test.txt"
