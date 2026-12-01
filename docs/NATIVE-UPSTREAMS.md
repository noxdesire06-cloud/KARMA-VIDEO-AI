# Native upstream candidates

P0: https://github.com/alibaba/MNN/tree/master/transformers/diffusion — official SD1.5 diffusion demo, Android OpenCL/CPU, model assets required. Recover existing JNI bridge before adding another runtime.
P1: https://github.com/leejet/stable-diffusion.cpp — MIT code, Android CPU/OpenCL/Vulkan candidate, ControlNet/IP-Adapter/quantized models; benchmark before adopting.
P2: https://github.com/Tencent/ncnn — BSD-3-Clause, official Android ARM64 Vulkan SDK releases; https://github.com/nihui/rife-ncnn-vulkan — MIT code, interpolation only, not generation of new semantic poses.
P3: https://github.com/nihui/opencv-mobile ; https://github.com/nihui/realcugan-ncnn-vulkan ; https://github.com/xinntao/Real-ESRGAN-ncnn-vulkan ; https://github.com/nihui/waifu2x-ncnn-vulkan — optional vision/upscale candidates, license and model review required.
References only: https://github.com/xororz/local-dream ; https://github.com/mrl808/Stable-Diffusion-Android ; https://github.com/tumuyan/RealSR-NCNN-Android ; https://github.com/HF-CYGG/LumaSR ; https://github.com/Natnat999/rife-android. Do not copy until license and native implementation checked. Local Dream derivatives report noncommercial licensing; verify upstream before reuse.

Pin upstream commits and model hashes before integration. Keep one primary runtime loaded, sequential generation, optional on-demand models, measured thermal/RAM controls, no paid requests. Verify actual offline PNG on MediaTek before claiming success. No third-party binaries imported by this inventory.
