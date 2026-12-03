# MobileI2V Console source audit

Do not integrate as-is. Sources: https://github.com/himadriHK/MobileI2VConsole/blob/main/scripts/convert/convert_mobilei2v_unet.py and https://github.com/himadriHK/MobileI2VConsole/blob/main/src/MobileI2VConsole/Services/InferenceOrchestrator.cs

Observed: converter explicitly says text_emb unused and pruned; Android orchestrator feeds latent and timestep only. UTF-8 bytes substituted for Qwen tokenizer. VAE channels tiled and frames repeated; parity with original conditioning not established. strict=False allows missing weights; ONNX runtime verification exceptions are logged without failing conversion. Unsafe pickle fallback must not be executed automatically. License file retrieval failed although README claims MIT.

Decision: retain existing ARM64 engine as baseline. Require exact upstream tokenizer, conditioning, scheduler, tensor layouts, checkpoint coverage and numerical parity before adopting any ONNX conversion. No performance claims accepted without physical-device tests. No external code copied.
