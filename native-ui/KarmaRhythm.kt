package com.tiggy.qwenimage.data

import kotlin.math.sqrt

internal object KarmaRhythm {
    const val WINDOW_MS = 25L

    fun accents(meanSquare: DoubleArray): LongArray {
        var baseline = 0.0
        var last = -200L
        val peaks = mutableListOf<Long>()
        meanSquare.forEachIndexed { index, value ->
            val rms = sqrt(value.coerceAtLeast(0.0))
            val time = index * WINDOW_MS
            if (rms > 0.025 && rms > baseline * 1.65 + 0.01 && time - last >= 200) {
                if (time > 0) peaks.add(time)
                last = time
            }
            baseline += (rms - baseline) * if (rms > baseline) 0.5 else 0.12
        }
        return peaks.toLongArray()
    }

}
