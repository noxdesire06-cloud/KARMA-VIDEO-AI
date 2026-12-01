# Hybrid execution policy

User priority: fastest useful result, zero monetary cost mandatory, then conserve tokens and device energy. Offline remains available. Do not prefer local unconditionally.

Filter candidates by task capability, verified zero-cost entitlement, consent for remote media, available quota, memory and thermal safety. Rank eligible engines by measured end-to-end latency including queue, upload, download, cold start and model load. Use quality gates; among comparable latency and quality choose lower quota and energy cost. Unknown cost means disabled. Unknown performance means benchmark, not fabricated estimates. Use deterministic local agents for simple planning; remote LLM only when useful. Cache by input/model/settings hash. One active inference per device; no duplicate remote submissions after uncertain responses. Respect provider limits and retry-after; no multi-account quota evasion. Local fallback when offline, remote quota exhausted, or local faster. Preserve original media and existing native build. No paid fallback. Do not claim routing implemented until runtime integration and tests pass.

## LTX 2.3 photo preview

The primary photo-to-video route uses the LTX public Gradio Space at `lightricks-ltx-2-3.hf.space` and the [documented anonymous ZeroGPU quota](https://huggingface.co/docs/hub/spaces-api-endpoints#zerogpu-spaces). It sends the photo and prompt after per-render consent, with no payment credential or second provider. One public-domain photo of Gordon Cooper produced an H.264 clip in 49 seconds from submission to completed response, verified at 512 × 768 and 73 frames at 24 FPS. The storyboard is sampled from the actual clip before local approval. The service can queue, exhaust its free quota or change its interface.

MobileI2V was reviewed as a local candidate. Its [publisher describes the public checkpoint as suboptimal](https://github.com/hustvl/MobileI2V/issues/1). MobileI2V Console's suggested ONNX URLs are not a validated model pack and its runtime does not pass the encoded prompt to denoising. Its code was not incorporated. The previous WAN implementation and projects are preserved. WAN is not selected by the primary photo workflow.

The LTX APK uses `ai.karma.video.ltx` so it installs alongside the original `ai.karma.video` package even when the older builds used different signers. Each app retains its private projects and media.
