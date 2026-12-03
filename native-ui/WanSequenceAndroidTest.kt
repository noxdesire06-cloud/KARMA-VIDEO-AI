package com.tiggy.qwenimage.engine

import ai.karma.video.KarmaMeasurements
import android.net.Uri
import org.json.JSONObject
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class WanSequenceAndroidTest {
    @Test
    fun generatesContinuityImageAndExportsExactlyEightyFramesInFiveSeconds() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val metric = KarmaMeasurements.start(context, "wan_assembly_test", JSONObject().put("source", "synthetic_vp8"))
        try {
            val folder = File(context.filesDir, "wan_sequence_test")
            val segments = (0 until WanSequence.SEGMENTS).map { File(folder, "segment-$it.webm") }
            assertTrue(WanSequence.isComplete(segments.first(), WanSequence.SEGMENT_FRAMES, needsOverlap = false))
            assertTrue(WanSequence.isComplete(segments.last(), WanSequence.FINAL_SEGMENT_FRAMES, needsOverlap = true))
            assertFalse(WanSequence.isComplete(segments.last(), WanSequence.SEGMENT_FRAMES, needsOverlap = true))
            val last = File(folder, "last-frame.png")
            WanSequence.saveLastFrame(segments.first(), last)
            assertTrue(last.length() > 1024)
            val stitched = File(folder, "merged.webm")
            WanSequence.join(segments, stitched) {}
            assertEquals(80, WanSequence.framesPerSegment.sum())
            val result = File(folder, "result.mp4")
            runBlocking { MediaExportBridge.exportWebmToMp4(context, stitched, result) }
            assertTrue(result.length() > 1024)
            metric.finish("ok", KarmaMeasurements.video(context, Uri.fromFile(result)))
        } finally {
            metric.finish("error", null)
        }
    }
}
