package com.tiggy.qwenimage.data

import kotlin.math.abs
import kotlin.math.sqrt

internal object KarmaRhythm {
    const val WINDOW_MS = 25L
    const val MAX_DURATION_MS = 180_000L
    const val EXPORT_FPS = 24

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

    /** Returns the boundaries of count shots, covering the whole duration. */
    fun boundaries(duration: Long, count: Int, accents: LongArray): LongArray {
        require(count in 1..120 && duration >= count * 100L)
        val nominal = duration / count
        val tolerance = (nominal / 3).coerceAtMost(900)
        val minShot = (nominal / 2).coerceAtLeast(100)
        val result = LongArray(count + 1)
        result[count] = duration
        for (index in 1 until count) {
            val ideal = duration * index / count
            val lower = maxOf(result[index - 1] + minShot, ideal - tolerance)
            val upper = minOf(duration - (count - index) * minShot, ideal + tolerance)
            result[index] = accents.asSequence().filter { it in lower..upper }
                .minByOrNull { abs(it - ideal) } ?: ideal.coerceIn(lower, upper)
        }
        return result
    }

    /** Quantize boundaries together so rounding never accumulates across stills. */
    @JvmStatic
    fun stillDurations(duration: Long, count: Int, accents: LongArray): LongArray {
        require(duration <= MAX_DURATION_MS && count in 2..120 && duration >= count * 250L) {
            "Prévois au moins 250 ms par image sur un morceau de 3 minutes maximum."
        }
        fun timeAtNearestFrame(ms: Long): Long {
            val frame = (ms * EXPORT_FPS + 500) / 1000
            return (frame * 1000 + EXPORT_FPS / 2) / EXPORT_FPS
        }
        val cuts = boundaries(duration, count, accents).map(::timeAtNearestFrame)
        return LongArray(count) { cuts[it + 1] - cuts[it] }
    }
}
