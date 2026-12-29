#!/usr/bin/env bash
# shellcheck disable=SC2034  # The variables below are used by `debug`.
# Helpers for the end-to-end test in `scripts/test/e2e/debug`: configuration,
# logging, emulator control, QR code handling and artifact collection.
# This file is sourced, so it must not run anything itself.

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
ADB="$SDK/platform-tools/adb"
EMULATOR="$SDK/emulator/emulator"
PROTO_DIR="$SDK/emulator/lib"
SDKMANAGER="$SDK/cmdline-tools/latest/bin/sdkmanager"
AVDMANAGER="$SDK/cmdline-tools/latest/bin/avdmanager"
APK="${APK:-app/build/outputs/apk/debug/app-debug.apk}"
PKG="uk.gov.onelogin.sharing.testapp"
FLOWS="$GIT_ROOT/scripts/test/e2e/maestro"

case "$(uname -m)" in
  arm64 | aarch64) ABI="arm64-v8a" ;;
  *) ABI="x86_64" ;;
esac
SYSTEM_IMAGE="system-images;android-34;default;$ABI"

HOLDER_AVD="${HOLDER_AVD:-e2eHolder}"
VERIFIER_AVD="${VERIFIER_AVD:-e2eVerifier}"
HOLDER="emulator-5554"
VERIFIER="emulator-5556"
VERIFIER_GRPC_PORT=8556

# avdmanager follows XDG_CONFIG_HOME (set on GitHub's Ubuntu runners) but the
# emulator only searches $HOME/.android/avd. Pin one location for both.
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-$HOME/.android/avd}"
mkdir -p "$ANDROID_AVD_HOME"
BOOT_TIMEOUT="${BOOT_TIMEOUT:-600}"

# CI runners have no display, so render off-screen with the software GPU.
VERIFIER_DISPLAY_FLAGS=()
if [ -n "${CI:-}" ]; then
  VERIFIER_DISPLAY_FLAGS=(-no-window -gpu swiftshader_indirect)
fi

# Camera pose that frames the wall poster in the default virtual scene.
CAMERA_POSITION="0.60754967,0,1.3126472"
CAMERA_ROTATION="173.85349,19.297125,172.23384"

export MAESTRO_CLI_NO_ANALYTICS=1
export MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED=true

OUT="${OUT:-$GIT_ROOT/build/e2e}"
mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"

log() { echo "[$(date +%H:%M:%S)] $*"; }

fail() {
  log "FAIL: $*"
  collect_artifacts
  exit 1
}

# adb waits forever for a missing device, so only collect from online ones.
collect_artifacts() {
  local serial
  for serial in "$HOLDER" "$VERIFIER"; do
    [ "$("$ADB" -s "$serial" get-state 2>/dev/null)" = "device" ] || continue
    "$ADB" -s "$serial" exec-out screencap -p > "$OUT/$serial-final.png" 2>/dev/null || true
    "$ADB" -s "$serial" logcat -d > "$OUT/$serial-logcat.txt" 2>/dev/null || true
  done
  log "artifacts in $OUT"
}

# Creates the emulator if it doesn't exist yet.
ensure_avd() {
  "$EMULATOR" -list-avds | grep -qx "$1" && return
  log "creating AVD $1 ($SYSTEM_IMAGE)"
  yes 2> /dev/null | "$SDKMANAGER" --licenses > /dev/null 2>&1 || true
  "$SDKMANAGER" "emulator" "platform-tools" "$SYSTEM_IMAGE" > /dev/null
  echo no | "$AVDMANAGER" create avd -f -n "$1" -k "$SYSTEM_IMAGE" -d pixel_9 > /dev/null
}

# Waits for the emulator to finish booting. Fails if it takes longer than
# BOOT_TIMEOUT or the emulator process exits, showing the end of its log.
wait_for_boot() {
  local serial="$1" emulator_log="$2" start=$SECONDS
  until [ "$("$ADB" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do
    if ! pgrep -f "emulator.*-port ${serial#emulator-}" > /dev/null; then
      tail -20 "$emulator_log" || true
      fail "$serial emulator exited during boot"
    fi
    if [ $((SECONDS - start)) -ge "$BOOT_TIMEOUT" ]; then
      tail -20 "$emulator_log" || true
      fail "$serial did not boot within ${BOOT_TIMEOUT}s"
    fi
    sleep 3
  done
}

# Calls the verifier emulator's gRPC API: grpc <method> <json>
grpc() {
  grpcurl -plaintext -max-time 5 -import-path "$PROTO_DIR" -proto emulator_controller.proto \
    -d "$2" "127.0.0.1:$VERIFIER_GRPC_PORT" "android.emulation.control.EmulatorController/$1"
}

# Prints the Bluetooth service UUID inside an mdoc QR code payload.
qr_uuid() {
  python3 - "$1" <<'EOF'
import base64, sys
payload = sys.argv[1].removeprefix("mdoc:")
data = base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4))
i = data.find(bytes([0x0A, 0x50]))  # key 10 -> bstr(16): peripheral server UUID
u = data[i + 2:i + 18].hex()
print(f"{u[:8]}-{u[8:12]}-{u[12:16]}-{u[16:20]}-{u[20:]}")
EOF
}

# Prints the last logcat line from a device matching a pattern, minus its prefix.
last_log_line() {
  "$ADB" -s "$1" logcat -d | grep -E "$2" | tail -1 | sed 's/.*: //' | tr -d '\r'
}
