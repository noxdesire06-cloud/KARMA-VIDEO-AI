#!/usr/bin/env bash
set -euo pipefail
package=${KARMA_STUDIO_PACKAGE:-ai.karma.video.ltx.studio}
activity="$package/com.tiggy.qwenimage.MainActivity"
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
            adb shell am start -n "$activity"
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

if [[ ${KARMA_TEST_SCENES_ONLY:-false} == true ]]; then
    (cd apk && sha256sum -c APK-SHA256.txt)
    adb install legacy-apk/KARMA-VIDEO-AI-v2.0.24.1.apk
    adb install apk/*.apk
    adb shell pm path ai.karma.video.ltx.studio
    adb shell pm path "$package"
    adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
    adb shell cmd connectivity airplane-mode enable
    adb shell svc wifi disable
    home_dir=$(adb shell run-as "$package" pwd | tr -d '\r')
    fixture=ltx-fixture/ltx-android-live.mp4
    ffmpeg -v error -y -i "$fixture" -frames:v 1 "$out/scene-pose.png"
    ffmpeg -v error -y -i "$fixture" -an -c:v copy "$out/first.mp4"
    ffmpeg -v error -y -i "$fixture" -an -vf hflip -pix_fmt yuv420p -c:v libx264 "$out/second.mp4"
    seed_scene() {
        local name=$1 number=$2 input=$3 dir="files/wan-boards/$1" index
        adb shell run-as "$package" mkdir -p "$dir"
        for index in 0 1 2 3; do
            adb shell "run-as $package sh -c 'cat > $dir/pose-$index.png'" < "$out/scene-pose.png"
        done
        adb shell "run-as $package sh -c 'cat > $dir/ltx-draft.mp4'" < "$input"
        jq -n --arg ref "file://$home_dir/$dir/pose-0.png" --argjson scene "$number" '
            {reference:$ref,prompt:("Scène de contrôle " + ($scene|tostring)),ltx:true,scene:$scene,
             poses:["pose-0.png","pose-1.png","pose-2.png","pose-3.png"]} |
            if $scene == 2 then .project = "test-first" else . end
        ' | adb shell "run-as $package sh -c 'cat > $dir/board.json'"
    }
    seed_scene test-first 1 "$out/first.mp4"
    adb shell am start -W -n "$activity"
    tap_text 'Mes projets'
    tap_text 'Ouvrir'
    tap_text 'Garder cette scène'
    tap_text 'Continuer la scène' scroll
    tap_text 'Que se passe-t-il ensuite'
    adb shell input text 'Tourne'
    adb shell input keyevent 4
    tap_text 'Générer l’aperçu'
    tap_text 'Envoyer et générer'
    draft=files/wan-boards/test-first/next-scene.txt
    for attempt in {1..15}; do
        if adb exec-out run-as "$package" cat "$draft" 2>/dev/null | grep -Fxq 'Tourne'; then break; fi
        sleep 1
    done
    adb exec-out run-as "$package" cat "$draft" | grep -Fxq 'Tourne'
    adb shell am force-stop "$package"
    adb shell am start -W -n "$activity"
    tap_text 'Mes projets'
    tap_text 'Ouvrir'
    tap_text 'Tourne' check
    tap_text 'Enregistrer les scènes validées' scroll
    tap_text 'MP4 enregistré dans Films / KARMA' check
    adb shell am force-stop "$package"
    seed_scene test-second 2 "$out/second.mp4"
    adb shell am start -W -n "$activity"
    tap_text 'Mes projets'
    tap_text 'Ouvrir'
    tap_text 'Garder cette scène'
    tap_text 'Environ 6 s' scroll
    tap_text 'Enregistrer dans la galerie'
    tap_text 'MP4 enregistré dans Films / KARMA' check
    assembled=$(adb shell 'ls /sdcard/Movies/KARMA/KARMA-projet-*.mp4' | tr -d '\r')
    adb pull "$assembled" "$out/karma-two-scenes.mp4"
    ffmpeg -v error -xerror -i "$out/karma-two-scenes.mp4" -f null -
    ffprobe -v error -count_frames -show_entries stream=codec_type,codec_name,nb_read_frames:format=duration \
        -of json "$out/karma-two-scenes.mp4" | tee "$out/karma-two-scenes.json" |
        jq -e '(.streams | length) == 1 and
            (.streams[0] | .codec_type == "video" and .codec_name == "h264" and
             (.nb_read_frames | tonumber | . >= 144 and . <= 146)) and
            (.format.duration | tonumber | . >= 5.95 and . <= 6.15)'
    exit 0
fi

adb shell getprop ro.product.cpu.abilist | tee "$out/abi.txt" | grep arm64-v8a
(cd apk && sha256sum -c APK-SHA256.txt)
mapfile -t apks < <(find apk -name '*.apk')
[[ ${#apks[@]} == 1 ]]
adb install legacy-apk/KARMA-VIDEO-AI-v2.0.22.1.apk
adb shell run-as ai.karma.video.ltx mkdir -p files
adb shell "run-as ai.karma.video.ltx sh -c 'echo legacy-project > files/keep.marker'"
adb install "${apks[0]}"
adb shell pm path ai.karma.video.ltx
adb shell pm path "$package"
adb shell run-as ai.karma.video.ltx cat files/keep.marker | grep -q '^legacy-project'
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
adb shell am start -W -n "$activity" | tee "$out/launch.txt"
grep -q 'Status: ok' "$out/launch.txt"
tap_text 'Anime ta photo' check
tap_text 'Choisir une photo' check
adb exec-out screencap -p > "$out/create.png"
adb shell mkdir -p /sdcard/Download
adb push fixture/reference.png /sdcard/Download/karma-photo.png
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/karma-photo.png >/dev/null
tap_text 'Choisir une photo'
tap_text 'Show roots'
tap_text 'Downloads'
adb shell uiautomator dump /sdcard/karma-screen.xml >/dev/null
adb exec-out cat /sdcard/karma-screen.xml > "$out/screen.xml"
if ! grep -q 'karma-photo.png' "$out/screen.xml" && grep -q 'text="Download"' "$out/screen.xml"; then
    tap_text 'Download'
fi
tap_text 'karma-photo.png'
tap_text 'Changer la photo' check
tap_text 'Générer l’aperçu' check
tap_text 'Décris le mouvement'
adb shell input text 'Tourne%sla%stete'
adb shell input keyevent BACK
tap_text 'Générer l’aperçu'
tap_text 'Envoyer l’image à LTX' check
tap_text 'Annuler'
tap_text 'Changer la photo' check
adb exec-out screencap -p > "$out/photo.png"
tap_text 'Mes créations'
tap_text 'Tes vidéos' check
adb exec-out screencap -p > "$out/results.png"
tap_text 'Exporter MP4'
gallery=/sdcard/Movies/KARMA/KARMA-wan-test.mp4
for attempt in {1..45}; do
    if adb shell test -s "$gallery"; then break; fi
    sleep 1
done
adb pull "$gallery" "$out/wan-android.mp4"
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
tap_text 'OK'
tap_text 'Paramètres'
tap_text 'Modèles' scroll
tap_text 'Importer les fichiers WAN' check
adb exec-out screencap -p > "$out/models.png"
tap_text 'Paramètres'
tap_text 'Autres outils' check
adb exec-out screencap -p > "$out/settings.png"

# Use four frames from the genuine WAN fixture to exercise Android project persistence and editing.
project=files/wan-boards/test-project
home_dir=$(adb shell run-as "$package" pwd | tr -d '\r')
adb shell run-as "$package" mkdir -p "$project"
ffmpeg -v error -y -i fixture/result.webm -frames:v 4 -start_number 0 "$out/pose-%d.png"
for index in 0 1 2 3; do
    adb shell "run-as $package sh -c 'cat > $project/pose-$index.png'" < "$out/pose-$index.png"
done
manifest() { adb exec-out run-as "$package" cat "$project/board.json"; }
jq -n --arg ref "file://$home_dir/$project/pose-0.png" \
    '{reference:$ref,prompt:"Projet de contrôle WAN",poses:["pose-0.png","pose-1.png","pose-2.png","pose-3.png"]}' |
    adb shell "run-as $package sh -c 'cat > $project/board.json'"
tap_text 'Mes projets'
tap_text 'Projet de contrôle WAN' check
tap_text 'Ouvrir'
tap_text 'Changer la pose 2' scroll
if ! tap_text 'karma-photo.png' check; then
    tap_text 'Show roots'
    tap_text 'Downloads'
    adb shell uiautomator dump /sdcard/karma-screen.xml >/dev/null
    adb exec-out cat /sdcard/karma-screen.xml > "$out/screen.xml"
    if ! grep -q 'karma-photo.png' "$out/screen.xml" && grep -q 'text="Download"' "$out/screen.xml"; then
        tap_text 'Download'
    fi
fi
tap_text 'karma-photo.png'
for attempt in {1..15}; do
    if manifest | jq -e '.poses[1] != "pose-1.png"' >/dev/null; then break; fi
    sleep 1
done
manifest | tee "$out/project-after-edit.json" | jq -e '
    .poses[0] == "pose-0.png" and (.poses[1] | startswith("pose-1-")) and
    .poses[2] == "pose-2.png" and .poses[3] == "pose-3.png"'
adb shell am force-stop "$package"
adb shell am start -W -n "$activity"
tap_text 'Mes projets'
tap_text 'Projet de contrôle WAN' check
tap_text 'Ouvrir'
tap_text 'Planche d’animation' scroll

# Exercise cloud-preview approval in airplane mode, using a local video fixture.
# This test deliberately performs zero external requests.
ltx_project=files/wan-boards/test-ltx-project
adb shell run-as "$package" mkdir -p "$ltx_project"
for index in 0 1 2 3; do
    adb shell "run-as $package sh -c 'cat > $ltx_project/pose-$index.png'" < "$out/pose-$index.png"
done
ffmpeg -v error -y -i ltx-fixture/ltx-android-live.mp4 -an -c:v copy "$out/ltx-fixture-silent.mp4"
adb shell "run-as $package sh -c 'cat > $ltx_project/ltx-draft.mp4'" < "$out/ltx-fixture-silent.mp4"
jq -n --arg ref "file://$home_dir/$ltx_project/pose-0.png" \
    '{reference:$ref,prompt:"Projet LTX de contrôle",ltx:true,poses:["pose-0.png","pose-1.png","pose-2.png","pose-3.png"]}' |
    adb shell "run-as $package sh -c 'cat > $ltx_project/board.json'"
tap_text 'Mes projets'
tap_text 'Projet LTX de contrôle' check
tap_text 'Ouvrir'
tap_text 'Planche d’animation' check
tap_text 'Modifier la photo ou le mouvement' scroll
tap_text 'Changer la photo' check
tap_text 'Revenir à la planche'
tap_text 'Planche d’animation' check
adb exec-out screencap -p > "$out/review.png"
tap_text 'Garder cette scène'
tap_text 'Enregistrer dans la galerie'
tap_text 'MP4 enregistré dans Films / KARMA' check
tap_text 'OK'
adb pull /sdcard/Movies/KARMA/KARMA-ltx-test-ltx-project.mp4 "$out/ltx-gallery.mp4"
cmp "$out/ltx-fixture-silent.mp4" "$out/ltx-gallery.mp4"
adb exec-out screencap -p > "$out/video.png"
tap_text 'Nouveau projet' scroll
tap_text 'Choisir une photo' check
adb shell run-as "$package" test -s files/omni_video/ltx-test-ltx-project.mp4
if adb shell run-as "$package" test -f "$ltx_project/ltx-draft.mp4"; then
    echo "The approved LTX draft was not moved into the gallery" >&2
    exit 1
fi

[[ ${KARMA_TEST_LIVE_LTX:-false} == true ]] || exit 0

# One live request from the APK with a public-domain NASA photo. No account or payment credentials.
adb shell cmd connectivity airplane-mode disable
adb shell svc wifi enable
curl --fail --silent --show-error --location --max-time 25 \
    'https://upload.wikimedia.org/wikipedia/commons/8/8f/Gordon_Cooper_posing_in_suit.jpg' \
    -o "$out/cooper-original.jpg"
echo "945bb4fa5b4f0b9c2ce910190bb68b19bb3dfff695a753f65884cad8c6b7491f  $out/cooper-original.jpg" | sha256sum -c
ffmpeg -v error -y -i "$out/cooper-original.jpg" -vf scale=-2:768 -frames:v 1 -threads 1 "$out/cooper.jpg"
adb push "$out/cooper.jpg" /sdcard/Download/karma-cooper.jpg
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/karma-cooper.jpg >/dev/null
adb shell am force-stop "$package"
adb shell am start -W -n "$activity"
tap_text 'Choisir une photo'
if ! tap_text 'karma-cooper.jpg' check; then
    tap_text 'Show roots'
    tap_text 'Downloads'
    adb shell uiautomator dump /sdcard/karma-screen.xml >/dev/null
    adb exec-out cat /sdcard/karma-screen.xml > "$out/screen.xml"
    if ! grep -q 'karma-cooper.jpg' "$out/screen.xml" && grep -q 'text="Download"' "$out/screen.xml"; then
        tap_text 'Download'
    fi
fi
tap_text 'karma-cooper.jpg'
tap_text 'Décris le mouvement' scroll
adb shell input text 'The%sastronaut%sraises%shis%sright%sarm%sabove%shis%shead.'
adb shell input keyevent BACK
tap_text 'Générer l’aperçu'
tap_text 'Envoyer l’image à LTX' check
tap_text 'Envoyer et générer'
started=$(date +%s)
draft=''
for attempt in {1..100}; do
    draft=$(adb shell run-as "$package" find files/wan-boards -name ltx-draft.mp4 | tr -d '\r' | head -n 1)
    if [[ -n "$draft" ]] && adb shell run-as "$package" test -f "${draft%/*}/board.json"; then break; fi
    sleep 2
done
[[ -n "$draft" ]]
adb shell run-as "$package" test -f "${draft%/*}/board.json"
echo "android_live_ready_seconds=$(( $(date +%s) - started ))" | tee "$out/ltx-live-timing.txt"
tap_text 'Planche d’animation' check
adir=${draft%/*}
adb exec-out run-as "$package" cat "$adir/board.json" > "$out/ltx-live-board.json"
jq -e '.ltx == true and (.poses | length) == 4' "$out/ltx-live-board.json"
while IFS= read -r pose; do
    adb exec-out run-as "$package" cat "$adir/$pose" > "$out/live-$pose"
    test -s "$out/live-$pose"
done < <(jq -r '.poses[]' "$out/ltx-live-board.json")
adb exec-out screencap -p > "$out/ltx-live-review.png"
tap_text 'Garder cette scène'
tap_text 'Enregistrer dans la galerie'
tap_text 'MP4 enregistré dans Films / KARMA' check
id=${adir##*/}
adb pull "/sdcard/Movies/KARMA/KARMA-ltx-$id.mp4" "$out/ltx-android-live.mp4"
adb exec-out run-as "$package" cat "files/omni_video/ltx-$id.mp4" > "$out/ltx-project.mp4"
cmp "$out/ltx-android-live.mp4" "$out/ltx-project.mp4"
ffprobe -v error -count_frames \
    -show_entries stream=codec_type,codec_name,width,height,r_frame_rate,nb_read_frames:format=duration \
    -of json "$out/ltx-android-live.mp4" |
    tee "$out/ltx-android-live.json" |
    jq -e '(.streams | length) == 1 and (.streams[0] | .codec_type=="video" and
        .codec_name=="h264" and .width==512 and .height==768 and
        .r_frame_rate=="24/1" and .nb_read_frames=="73") and
        (.format.duration | tonumber | . >= 2.98 and . <= 3.08)'
