#!/usr/bin/env bash
set -euo pipefail
out=android-test-result
package=${KARMA_STUDIO_PACKAGE:-ai.karma.video.ltx.studio}
adb install "$1"
adb shell run-as "$package" mkdir -p files/wan_sequence_test
for index in 0 1 2; do
    sample="segment-$index.webm"
    frames=29
    [[ "$index" != 2 ]] || frames=25
    ffmpeg -v error -y -f lavfi -i "testsrc2=size=256x448:rate=16" \
        -vf "hue=h=$((index * 60))" -frames:v "$frames" -pix_fmt yuv420p -c:v libvpx -g 1 "$out/$sample"
    adb push "$out/$sample" "/data/local/tmp/$sample"
    adb shell "cat /data/local/tmp/$sample | run-as $package sh -c 'cat > files/wan_sequence_test/$sample'"
    adb shell rm "/data/local/tmp/$sample"
done
ffmpeg -v error -y -f lavfi -i "color=c=white:size=512x768:rate=24" \
    -f lavfi -i "testsrc2=size=278x464:rate=24" -f lavfi -i "sine=frequency=770:sample_rate=48000" \
    -filter_complex "[0:v][1:v]overlay=x='20+65*t':y='108+22*t'[v]" -map '[v]' -map 2:a \
    -frames:v 73 -t 3.042 -c:v libx264 -pix_fmt yuv420p -c:a aac "$out/ltx-moving.mp4"
adb shell "run-as $package sh -c 'cat > files/wan_sequence_test/ltx-moving.mp4'" < "$out/ltx-moving.mp4"
adb shell "run-as $package sh -c 'cat > files/wan_sequence_test/ltx-weak.mp4'" < ltx-fixture/ltx-android-live.mp4
adb shell am instrument -w -e class com.tiggy.qwenimage.engine.WanSequenceAndroidTest \
    "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/sequence-test.txt"
grep -Eq 'OK \(2 tests\)' "$out/sequence-test.txt"
adb exec-out run-as "$package" cat files/wan_sequence_test/result.mp4 > "$out/wan-five-seconds.mp4"
ffprobe -v error -select_streams v:0 -count_frames \
    -show_entries stream=codec_name,r_frame_rate,nb_read_frames:format=duration -of json \
    "$out/wan-five-seconds.mp4" | tee "$out/wan-five-seconds.json"
jq -e '.streams[0].codec_name == "h264" and .streams[0].nb_read_frames == "80" and
    (.format.duration | tonumber | (. >= 4.95 and . <= 5.05))' "$out/wan-five-seconds.json"
ffmpeg -v error -i "$out/wan-five-seconds.mp4" -f framehash "$out/wan-five-seconds.framehash"
unique=$(awk -F, '!/^#/ {gsub(/ /, "", $6); print $6}' "$out/wan-five-seconds.framehash" | sort -u | wc -l)
[[ "$unique" == 80 ]]

adb exec-out run-as "$package" cat files/wan_sequence_test/ltx-silent.mp4 > "$out/ltx-silent.mp4"
ffprobe -v error -count_frames -show_entries stream=codec_type,codec_name,nb_read_frames -of json "$out/ltx-silent.mp4" |
    tee "$out/ltx-silent.json" |
    jq -e '(.streams | length) == 1 and .streams[0].codec_type == "video" and
        .streams[0].codec_name == "h264" and .streams[0].nb_read_frames == "73"'
for name in ltx-moving ltx-silent; do
    ffmpeg -v error -i "$out/$name.mp4" -map 0:v:0 -f framemd5 - |
        awk -F, '!/^#/ { print $NF }' > "$out/$name.frames"
done
cmp "$out/ltx-moving.frames" "$out/ltx-silent.frames"
