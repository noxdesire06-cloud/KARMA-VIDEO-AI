package com.tiggy.qwenimage.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KarmaVideoProfileTest {
    @Test
    fun previewUsesTheValidatedWanParameters() {
        val settings = KarmaVideoProfile.Preview.applyTo(VideoSettings(prompt = "Dancing"), false)
        settings.validateOnDevice()
        assertEquals(256, settings.width)
        assertEquals(448, settings.height)
        assertEquals(5, settings.numFrames)
        assertEquals(1, settings.steps)
        assertEquals(4, settings.threads)
    }

    @Test
    fun fastFiveSecondModeUsesTheMeasuredWanSegmentParameters() {
        val profile = KarmaVideoProfile.Preview
        val settings = profile.applyTo(VideoSettings(prompt = "Dancing"), warm = false, fiveSeconds = true)
        settings.validateOnDevice()
        assertEquals("Rapide", profile.displayLabel(fiveSeconds = true))
        assertEquals(256, settings.width)
        assertEquals(448, settings.height)
        assertEquals(29, settings.numFrames)
        assertEquals(16, settings.fps)
        assertEquals(1, settings.steps)
    }

    @Test
    fun everyProfileFitsWanAndPreservesTheDraft() {
        val draft = VideoSettings(prompt = "Dancing", seed = 123)
        for (profile in KarmaVideoProfile.entries) {
            val normal = profile.applyTo(draft, false)
            val warm = profile.applyTo(draft, true)
            normal.validateOnDevice()
            warm.validateOnDevice()
            assertEquals(draft.prompt, warm.prompt)
            assertEquals(draft.seed, warm.seed)
            assertTrue(warm.threads < normal.threads)
        }
    }
}
