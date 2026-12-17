package com.tiggy.qwenimage.engine

import android.content.Context
import android.content.pm.PackageManager

/** The combined package contains both verified binaries. Historical routing remains the default. */
internal object UnifiedVideoRouting {
    private const val ASSET = "karma_unified_backend.txt"

    fun installedBackends(context: Context): Set<String> = runCatching {
        context.assets.open(ASSET).bufferedReader().useLines { lines ->
            lines.map(String::trim).filter { it == "cpu" || it == "vulkan" }.toSet()
        }
    }.getOrDefault(emptySet())

    fun hasVulkan(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)

    /** Null denotes an unavailable/unknown explicit request. Auto is conservative until parity is proven. */
    fun resolve(requested: String, installed: Set<String>, vulkan: Boolean): String? = when (requested) {
        "" -> ""
        "auto", "cpu" -> "cpu".takeIf { it in installed }
        "vulkan" -> "vulkan".takeIf { vulkan && it in installed }
        else -> null
    }

    fun supported(context: Context, requested: String): Boolean =
        requested in setOf("cpu", "vulkan") &&
            resolve(requested, installedBackends(context), hasVulkan(context)) == requested

    /** sd_list_devices returns one canonical device name and description separated by a tab. */
    fun devicePresent(list: String, backend: String): Boolean {
        val name = when (backend) {
            "cpu" -> "cpu"
            "vulkan" -> "vulkan0"
            else -> return false
        }
        return list.lineSequence().any { line ->
            '\t' in line && line.substringBefore('\t').trim().equals(name, ignoreCase = true)
        }
    }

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
