# KARMA ONE STUDIO — integration baseline
Preserve existing Android build. Add web edition in docs/web/ only after validating existing code. Mobile-first Xiaomi 14T Pro, ARM64, Android 16. Zero budget; no automatic paid requests.
## Source inventory (paths verified, implementation not yet audited)
- KARMA-VIDEO-AI: app/src/main/assets/index.html, native-ui/WanSequence.kt, KarmaVideoProfile.kt, scripts/test_wan_offline.sh, Android smoke workflows.
- noxdesire06-cloud/KARMA-ANIMATION-STUDIO: js/engine-registry.js, gpu-router.js, storyboard.js, montage.js, gif.js, flipbook.js, photo-director.js, local-image.js, qwen-edit.js and corresponding tests. Native C++/Java components remain native.
- ericjamesempere-stack/MobileI2V-Xiaomi-: scripts/MotionContinuityPlanner.gd, GeneratedFrameValidator.gd, ReferenceSceneAnalyzer.gd, StoryFramePipeline.gd, ReferenceSequenceAssembler.gd, android/native_encoder/AvcMp4Encoder.java and corresponding tests. Port only portable algorithms, not native binaries.
- ericjamesempere-stack/KARMA-ANIMATION-STUDIO: tree lookup returned 404; resolve branch/access before reuse.
- Laurent Vo Anh: https://github.com/laurentvoanhofficiel-jpg/Correction-de-tous-les-codes-de-Laurent-vo-anh-par-l-intelligence-artificielle-Maia (cine-genesis-studio (3).html, appforge.html, index.html, readme.md); Agnes-ai-film-maker-Universal-one-page-HTML-4-all; agnes-ai-model-optimiser. Audit license and secrets before copying; public visibility alone is not permission.
## Implementation order
1. Inspect existing HTML and engine contracts, validate Agnes endpoints, authentication, CORS, current free quota and pricing. No request when price unknown. No quota circumvention. Never commit keys.
2. One mobile-first interface with Create, Library, Projects, Settings. Photo/video/text/reference/transition/batch modes; advanced settings collapsed. One queue with persistent task IDs, resume polling without duplicate POST, cancel local polling, explicit error states.
3. Prove one real 5-second image-to-video output, preserve identity, inspect distinct frames, save playable output. Target 24 fps and 720p where supported; no static zoom substitution. Record actual resolution/fps and latency.
4. Reuse portable storyboard, montage and validation modules with tests. Character reference continuity, manual storyboard offline, music import and scene timing, original audio preserved, local export. Browser codec support must be detected; native MP4 fallback only when available.
5. Add 300 searchable effect presets (97 teleportation), then clipping campaign workflow. Do not promise unlimited generation.
6. GitHub Pages deployment, mobile smoke test, one final native build only if necessary. Keep existing native app untouched until regression tests pass.
## Acceptance
No fake results, no placeholder engines labelled working, no unverified free claims. Distinguish offline editing from online inference. Report each tested engine, errors, real output, licensing and device limitations. No redundant builds or broad refactors.
