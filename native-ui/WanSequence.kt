package com.tiggy.qwenimage.engine

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

internal object WanSequence {
    const val FPS = 16
    const val FRAME_COUNT = 80
    const val SEGMENT_FRAMES = 29
    const val FINAL_SEGMENT_FRAMES = 25
    const val SEGMENTS = 3
    internal val framesPerSegment = listOf(29, 28, 23)

    fun isComplete(segment: File, expectedFrames: Int, needsOverlap: Boolean): Boolean {
        if (!segment.isFile) return false
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(segment.absolutePath)
            val track = vp8Track(extractor)
            if (track == null) return false
            extractor.selectTrack(track)
            var frame = 0
            while (extractor.sampleTrackIndex >= 0) {
                if (frame >= expectedFrames || extractor.sampleSize !in 1..8_388_608L) return false
                if ((frame == 0 || (frame == 1 && needsOverlap)) &&
                    extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC == 0) return false
                frame++
                extractor.advance()
            }
            frame == expectedFrames
        } catch (_: Exception) {
            false
        } finally {
            extractor.release()
        }
    }

    private fun vp8Track(extractor: MediaExtractor): Int? =
        (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_VIDEO_VP8
        }

    fun saveLastFrame(video: File, target: File) {
        val retriever = MediaMetadataRetriever()
        val bitmap = try {
            retriever.setDataSource(video.absolutePath)
            retriever.getFrameAtTime(frameTimeUs(SEGMENT_FRAMES - 1), MediaMetadataRetriever.OPTION_CLOSEST)
                ?: error("Impossible de lire la dernière image du segment WAN.")
        } finally {
            retriever.release()
        }
        try {
            target.outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                    "Impossible d’enregistrer l’image de raccord."
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    fun join(segments: List<File>, destination: File, checkActive: () -> Unit) {
        join(segments, destination, WanDurationPlan.plan(5), checkActive)
    }

    fun join(segments: List<File>, destination: File, plan: List<WanDurationPlan.Segment>, checkActive: () -> Unit) {
        require(plan.isNotEmpty() && segments.size == plan.size)
        require(plan.map { it.index } == plan.indices.toList())
        require(plan.all { it.keep > 0 && it.requiredFrames <= SEGMENT_FRAMES && it.discard == (if (it.index == 0) 0 else 1) })
        val mux = MediaMuxer(destination.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
        var outputTrack = -1
        var written = 0
        var width = 0
        var height = 0
        var bytes = ByteBuffer.allocateDirect(128 * 1024)
        val info = MediaCodec.BufferInfo()
        var stopped = false
        try {
            for ((index, segment) in segments.withIndex()) {
                checkActive()
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(segment.absolutePath)
                    val track = vp8Track(extractor) ?: error("Segment WAN sans piste VP8.")
                    val format = extractor.getTrackFormat(track)
                    val segmentWidth = format.getInteger(MediaFormat.KEY_WIDTH)
                    val segmentHeight = format.getInteger(MediaFormat.KEY_HEIGHT)
                    if (outputTrack < 0) {
                        width = segmentWidth
                        height = segmentHeight
                        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_VP8, width, height)
                        videoFormat.setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                        outputTrack = mux.addTrack(videoFormat)
                        mux.start()
                    }
                    check(width == segmentWidth && height == segmentHeight) { "Les segments WAN ont des formats différents." }
                    extractor.selectTrack(track)
                    if (plan[index].discard > 0) check(extractor.advance()) { "Raccord WAN sans deuxième image." }
                    check(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                        "Impossible de raccorder le segment WAN à une image indépendante."
                    }
                    repeat(plan[index].keep) {
                        checkActive()
                        val size = extractor.sampleSize
                        check(size in 1..8_388_608L) { "Segment WAN incomplet ou illisible." }
                        if (bytes.capacity() < size) bytes = ByteBuffer.allocateDirect(size.toInt())
                        bytes.clear()
                        val count = extractor.readSampleData(bytes, 0)
                        check(count.toLong() == size) { "Image WAN incomplète." }
                        bytes.position(0)
                        bytes.limit(count)
                        val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                            MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        info.set(0, count, frameTimeUs(written++), flags)
                        mux.writeSampleData(outputTrack, bytes, info)
                        extractor.advance()
                    }
                } finally {
                    extractor.release()
                }
            }
            check(written == plan.sumOf { it.keep })
            mux.stop()
            stopped = true
        } finally {
            if (outputTrack >= 0 && !stopped) runCatching { mux.stop() }
            mux.release()
        }
    }

    internal fun frameTimeUs(frame: Int): Long = frame * 1_000_000L / FPS
}
