# Final acceptance contract — KARMA GENESIS
Supersedes rig-first and isolated demo objectives. Preserve historical code.
Input: one free-text story, one create button.
Output: locally generated illustrated boards, ordered individual drawings, coherent intermediate drawings, French dialogue, MP4 at 24/30 fps.
Reuse recovered/mobilei2v universal_board_pipeline, image_sequence_generator, local_studio_generator, reference_visual_analysis, board_generation_plan, and existing narrative/voice/media engines. Audit transitive dependencies before integration. Use original MobileI2V-Xiaomi- branch karma/advanced-autonomy-integration-20261118 at b50a9804c0905f889095b0f16c67a26091aac94f for missing dependencies. Recover other KARMA applications and previously identified open source components only as needed; retain provenance and licenses.
Do not substitute rig avatars, static slides, camera zooms, or cloud rendering for local frame-by-frame drawing generation.
Generate consistent character reference sheets and sequential key drawings, detect/crop board cells, validate identity and continuity, generate intermediate drawings or validated interpolation, synchronize speech, export.
Acceptance: real end-to-end local run on HP Windows 8.1 x64 4GB, measured RAM/time, actual visual inspection against Enki reference, no paid calls, no Suno visual credits. If hardware cannot achieve quality, explicitly report blocker; do not silently lower quality.
No new version series. Work in existing isolated branch. Deliver one installable package only after validation. Existing successful CI runs are component evidence, not local acceptance.
