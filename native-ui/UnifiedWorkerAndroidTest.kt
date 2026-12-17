package com.tiggy.qwenimage.engine

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnifiedWorkerAndroidTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    // No model or network needed; --version returns normally in the pinned sd-cli main().
    // The bridge checks that the process matches the chosen backend before loading the library.
    private suspend fun probe(engine: String, backend: String) {
        assertEquals(setOf("cpu", "vulkan"), UnifiedVideoRouting.installedBackends(context))
        val worker = InferenceWorkerClient(context)
        val exit = withTimeout(20_000L) {
            worker.run(
                jobId = "unified-version-probe-$backend",
                engine = engine,
                args = listOf("karma-unified-jni", "--version")
            ) { }
        }
        assertEquals(0, exit)
    }

    @Test fun cpuVersionProbeCompletesInIsolatedWorker() = runBlocking {
        probe(InferenceWorkerProtocol.ENGINE_UNIFIED_CPU, "cpu")
    }

    @Test fun vulkanVersionProbeCompletesInIsolatedWorker() = runBlocking {
        assumeTrue("Device must advertise Vulkan support", UnifiedVideoRouting.hasVulkan(context))
        probe(InferenceWorkerProtocol.ENGINE_UNIFIED_VULKAN, "vulkan")
    }
}
