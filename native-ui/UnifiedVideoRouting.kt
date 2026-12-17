package com.tiggy.qwenimage.engine

import android.content.Context
import android.content.pm.PackageManager

/** The artifact declares exactly one experimental binary. The historical engine is always available. */
internal object UnifiedVideoRouting {
    private const val ASSET = "karma_unified_backend.txt"

    fun installedBackend(context: Context): String = runCatching {
        context.assets.open(ASSET).bufferedReader().use { it.readText().trim() }
            .takeIf { it == "cpu" || it == "vulkan" }.orEmpty()
    }.getOrDefault("")

    fun supported(context: Context, requested: String): Boolean =
        requested.isNotEmpty() && requested == installedBackend(context) &&
            (requested != "vulkan" || context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL))

    fun command(options: SdCliVideoOptions, backend: String): List<String> {
        require(backend == "cpu" || backend == "vulkan")
        require(options.arch == VideoModelArch.WAN)
        require(options.width <= 320 && options.height <= 576 && options.frames in 5..17)
        require(options.initImage?.isFile == true)
        val command = buildSdCliVideoCommand(options.copy(
            useOpenCl = false, diskStreaming = true, maxVramGb = null, vaeTiling = true,
            threads = options.threads.coerceIn(2, 4)
        )).toMutableList()
        val index = command.indexOf("--backend")
        check(index >= 0)
        // Keep the text encoder and VAE on CPU. Use unified-memory-safe disk residency
        // instead of treating the Immortalis as a discrete GPU with dedicated VRAM.
        command[index + 1] = if (backend == "vulkan") "all=cpu,diffusion=vulkan0" else "cpu"
        command[0] = "karma-unified-jni"
        return command
    }
}
