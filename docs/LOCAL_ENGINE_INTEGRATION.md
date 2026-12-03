# KARMA VIDEO AI — Local engine integration

Preserve main and existing ARM64 inference. No paid API required. Never silently substitute pan/zoom for generative motion.

## Candidates
- Existing engine: baseline from KARMA_STATE.md; 80 frames, 256x448, 435 seconds, 3.06 GiB peak RSS on documented ARM64 test, not a Xiaomi benchmark.
- Image: https://github.com/xororz/local-dream CPU/MNN GPU; reuse existing KARMA-ANIMATION-STUDIO pinned stable-diffusion.cpp integration after license audit.
- Video: https://github.com/hustvl/MobileI2V and https://github.com/himadriHK/MobileI2VConsole ; verify actual model exports, tensor contracts, tokenizer, scheduler and decoder against original before porting. README claims are not validation. MIT license file not retrieved; do not copy code until verified.
- Advanced video: https://github.com/leejet/stable-diffusion.cpp ; optional desktop backend, Android only after measured compatibility.

## Integration gates
1. Inventory source revisions and code/model licenses, including Laurent sources; preserve existing app and signing identity.
2. Export actual ONNX models and compare outputs against original reference on identical inputs. Reject placeholder weights or synthetic frames.
3. Android Java ONNX Runtime CPU baseline; test XNNPACK and NNAPI separately where supported. No assumption of MediaTek NPU access.
4. Test offline real photo and motion prompt; save decoded frames and H.264 output, measure wall time, peak RSS, thermal state, distinct frames and subject motion.
5. Chain segments only after identity and motion continuity checks; retain intermediate results and cancellation. Compare against existing engine.
6. Integrate image engine and validated storyboard; audio timeline and final Media3 export. Preserve 9:16, 16:9, 1:1.

## Status
Research and architecture proposal only. No new runtime or APK validated. Missing original signing key and physical Xiaomi test; Laurent source/license audit incomplete. No merge to main until acceptance gates pass.
