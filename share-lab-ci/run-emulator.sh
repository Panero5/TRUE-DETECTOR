#!/usr/bin/env bash
set -euo pipefail

image='system-images;android-35;google_apis;x86_64'
test -r /dev/kvm && test -w /dev/kvm
export ANDROID_USER_HOME="${RUNNER_TEMP:-/tmp}/td-android-user"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
unset ANDROID_SDK_HOME
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | avdmanager create avd --force --name tdshareci --package "$image" --path "$ANDROID_AVD_HOME/tdshareci.avd"
test -s "$ANDROID_AVD_HOME/tdshareci.ini"
emulator -list-avds | grep -Fx tdshareci
emulator -avd tdshareci -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 4096 -cores 4 -accel on > emulator.log 2>&1 &
emu=$!
cleanup(){ adb emu kill >/dev/null 2>&1 || true; kill "$emu" >/dev/null 2>&1 || true; }
trap cleanup EXIT
adb start-server
for j in $(seq 1 90); do
  if test "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1; then break; fi
  if ! kill -0 "$emu"; then tail -30 emulator.log; exit 1; fi
  sleep 3
done
test "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
adb shell input keyevent 82
adb install --no-incremental -r out/receiver.apk
# Query the platform's implicit SEND resolution; do not address a component.
check_mime(){
  local mime="$1" expected="$2" found=no answer
  answer="$(adb shell cmd package query-activities --brief -a android.intent.action.SEND -c android.intent.category.DEFAULT -t "$mime" -p com.truedetector.sharelab)"
  if grep -Fq 'com.truedetector.sharelab/.ShareActivity' <<<"$answer"; then found=yes; fi
  printf 'IMPLICIT_SEND type=%s visible=%s\n' "$mime" "$found"
  if [ "$found" != "$expected" ]; then printf '%s\n' "$answer"; return 1; fi
}
fail=0
check_mime 'audio/ogg' yes || fail=1
check_mime 'audio/opus' yes || fail=1
check_mime 'application/ogg' yes || fail=1
check_mime 'application/octet-stream' no || fail=1
check_mime 'text/plain' no || fail=1
test "$fail" -eq 0
