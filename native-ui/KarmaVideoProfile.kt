package com.tiggy.qwenimage.data

/** The preview follows the tested five-frame WAN settings. Longer profiles cost more memory and time. */
enum class KarmaVideoProfile(
    val label: String,
    val width: Int,
    val height: Int,
    val frames: Int,
    val steps: Int,
    val threads: Int
) {
    Preview("Aperçu", 256, 448, 5, 1, 4),
    Standard("Standard", 320, 576, 17, 4, 4),
    Detail("Détaillé", 480, 832, 33, 4, 4);

    fun displayLabel(fiveSeconds: Boolean): String = if (this == Preview && fiveSeconds) "Rapide" else label

    fun applyTo(settings: VideoSettings, warm: Boolean, fiveSeconds: Boolean = false): VideoSettings = settings.copy(
        modelId = "",
        width = width,
        height = height,
        numFrames = if (fiveSeconds) 29 else frames,
        fps = 16,
        steps = steps,
        cfgScale = 1f,
        shift = 5f,
        threads = if (warm) threads - 1 else threads
    )
}
