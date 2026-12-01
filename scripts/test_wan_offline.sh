#!/usr/bin/env bash
set -euo pipefail

verify_weight() {
    local path=$1 size=$2 sha=$3
    [[ -f "$path" && $(stat -c %s "$path") == "$size" ]] &&
        printf '%s  %s\n' "$sha" "$path" | sha256sum -c
}

if [[ ${1:-} == weights && $# == 3 ]]; then
    manifest=$2
    models=$3
    mkdir -p "$models"
    entries=$(jq -er '.files | select(length == 3)[] | [.path, .size, .sha256, .url] | @tsv' "$manifest")
    while IFS=$'\t' read -r name size sha url; do
        [[ "$name" =~ ^[a-zA-Z0-9_.-]+$ && "$name" != .* && "$size" =~ ^[0-9]+$ &&
           "$sha" =~ ^[0-9a-f]{64}$ && "$url" == https://huggingface.co/* ]]
        target="$models/$name"
        if verify_weight "$target" "$size" "$sha"; then
            continue
        fi
        if ! verify_weight "$target.part" "$size" "$sha"; then
            curl --fail --silent --show-error --location --retry 2 --connect-timeout 20 \
                --continue-at - --output "$target.part" "$url"
            verify_weight "$target.part" "$size" "$sha"
        fi
        mv "$target.part" "$target"
    done <<< "$entries"
    exit 0
fi

if [[ ${1:-} != render || ( $# != 4 && $# != 5 ) ]]; then
    echo "Usage: $0 weights MANIFEST MODEL_DIR | render SD_CLI MODEL_DIR OUTPUT_DIR [preview|standard|detail|segment|segment-end|board|board-final]" >&2
    exit 2
fi

case "${5:-preview}" in
    preview)  width=256; height=448; frames=5; steps=1 ;;
    standard) width=320; height=576; frames=17; steps=4 ;;
    detail)   width=480; height=832; frames=33; steps=4 ;;
    segment)  width=256; height=448; frames=29; steps=1 ;;
    segment-end) width=256; height=448; frames=25; steps=1 ;;
    board|board-final) width=256; height=448; frames=17; steps=4 ;;
    *) echo "Unknown WAN profile" >&2; exit 2 ;;
esac

cli=$(realpath "$2")
models=$(realpath "$3")
mkdir -p "$4"
output=$(realpath "$4")
if [[ -n "${WAN_REFERENCE_FILE:-}" ]]; then
    cp "$WAN_REFERENCE_FILE" "$output/reference.png"
else
    ffmpeg -y -v error -f lavfi -i "testsrc2=size=${width}x${height}:rate=1" \
        -frames:v 1 -threads 1 "$output/reference.png"
fi
fps=16
[[ ${5:-preview} != board-final ]] || fps=24
end_image=()
if [[ -n ${WAN_END_FILE:-} ]]; then
    end_image=(--end-img "$(realpath "$WAN_END_FILE")")
fi
vae=(--taesd "$models/taew2_2.safetensors")
if [[ -n ${WAN_FULL_VAE_FILE:-} ]]; then
    vae=(--vae "$(realpath "$WAN_FULL_VAE_FILE")")
fi
sampling=(--sampling-method euler --flow-shift 5)
if [[ ${WAN_TURBO_ORIGINAL_SCHEDULE:-0} == 1 ]]; then
    # Warp the four training timesteps (1000/750/500/250) with the model's shift of 8.
    # The flow LCM sampler re-adds noise between evaluations, as in the original pipeline.
    sampling=(--sampling-method lcm --flow-shift 8 --sigmas 1,0.96,0.888888889,0.727272727,0)
fi
# Run inference as the current user in an isolated network namespace.
sudo unshare --net --setuid "$(id -u)" --setgid "$(id -g)" -- /usr/bin/time \
    -f 'elapsed_seconds=%e\npeak_rss_kib=%M' -o "$output/runtime.txt" \
    "$cli" -M vid_gen \
    --diffusion-model "$models/Wan2_2-TI2V-5B-Turbo-Q4_0.gguf" \
    --t5xxl "$models/umt5-xxl-encoder-Q3_K_S.gguf" \
    "${vae[@]}" --backend cpu --params-backend disk --vae-tiling \
    -t 4 -W "$width" -H "$height" --video-frames "$frames" --fps "$fps" --steps "$steps" --seed "${WAN_SEED:-42}" \
    --cfg-scale 1 "${sampling[@]}" \
    -i "$output/reference.png" "${end_image[@]}" -p "${WAN_PROMPT:-A colorful scene with distinct moving shapes.}" \
    -o "$output/result.webm" 2>&1 | tee "$output/wan.log"
ffprobe -v error -select_streams v:0 -count_frames \
    -show_entries stream=width,height,nb_read_frames -of json "$output/result.webm" |
    tee "$output/video.json"
jq -e --argjson width "$width" --argjson height "$height" --arg frames "$frames" \
    '.streams[0] | .width == $width and .height == $height and .nb_read_frames == $frames' "$output/video.json"
ffmpeg -y -v error -i "$output/result.webm" -map 0:v:0 -f framehash "$output/frames.txt"
unique_frames=$(awk -F, '!/^#/ {gsub(/ /, "", $6); print $6}' "$output/frames.txt" | sort -u | wc -l)
[[ "$unique_frames" -gt 1 ]]
printf 'unique_frames=%s\n' "$unique_frames" | tee -a "$output/runtime.txt"
cat "$output/runtime.txt"
