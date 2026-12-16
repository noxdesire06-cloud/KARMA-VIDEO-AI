# Unified worker integration decision

Pinned Bako b2caa7ca50dfa3f33827f05e2ba251285d36d576 already contains InferenceWorkerService and a non-exported :engine process in AndroidManifest.xml. Reuse its Messenger protocol and lifecycle instead of replacing them. UnifiedEngineProcess.kt is an experimental alternative only; do not wire it into production or execute downloaded binaries from writable app directories.

The newer sd-cli CMake target has additional translation units and calls exit(). Build a distinct JNI shared library using the upstream target's actual source list and link dependencies, not the historical hardcoded object list. Run it only in the dedicated worker process. Keep historical libsd_jni.so intact. Validate 16 KiB ELF segment alignment, dynamic dependencies, exported JNI symbols, startup, process death handling, cancellation and repeated jobs before routing user requests. A compiled CLI is not a validated JNI library.

No simultaneous native jobs. CPU is the reference; Vulkan requires device-specific output parity and resource measurements. No automatic retry of user generation until the failed worker has exited and memory is reclaimed. Existing audio and model import paths remain unchanged.

Status: historical worker inspected; new JNI library not yet built; no device inference validated.
