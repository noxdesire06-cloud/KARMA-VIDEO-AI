#!/usr/bin/env bash
# Real WAN inference with the same four anchors and clip settings as the Android studio.
set -euo pipefail

cli=$1
models=$2
output=$3
mkdir -p "$output"
output=$(realpath "$output")
# NASA's full-length Gordon Cooper portrait, public domain.
curl --fail --silent --show-error --location --retry 2 \
    'https://upload.wikimedia.org/wikipedia/commons/8/8f/Gordon_Cooper_posing_in_suit.jpg' \
    -o "$output/source.jpg"
echo "945bb4fa5b4f0b9c2ce910190bb68b19bb3dfff695a753f65884cad8c6b7491f  $output/source.jpg" | sha256sum -c
# Fit without cutting off the limbs.
ffmpeg -v error -y -i "$output/source.jpg" \
    -vf 'scale=256:448:force_original_aspect_ratio=decrease,pad=256:448:(ow-iw)/2:(oh-ih)/2,setsar=1' \
    -frames:v 1 -threads 1 "$output/pose-0.png"
export WAN_PROMPT='The astronaut takes a step forward and waves with his right hand. Show the moving legs and the raised waving hand. Full body in view, fixed camera. Keep the same face and silver spacesuit.'
printf '%s\n' "$WAN_PROMPT" > "$output/prompt.txt"

WAN_REFERENCE_FILE="$output/pose-0.png" \
    bash scripts/test_wan_offline.sh render "$cli" "$models" "$output/preview" board
samples=(5 10 16)
for index in 1 2 3; do
    ffmpeg -v error -y -i "$output/preview/result.webm" \
        -vf "select=eq(n\\,${samples[index-1]})" -frames:v 1 -threads 1 "$output/pose-$index.png"
done
test "$(sha256sum "$output"/pose-*.png | cut -d ' ' -f1 | sort -u | wc -l)" = 4

if [[ ${WAN_BOARD_PREVIEW_ONLY:-0} == 1 ]]; then
    exit 0
fi

for index in 0 1 2; do
    WAN_REFERENCE_FILE="$output/pose-$index.png" WAN_END_FILE="$output/pose-$((index+1)).png" \
        WAN_SEED=$((42 ^ index)) bash scripts/test_wan_offline.sh render \
        "$cli" "$models" "$output/segment-$index" board-final
done

ffmpeg -v error -y \
    -i "$output/segment-0/result.webm" -i "$output/segment-1/result.webm" -i "$output/segment-2/result.webm" \
    -filter_complex '[0:v]trim=start_frame=1,setpts=N/(24*TB)[a];[1:v]trim=start_frame=1,setpts=N/(24*TB)[b];[2:v]trim=start_frame=1,setpts=N/(24*TB)[c];[a][b][c]concat=n=3:v=1:a=0' \
    -c:v libx264 -pix_fmt yuv420p -r 24 -frames:v 48 "$output/wan-approved-board.mp4"

ffprobe -v error -select_streams v:0 -count_frames \
    -show_entries stream=codec_name,width,height,avg_frame_rate,nb_read_frames:format=duration -of json \
    "$output/wan-approved-board.mp4" | tee "$output/sequence.json"
jq -e '.streams[0] | .codec_name == "h264" and .width == 256 and .height == 448 and
    .nb_read_frames == "48" and .avg_frame_rate == "24/1"' "$output/sequence.json"
jq -e '(.format.duration | tonumber) == 2' "$output/sequence.json"
ffmpeg -v error -y -i "$output/wan-approved-board.mp4" -f framehash "$output/frames.txt"
test "$(awk -F, '!/^#/ {print $6}' "$output/frames.txt" | sort -u | wc -l)" = 48
