package com.tiggy.qwenimage.engine

/** Pure planning logic; generation and muxing must consume this same plan. */
internal object WanDurationPlan {
    const val FPS = 16
    const val SOURCE_FRAMES = 29
    data class Segment(val index: Int, val discard: Int, val keep: Int) {
        val requiredFrames: Int get() = discard + keep

        // The WAN VAE generates one first frame, then groups of four.
        val renderFrames: Int get() = ((requiredFrames + 2) / 4) * 4 + 1
    }
    fun plan(seconds: Int): List<Segment> {
        require(seconds in 1..180) { "Durée autorisée : 1 à 180 secondes." }
        var remaining = seconds * FPS
        val result = mutableListOf<Segment>()
        while (remaining > 0) {
            val discard = if (result.isEmpty()) 0 else 1
            val keep = minOf(remaining, SOURCE_FRAMES - discard)
            result.add(Segment(result.size, discard, keep))
            remaining -= keep
        }
        return result
    }
}
