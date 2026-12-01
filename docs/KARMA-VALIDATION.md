# KARMA ONE STUDIO — Validation gates

Budget: zero paid API calls. Agnès disabled as a required dependency. Preserve main, existing web UI, Android projects and models.

1. Inventory native build, model files, licenses and actual inference entry points. Do not copy third-party code before license review.
2. Local image MVP: SD1.5 MNN CPU/GPU candidate, ARM64 MediaTek; no Qualcomm NPU assumption. Verify actual PNG from prompt with airplane mode, fixed seed, record latency, memory, thermal state, model hash. No mock output.
3. Image editing: real imported reference, distinct output and identity review. Prefer existing compatible runtime; do not assume pose maps alone generate artwork.
4. Animation: reuse MobileI2V pose planner, reference conditioning and encoder. Require distinct rendered poses, identity review and playable MP4, no zoom-only output.
5. Optional online providers: verified free allowance and terms, legitimate user-owned keys, explicit media-upload consent, no paid fallback, no automatic retry after uncertain submission. Cache text plans, use local deterministic planning first. Never send secrets to logs.
6. Video: preserve WAN local pipeline, benchmark on device before claiming success.
7. Music: preserve original audio, synchronize scenes and export using existing editor.

Each gate requires actual output and evidence; compile success or mock tests are not inference validation. No APK published until build checks and honest runtime status documented.

References for audit: https://github.com/xororz/local-dream (license review needed), https://github.com/ericjamesempere-stack/MobileI2V-Xiaomi-, https://github.com/noxdesire06-cloud/KARMA-ANIMATION-STUDIO, https://openrouter.ai/docs/guides/features/structured-outputs.
