#!/usr/bin/env bash
# Sourced after the offline APK UI test so it can reuse its document-picker helper.
fixtures="$out/song-fixtures"
mkdir -p "$fixtures"
ffmpeg -v error -y -f lavfi \
    -i 'aevalsrc=0.65*sin(2*PI*660*t)*(between(t\,1.5\,1.675)+between(t\,3\,3.175)):s=48000:d=4' "$fixtures/karma-song.wav"
ffmpeg -v error -y -f lavfi -i 'color=c=red:size=256x256' -frames:v 1 -threads 1 "$fixtures/karma-shot-A.png"
ffmpeg -v error -y -f lavfi -i 'color=c=blue:size=256x256' -frames:v 1 -threads 1 "$fixtures/karma-shot-B.png"
for item in "$fixtures"/*; do
    adb push "$item" "/sdcard/Download/$(basename "$item")"
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
        -d "file:///sdcard/Download/$(basename "$item")" >/dev/null
done

open_downloads() {
    tap_text 'Show roots'
    adb shell uiautomator dump /sdcard/karma-screen.xml >/dev/null
    adb exec-out cat /sdcard/karma-screen.xml > "$out/document-roots.xml"
    local model root
    model=$(adb shell getprop ro.product.model | tr -d '\r')
    root=$(python3 - "$out/document-roots.xml" "$model" <<'PY'
import sys
import xml.etree.ElementTree as ET

model = sys.argv[2].casefold()
labels = [n.get("text", "") for n in ET.parse(sys.argv[1]).iter("node")]
for label in labels:
    folded = label.casefold()
    if folded in (model, "internal storage", "pixel 6") or folded.startswith("sdk_gphone"):
        print(label)
        break
PY
    )
    if [[ -n "$root" ]]; then
        tap_text "$root"
        tap_text 'Download'
    else
        tap_text 'Downloads'
        adb shell uiautomator dump /sdcard/karma-screen.xml >/dev/null
        adb exec-out cat /sdcard/karma-screen.xml > "$out/screen.xml"
        if grep -q 'text="Download"' "$out/screen.xml"; then tap_text 'Download'; fi
    fi
}

tap_text 'Créer'
tap_text 'Créer un clip musical'
tap_text 'Importer le morceau'
open_downloads
tap_text 'karma-song'
tap_text 'Changer de morceau' check
tap_text 'Caler les images sur le morceau' check
adb exec-out run-as "$package" cat shared_prefs/karma_song_draft.xml > "$out/rhythm-draft.xml"
grep -q 'name="song_duration_ms" value="4000"' "$out/rhythm-draft.xml"
grep -q 'name="rhythm_accents_ms">[^<]' "$out/rhythm-draft.xml"
tap_text 'Assembler des images avec ce morceau'

# DocumentsUI uses long press to start multi-selection. Derive the target from its label.
tap_text 'karma-shot-A.png' check
read -r x y < <(python3 - "$out/screen.xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

for node in ET.parse(sys.argv[1]).iter("node"):
    if any(node.get(attr, "").startswith("karma-shot-A.png") for attr in ("text", "content-desc")):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
adb shell input swipe "$x" "$y" "$x" "$y" 800
tap_text 'karma-shot-B.png'
tap_text 'Select'
tap_text 'Ordre des images' check
cp "$out/screen.xml" "$out/rhythm-timeline.xml"
python3 - "$out/rhythm-timeline.xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

labels = [node.get("text", "") for node in ET.parse(sys.argv[1]).iter("node")]
cut = next(float(match[1].replace(",", ".")) for label in labels
           if (match := re.search(r"0,00\s+–\s+(\d+,\d+) s", label)))
assert 1.45 <= cut <= 1.55, cut
print(f"Verified the preview cut at {cut} seconds")
PY
tap_text 'Continuer'
tap_text 'Save'
tap_text 'Carré 720'
tap_text 'OK'
exported=$(adb shell 'find /sdcard/ -name KARMA-montage.mp4 -type f 2>/dev/null | head -n 1' | tr -d '\r')
[[ -n "$exported" ]]
adb pull "$exported" "$out/music-flipbook.mp4"
ffprobe -v error -show_entries stream=codec_type,codec_name,width,height,avg_frame_rate,duration -of json \
    "$out/music-flipbook.mp4" | tee "$out/music-flipbook.json"
jq -e '
  (.streams | map(select(.codec_type == "video")) | first |
    .codec_name == "h264" and .width == 720 and .height == 720 and .avg_frame_rate == "24/1" and
    (.duration | tonumber | . >= 3.95 and . <= 4.05)) and
  (.streams | map(select(.codec_type == "audio")) | first |
    .codec_name == "aac" and (.duration | tonumber | . >= 3.90 and . <= 4.10))
' "$out/music-flipbook.json"
ffmpeg -v error -i "$out/music-flipbook.mp4" -map 0:v:0 -vf 'scale=1:1,format=rgb24' -an \
    -f rawvideo "$out/music-flipbook-colors.rgb"
python3 - "$out/music-flipbook-colors.rgb" <<'PY'
from pathlib import Path
import sys

colors = Path(sys.argv[1]).read_bytes()
frames = list(zip(colors[0::3], colors[1::3], colors[2::3]))
assert len(frames) == 96
first = frames[0]
cut = next(index for index, frame in enumerate(frames) if abs(first[0] - frame[0]) > 120)
assert 35 <= cut <= 37, cut  # 1.5 s at 24 frames/s
print(f"Verified the color cut at frame {cut} of {len(frames)}")
PY

tap_text 'Réglages'
tap_text 'Exporter les mesures'
tap_text 'Save'
tap_text 'Mesures enregistrées' check
report=$(adb shell 'find /sdcard/ -name KARMA-mesures.json -type f 2>/dev/null | head -n 1' | tr -d '\r')
[[ -n "$report" ]]
adb pull "$report" "$out/KARMA-mesures.json"
jq -e '
  .schema == 1 and
  ([.records[] | select(.outcome == "ok" and .elapsed_ms > 0 and .samples >= 2) | .operation] |
    contains(["activity_create_to_pre_draw", "video_export", "audio_analysis", "flipbook_export"])) and
  any(.records[]; .operation == "flipbook_export" and .output.frames == 96 and .output.has_audio == true)
' "$out/KARMA-mesures.json"
