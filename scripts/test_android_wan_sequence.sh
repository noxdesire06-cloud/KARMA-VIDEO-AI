#!/usr/bin/env bash
set -euo pipefail
out=android-test-result
package=ai.karma.video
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
adb shell am instrument -w -e class com.tiggy.qwenimage.engine.WanSequenceAndroidTest \
    "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/sequence-test.txt"
grep -Eq 'OK \(1 test\)' "$out/sequence-test.txt"
adb exec-out run-as "$package" cat files/wan_sequence_test/result.mp4 > "$out/wan-five-seconds.mp4"
ffprobe -v error -select_streams v:0 -count_frames \
    -show_entries stream=codec_name,r_frame_rate,nb_read_frames:format=duration -of json \
    "$out/wan-five-seconds.mp4" | tee "$out/wan-five-seconds.json"
jq -e '.streams[0].codec_name == "h264" and .streams[0].nb_read_frames == "80" and
    (.format.duration | tonumber | (. >= 4.95 and . <= 5.05))' "$out/wan-five-seconds.json"
ffmpeg -v error -i "$out/wan-five-seconds.mp4" -f framehash "$out/wan-five-seconds.framehash"
unique=$(awk -F, '!/^#/ {gsub(/ /, "", $6); print $6}' "$out/wan-five-seconds.framehash" | sort -u | wc -l)
[[ "$unique" == 80 ]]
adb exec-out "run-as $package sh -c 'cat files/karma-measurements/*.json'" |
    jq -s -e 'map(select(.operation == "wan_assembly_test" and .outcome == "ok" and .elapsed_ms > 0)) | last'         > "$out/wan-assembly-measurement.json"
