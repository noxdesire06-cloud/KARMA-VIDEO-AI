#!/usr/bin/env bash
# Run from a host with adb and an extracted engine-arm64 artifact.
set -euo pipefail
bin_dir="${1:?Usage: check_unified_engine.sh BIN_DIR}"
test -f "$bin_dir/sd-cli"
adb get-state
abi=$(adb shell getprop ro.product.cpu.abi | tr -d '\r')
[[ "$abi" == arm64-v8a ]] || { echo "Unsupported ABI: $abi"; exit 1; }
remote="/data/local/tmp/karma-engine-probe-$$"
adb shell mkdir -p "$remote"
trap 'adb shell rm -rf "$remote"' EXIT
adb push "$bin_dir/." "$remote/"
adb shell chmod 700 "$remote/sd-cli"
adb shell "cd '$remote' && LD_LIBRARY_PATH='$remote' ./sd-cli --help" | tee engine-device-help.txt
test -s engine-device-help.txt
echo "CLI startup verified only; model inference and video quality remain untested."
