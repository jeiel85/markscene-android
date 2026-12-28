#!/usr/bin/env bash
set -euo pipefail

wait_for_emulator() {
  adb wait-for-device

  local boot_completed=""
  local sdk_level=""
  for _ in $(seq 1 90); do
    boot_completed="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    sdk_level="$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' || true)"
    if [[ "$boot_completed" == "1" && "$sdk_level" =~ ^[0-9]+$ && "$sdk_level" -ge 21 ]]; then
      adb shell cmd package list packages >/dev/null
      return 0
    fi
    sleep 5
  done

  echo "Emulator is not ready: boot=$boot_completed sdk=$sdk_level"
  adb devices -l || true
  return 1
}

retry_adb_install() {
  local apk_path="$1"

  for attempt in $(seq 1 5); do
    echo "Installing $apk_path (attempt $attempt/5)"
    if adb install -r "$apk_path"; then
      return 0
    fi
    adb shell cmd package list packages >/dev/null || true
    sleep 10
  done

  echo "Failed to install $apk_path after retries"
  return 1
}

wait_for_emulator
retry_adb_install app/build/outputs/apk/debug/app-debug.apk
retry_adb_install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# `am instrument` 는 테스트가 실패해도 0 으로 끝나므로, 출력에서 통과 여부를 직접 확인한다.
instrument_output="$(adb shell am instrument -w com.markscene.app.test/androidx.test.runner.AndroidJUnitRunner | tr -d '\r')"
echo "$instrument_output"
if ! grep -q '^OK (' <<<"$instrument_output"; then
  echo "Instrumentation tests did not pass"
  exit 1
fi

# 릴리스 빌드(R8)를 켜서 몇 초 뒤에도 살아 있는지, 첫 화면이 어떤지 본다.
mkdir -p device-out
adb uninstall com.markscene.app.test >/dev/null || true
adb uninstall com.markscene.app >/dev/null || true
retry_adb_install app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n com.markscene.app/.MainActivity
sleep 8
adb exec-out screencap -p > device-out/release-first-screen.png
adb logcat -d > device-out/logcat.txt
if ! adb shell pidof com.markscene.app; then
  grep -A40 'FATAL EXCEPTION' device-out/logcat.txt || true
  echo "Release build did not stay alive"
  exit 1
fi

# 배포된 2.6.13 에서 올렸을 때 기록이 남는지 본다. 서명이 달라 디버그 키로 다시 서명한 사본을 쓴다.
signer="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)/apksigner"
curl -fsSL -o old-release.apk https://github.com/jeiel85/markscene-android/releases/download/v2.6.13/MarkScene-v2.6.13.apk
"$signer" sign --ks keystore/debug.keystore --ks-pass pass:android --key-pass pass:android --out old-signed.apk old-release.apk
python3 .github/scripts/check_upgrade.py old-signed.apk app/build/outputs/apk/release/app-release.apk device-out
