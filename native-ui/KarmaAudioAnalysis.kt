package com.tiggy.qwenimage.data

import ai.karma.video.KarmaTiming
import ai.karma.video.KarmaMeasurements
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decode audio offline and discard the PCM after accumulating 25 ms energy windows. */
internal suspend fun analyzeKarmaAudio(context: Context, uri: Uri, durationMs: Long): LongArray {
    val operation = currentCoroutineContext()
    val duration = durationMs.coerceIn(1, KarmaTiming.MAX_DURATION_MS)
    val sampleCounts = IntArray((duration / KarmaRhythm.WINDOW_MS + 1).toInt())
    val energy = DoubleArray(sampleCounts.size)
    fun accumulate(pcm: ByteBuffer, timeUs: Long, sampleRate: Int, channels: Int, encoding: Int) {
        val bytes = when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> 2
            AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> error("Format PCM non pris en charge.")
        }
        check(channels > 0 && sampleRate > 0)
        pcm.order(ByteOrder.nativeOrder())
        val frameSize = bytes * channels
        val frames = pcm.remaining() / frameSize
        for (frame in 0 until frames) {
            val time = timeUs + frame * 1_000_000L / sampleRate
            if (time < 0) {
                pcm.position(pcm.position() + frameSize)
                continue
            }
            if (time >= duration * 1000) break
            val window = (time / (KarmaRhythm.WINDOW_MS * 1000)).toInt()
            repeat(channels) {
                val value = if (bytes == 2) pcm.getShort() / 32768.0 else pcm.getFloat().toDouble()
                energy[window] += value * value
                sampleCounts[window]++
            }
        }
    }
    fun result(): LongArray {
        check(sampleCounts.any { it > 0 }) { "Aucun échantillon audio décodé." }
        for (index in energy.indices) if (sampleCounts[index] > 0) energy[index] /= sampleCounts[index]
        return KarmaRhythm.accents(energy)
    }
    fun pcmEncoding(format: MediaFormat): Int =
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        else AudioFormat.ENCODING_PCM_16BIT

    val measurement = KarmaMeasurements.start(context, "audio_analysis",
        org.json.JSONObject().put("source_duration_ms", durationMs))
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("Ce fichier ne contient pas de piste audio.")
        val format = extractor.getTrackFormat(track)
        extractor.selectTrack(track)
        val mime = requireNotNull(format.getString(MediaFormat.KEY_MIME))
        if (mime == "audio/raw") {
            val pcm = ByteBuffer.allocateDirect(256 * 1024)
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val encoding = pcmEncoding(format)
            while (true) {
                operation.ensureActive()
                val time = extractor.sampleTime
                if (time < 0 || time >= duration * 1000) break
                pcm.clear()
                val size = extractor.readSampleData(pcm, 0)
                if (size < 0) break
                pcm.position(0)
                pcm.limit(size)
                accumulate(pcm, time, sampleRate, channels, encoding)
                extractor.advance()
            }
            return result().also { measurement.finish("ok", org.json.JSONObject().put("accents", it.size)) }
        }
        val decoder = MediaCodec.createDecoderByType(mime)
        try {
            decoder.configure(format, null, null, 0)
            decoder.start()
            var endOfInput = false
            var idle = 0
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val info = MediaCodec.BufferInfo()
            while (true) {
                operation.ensureActive()
                if (!endOfInput) {
                    val index = decoder.dequeueInputBuffer(5_000)
                    if (index >= 0) {
                        val input = requireNotNull(decoder.getInputBuffer(index))
                        input.clear()
                        val time = extractor.sampleTime
                        val size = if (time < 0 || time >= duration * 1000) -1 else extractor.readSampleData(input, 0)
                        endOfInput = size < 0
                        if (endOfInput) decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        else {
                            decoder.queueInputBuffer(index, 0, size, time, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = decoder.dequeueOutputBuffer(info, 5_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val output = decoder.outputFormat
                    sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    encoding = pcmEncoding(output)
                }
                if (index < 0) {
                    check(++idle < 1_000) { "Le décodeur audio ne répond plus." }
                    continue
                }
                idle = 0
                try {
                    if (info.size > 0) {
                        val pcm = requireNotNull(decoder.getOutputBuffer(index))
                        pcm.position(info.offset)
                        pcm.limit(info.offset + info.size)
                        accumulate(pcm, info.presentationTimeUs, sampleRate, channels, encoding)
                    }
                } finally {
                    decoder.releaseOutputBuffer(index, false)
                }
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } finally {
            decoder.release()
        }
        return result().also { measurement.finish("ok", org.json.JSONObject().put("accents", it.size)) }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        measurement.finish("cancelled", null)
        throw cancelled
    } finally {
        extractor.release()
        measurement.finish("error", null)
    }
}
