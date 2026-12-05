#!/usr/bin/env bash
set -euo pipefail

cli=$(realpath "$1")
models=$(realpath "$2")
mkdir -p "$3"
out=$(realpath "$3")
portrait_url=https://raw.githubusercontent.com/scikit-image/scikit-image/v0.25.2/skimage/data/astronaut.png
curl -fsSL --retry 2 --max-time 40 "$portrait_url" -o "$out/source.png"
printf '%s  %s\n' '88431cd9653ccd539741b555fb0a46b61558b301d4110412b5bc28b5e3ea6cb5' "$out/source.png" | sha256sum -c
ffmpeg -v error -y -i "$out/source.png" \
    -vf 'scale=256:448:force_original_aspect_ratio=increase,crop=256:448,setsar=1' \
    -frames:v 1 -threads 1 "$out/reference.png"
prompt='The woman in the orange astronaut suit turns her head slowly to her right. Keep the original face and suit. Locked camera and fixed lighting.'
printf '%s\n' "$prompt" > "$out/prompt.txt"

for steps in 1 2; do
    run="$out/steps-$steps"
    mkdir -p "$run"
    sudo unshare --net --setuid "$(id -u)" --setgid "$(id -g)" -- /usr/bin/time \
        -f 'elapsed_seconds=%e\npeak_rss_kib=%M' -o "$run/runtime.txt" \
        "$cli" -M vid_gen \
        --diffusion-model "$models/Wan2_2-TI2V-5B-Turbo-Q4_0.gguf" \
        --t5xxl "$models/umt5-xxl-encoder-Q3_K_S.gguf" \
        --taesd "$models/taew2_2.safetensors" --backend cpu --params-backend disk --vae-tiling \
        -t 4 -W 256 -H 448 --video-frames 17 --fps 16 --steps "$steps" --seed 42 \
        --cfg-scale 1 --sampling-method euler --flow-shift 5 \
        -i "$out/reference.png" -p "$prompt" -o "$run/result.webm" 2>&1 | tee "$run/wan.log"
    ffprobe -v error -select_streams v:0 -count_frames \
        -show_entries stream=width,height,r_frame_rate,nb_read_frames:format=duration -of json "$run/result.webm" > "$run/video.json"
    jq -e '.streams[0] | .width == 256 and .height == 448 and .r_frame_rate == "16/1" and .nb_read_frames == "17"' "$run/video.json"
    ffmpeg -y -v error -i "$run/result.webm" -map 0:v:0 -f framehash "$run/frames.txt"
    unique=$(awk -F, '!/^#/ {gsub(/ /, "", $6); print $6}' "$run/frames.txt" | sort -u | wc -l)
    [[ "$unique" -gt 1 ]]
    printf 'unique_frames=%s\n' "$unique" >> "$run/runtime.txt"
    ffmpeg -hide_banner -i "$run/result.webm" -loop 1 -framerate 16 -i "$out/reference.png" \
        -filter_complex "[0:v]format=yuv420p[v];[1:v]format=yuv420p[r];[v][r]ssim=stats_file=$run/ssim.txt:shortest=1" \
        -frames:v 17 -f null - 2> "$run/ssim.log"
    grep 'SSIM Y:' "$run/ssim.log"
    ffmpeg -v error -y -i "$run/result.webm" \
        -vf "select='eq(n,0)+eq(n,8)+eq(n,16)',tile=3x1" -frames:v 1 -threads 1 "$run/contact.png"
    cat "$run/runtime.txt"
done
