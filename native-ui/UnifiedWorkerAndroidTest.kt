package com.tiggy.qwenimage.engine

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnifiedWorkerAndroidTest {
    // No model or network needed; --version returns normally in the pinned sd-cli main().
    // This exercises binding, System.loadLibrary, JNI dispatch and completion IPC on ARM64.
    @Test fun versionProbeCompletesInIsolatedWorker() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(UnifiedVideoRouting.installedBackend(context) in listOf("cpu", "vulkan"))
        val worker = InferenceWorkerClient(context)
        val exit = withTimeout(20_000L) {
            worker.run(
                jobId = "unified-version-probe",
                engine = InferenceWorkerProtocol.ENGINE_UNIFIED,
                args = listOf("karma-unified-jni", "--version")
            ) { }
        }
        assertEquals(0, exit)
    }
}
