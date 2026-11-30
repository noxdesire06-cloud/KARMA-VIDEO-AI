#!/usr/bin/env bash
set -euo pipefail
package=ai.karma.video
out=android-test-result
mkdir -p "$out"
collect_diagnostics() {
    adb logcat -d > "$out/logcat.txt" || true
    adb exec-out screencap -p > "$out/screen.png" || true
}
trap collect_diagnostics EXIT

tap_text() {
    local label=$1 mode=${2:-stay} xy
    for attempt in {1..10}; do
        adb shell uiautomator dump /sdcard/karma-screen.xml >/dev/null || true
        adb exec-out cat /sdcard/karma-screen.xml > "$out/screen.xml"
        if grep -q -i 'Pixel Launcher isn.t responding' "$out/screen.xml"; then
            adb shell am force-stop com.google.android.apps.nexuslauncher
            adb shell am start -n "$package/.MainActivity"
            sleep 1
            continue
        fi
        xy=$(python3 - "$label" "$out/screen.xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

expected = sys.argv[1].casefold()
try:
    tree = ET.parse(sys.argv[2])
except ET.ParseError:
    sys.exit(0)
for node in tree.iter("node"):
    labels = [node.get(key, "").casefold() for key in ("text", "content-desc")]
    if any(label.startswith(expected) for label in labels):
        bounds = re.findall(r"\d+", node.get("bounds", ""))
        if len(bounds) == 4:
            x1, y1, x2, y2 = map(int, bounds)
            if x2 > x1 and y2 > y1:
                print((x1+x2)//2, (y1+y2)//2)
                break
PY
        )
        if [[ -n "$xy" ]]; then
            if [[ "$mode" != check ]]; then
                adb shell input tap ${xy}
            fi
            return 0
        fi
        if [[ "$mode" == scroll ]]; then
            adb shell input swipe 250 650 250 320 300
        fi
        sleep 1
    done
    echo "Could not find UI label '$label'" >&2
    return 1
}

adb shell getprop ro.product.cpu.abilist | tee "$out/abi.txt" | grep arm64-v8a
(cd apk && sha256sum -c APK-SHA256.txt)
mapfile -t apks < <(find apk -name '*.apk')
[[ ${#apks[@]} == 1 ]]
adb install "${apks[0]}"
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell run-as "$package" mkdir -p files/omni_video
adb push fixture/result.webm /data/local/tmp/karma-wan-fixture.webm
adb shell "cat /data/local/tmp/karma-wan-fixture.webm | run-as $package sh -c 'cat > files/omni_video/wan-test.webm'"
adb shell rm /data/local/tmp/karma-wan-fixture.webm
sha256sum fixture/result.webm > "$out/fixture-host.sha256"
adb shell run-as "$package" sha256sum files/omni_video/wan-test.webm | tr -d '\r' > "$out/fixture-device.sha256"
if [[ $(cut -d ' ' -f1 "$out/fixture-host.sha256") != $(cut -d ' ' -f1 "$out/fixture-device.sha256") ]]; then
    echo "The Android input differs from the generated WAN fixture" >&2
    exit 1
fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
[[ $(adb shell settings get global airplane_mode_on | tr -d '\r') == 1 ]]

adb shell am force-stop com.google.android.apps.nexuslauncher
adb shell am start -W -n "$package/.MainActivity" | tee "$out/launch.txt"
grep -q 'Status: ok' "$out/launch.txt"
tap_text 'Générer hors ligne'
tap_text 'Share video' scroll
tap_text 'Share as MP4'
for attempt in {1..30}; do
    mp4=$(adb shell run-as "$package" find cache files -name 'wan-test_*.mp4' | tr -d '\r' | head -1)
    [[ -z "$mp4" ]] || break
    sleep 1
done
[[ -n "$mp4" ]]
adb exec-out run-as "$package" cat "$mp4" > "$out/wan-android.mp4"
ffprobe -v error -select_streams v:0 -count_frames \
    -show_entries stream=codec_name,width,height,nb_read_frames:stream_side_data=rotation -of json "$out/wan-android.mp4" |
    tee "$out/export.json"
jq -e '
  .streams[0] |
  ((.side_data_list // []) | map(.rotation // 0) | first // 0) as $rotation |
  (if ($rotation % 180) != 0 then [.height, .width] else [.width, .height] end) as $display |
  .codec_name == "h264" and .nb_read_frames == "5" and $display == [256, 448]
' "$out/export.json"
ffmpeg -v error -i "$out/wan-android.mp4" -map 0:v -f framehash "$out/framehash.txt"
unique=$(awk -F, '!/^#/ {gsub(/ /, "", $6); print $6}' "$out/framehash.txt" | sort -u | wc -l)
[[ "$unique" == 5 ]]
adb shell input keyevent KEYCODE_BACK
tap_text 'Open sidebar'
tap_text 'Models'
tap_text 'Video'
tap_text 'Import WAN files' check
