# Unified Android video studio
Target Xiaomi 14T Pro MT6989 / Immortalis-G720. Zero paid calls. Preserve all historical branches.
Base runway-local-integration; Omni Pocket b2caa7ca50dfa3f33827f05e2ba251285d36d576. Preserve existing WAN CPU path, model import/reuse SHA256 checks, Media3 export, audio analysis, timing and measurement reports.
Recover selected modules from karma-consolidation-p0 and karma/genesis-engine-validation only after dependency and license review. No wholesale merges. Bako newer noncommercial code excluded pending license clearance.
## Engine migration
Keep pinned historical engine as control. Build updated leejet/stable-diffusion.cpp with its matching ggml submodule in isolation. Pin exact revisions before build. Compare CPU and Vulkan with identical model, seed, prompt, sampler and dimensions. Test mixed backend only after numerical checks; do not assume discrete VRAM on unified-memory MediaTek. No system driver changes. CPU fallback on GPU failure. One active inference, cancellation, thermal and memory guardrails.
## Acceptance
First reproduce 256x448 WAN 17 frames then 80 frames. Record actual inference time, RSS, thermal status, model hashes, frame counts and visual identity/motion review. Historical ARM64 80-frame run 435.71s / 3.06 GiB is not a phone benchmark. Synthetic assembly tests do not establish inference. No zoom-only or duplicate-frame substitute. Compare Wan2.1 1.3B and historical Wan2.2 Turbo before choosing. RIFE optional only after genuine motion. No paid fallback or media upload without consent.
## Release
One Android APK after build and runtime gates. Preserve signing identity or use isolated test package. No production merge until physical Xiaomi validation. Current status: architecture contract only; no new engine compiled.
