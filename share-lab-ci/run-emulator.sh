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
adb install --no-incremental -r out/fixture.apk
adb shell dumpsys webviewupdate | grep -m1 'Current WebView package' || true
# The apps have no Internet permission. Each scenario starts from a fresh process.
run_case() {
  local scenario="$1" criteria="$2" tries="$3" logs=''
  adb shell am force-stop com.truedetector.sharelab
  adb shell am force-stop com.truedetector.sharefixture
  adb logcat -c
  adb shell am start -W -n com.truedetector.sharefixture/.SenderActivity --es mode "$scenario"
  for attempt in $(seq 1 "$tries"); do
    logs="$(adb logcat -d -s TDShareLab:I TDShareFixture:I '*:S')"
    if grep -Eq 'TD_SHARELAB_(WEB_ERROR|RENDER_GONE|INVALID_INTENT|READ_ERROR)' <<<"$logs"; then
      printf '%s\n' "$logs"; return 1
    fi
    if grep -Eq "$criteria" <<<"$logs"; then
      printf '%s\n' "$logs"
      if [ "$scenario" = deny ]; then
        ! grep -Eq 'TD_SHARELAB_(GRANT|READ_OK|RESULT_)' <<<"$logs" || return 1
      else
        grep -q 'TD_SHARELAB_GRANT' <<<"$logs" && grep -q 'TD_SHARELAB_READ_OK' <<<"$logs" || return 1
      fi
      echo "PASS: $scenario"
      return 0
    fi
    sleep 2
  done
  printf '%s\n' "$logs"
  adb shell dumpsys activity activities | grep -m4 -E 'com.truedetector.sharelab|ResumedActivity' || true
  return 1
}
failed=0
run_case extra 'TD_SHARELAB_RESULT_(NEGATIVE|POSITIVE|INCONCLUSIVE)' 35 || failed=1
run_case clip 'TD_SHARELAB_RESULT_(NEGATIVE|POSITIVE|INCONCLUSIVE)' 35 || failed=1
run_case deny 'TD_SHARELAB_DENIED' 8 || failed=1
test "$failed" -eq 0
if test -n "${GITHUB_STEP_SUMMARY:-}"; then
  printf '%s\n' 'API 35 x86_64: separate sender installed; no grant denied; EXTRA_STREAM and ClipData with temporary read grants returned inference results. Synthetic fixture with no EOS marker, not actual WhatsApp.' >> "$GITHUB_STEP_SUMMARY"
fi
