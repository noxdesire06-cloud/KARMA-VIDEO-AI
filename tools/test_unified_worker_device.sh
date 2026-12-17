#!/usr/bin/env bash
# Run only on an explicitly selected ARM64 test device. No model downloads.
set -euo pipefail
[[ $# == 5 ]] || { echo "Usage: $0 SERIAL dual|cpu|vulkan APP_DIR TEST_APK OUTPUT_DIR" >&2; exit 2; }
serial=$1; backend=$2; app=$3; testapk=$4; out=$5
case "$backend" in
  dual) package="ai.karma.video.unified" ;;
  cpu|vulkan) package="ai.karma.video.unified.$backend" ;;
  *) exit 2 ;;
esac
device() { adb -s "$serial" "$@"; }
mkdir -p "$out"
[[ "$(device get-state)" == device ]]
device shell getprop ro.product.cpu.abilist | tr -d '\r' | grep -q arm64-v8a
(cd "$app" && sha256sum -c APK-SHA256.txt)
apk="$app/KARMA-VIDEO-AI-local-test.apk"
[[ -f "$apk" && -f "$testapk" ]]
# Do not uninstall or clear existing data, change network settings, or touch historical package.
device shell getprop ro.product.model > "$out/model.txt"
device shell getprop ro.soc.model > "$out/soc.txt"
device shell getconf PAGE_SIZE > "$out/page-size.txt" || true
device shell pm list features | grep -i vulkan > "$out/vulkan-features.txt" || true
device install -r "$apk"
device install -r "$testapk"
device shell pm list instrumentation | grep -F "$package.test/androidx.test.runner.AndroidJUnitRunner (target=$package)"
run_probe() {
  local test=$1 log=$2
  device shell am instrument -w -e class "$test" "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$log"
  grep -Eq 'OK \(1 test\)' "$log"
  ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed' "$log"
}
class=com.tiggy.qwenimage.engine.UnifiedWorkerAndroidTest
if [[ "$backend" == dual ]]; then
  run_probe "$class#cpuVersionProbeCompletesInIsolatedWorker" "$out/jni-cpu.txt"
  if grep -Fq 'android.hardware.vulkan.level' "$out/vulkan-features.txt"; then
    run_probe "$class#vulkanVersionProbeCompletesInIsolatedWorker" "$out/jni-vulkan.txt"
    printf '%s\n' "CPU and Vulkan JNI version and device enumeration probes passed; video generation and performance NOT tested." | tee "$out/result.txt"
  else
    printf '%s\n' "CPU JNI version and device enumeration probes passed; Vulkan skipped (feature unavailable); video generation and performance NOT tested." | tee "$out/result.txt"
  fi
else
  run_probe "$class" "$out/jni-test.txt"
  printf '%s\n' "JNI version probe passed; video generation and performance NOT tested." | tee "$out/result.txt"
fi
