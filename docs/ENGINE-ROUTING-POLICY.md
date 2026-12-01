# Hybrid execution policy

User priority: fastest useful result, zero monetary cost mandatory, then conserve tokens and device energy. Offline remains available. Do not prefer local unconditionally.

Filter candidates by task capability, verified zero-cost entitlement, consent for remote media, available quota, memory and thermal safety. Rank eligible engines by measured end-to-end latency including queue, upload, download, cold start and model load. Use quality gates; among comparable latency and quality choose lower quota and energy cost. Unknown cost means disabled. Unknown performance means benchmark, not fabricated estimates. Use deterministic local agents for simple planning; remote LLM only when useful. Cache by input/model/settings hash. One active inference per device; no duplicate remote submissions after uncertain responses. Respect provider limits and retry-after; no multi-account quota evasion. Local fallback when offline, remote quota exhausted, or local faster. Preserve original media and existing native build. No paid fallback. Do not claim routing implemented until runtime integration and tests pass.

## LTX 2.3 photo preview

The primary photo-to-video route uses the LTX public Gradio Space at `lightricks-ltx-2-3.hf.space` and the [documented anonymous ZeroGPU quota](https://huggingface.co/docs/hub/spaces-api-endpoints#zerogpu-spaces). It sends the photo and prompt after per-render consent, with no payment credential or second provider. One public-domain photo of Gordon Cooper produced an H.264 clip in 49 seconds from submission to completed response, verified at 512 × 768 and 73 frames at 24 FPS. The storyboard is sampled from the actual clip before local approval. The service can queue, exhaust its free quota or change its interface.

MobileI2V was reviewed as a local candidate. Its [publisher describes the public checkpoint as suboptimal](https://github.com/hustvl/MobileI2V/issues/1). MobileI2V Console's suggested ONNX URLs are not a validated model pack and its runtime does not pass the encoded prompt to denoising. Its code was not incorporated. The previous WAN implementation and projects are preserved. WAN is not selected by the primary photo workflow.

KARMA Studio v2.0.24.1 uses `ai.karma.video.ltx.studio`. It can be installed alongside the previous LTX package `ai.karma.video.ltx` and the original `ai.karma.video`. Each app retains its private projects and media. The Studio APK was built with a temporary test signer. Future in-place updates require a stable signing setup and the existing signing identity for already-installed copies.

The Studio preview derives four poses from the generated video. It rejects previews with too little visual change and removes the entire audio track from new LTX clips before approval. The motion check measures visual variation. It cannot confirm that any particular gesture was followed.

The [Android regression run](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46713216690) verified side-by-side installation, consent cancellation, review and gallery export, preservation of every frame during audio removal and rejection of an earlier nearly static LTX clip. These checks ran on an Android 15 emulator.


A [live check of the same Studio APK](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46716489483) completed the storyboard in 27 seconds on the emulator, accepted a visible arm lift, and saved an H.264 MP4 with 73 frames and one video track in the Android gallery. The test originally failed on an exact average frame-rate assertion. The corrected nominal-rate and duration checks pass against the captured gallery file.

The [Android 16 (API 36) emulator run](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46732106233) reused the same v2.0.24.1 APK. It passed side-by-side installation, the offline regression checks and a live LTX generation with gallery export. The four-pose review was ready after 34 seconds. The exported H.264 MP4 had one video track, 73 decoded frames, a nominal rate of 24 FPS and a duration of about three seconds. The run did not use a physical Xiaomi.


The native workflow's `studio_update` input is for updates to an installed Studio v2.0.24.1. It checks the original certificate before compiling and checks the signed APK again before packaging. The original signer SHA-256 is `f92e86fed404e4f398db32ed4a0fb05d324bf4c2e7d55c0794339649cb236300`. The current release SHA-256 is `34bdaad845200ff715e3f8c319487922530c1d5fd2849b2da0cfdc2e8c38fc98`. Builds without this option can still produce test APKs.
