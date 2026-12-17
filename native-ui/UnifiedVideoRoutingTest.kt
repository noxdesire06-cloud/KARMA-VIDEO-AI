package com.tiggy.qwenimage.engine

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class UnifiedVideoRoutingTest {
    @Test fun identifiesCanonicalNativeDeviceNamesNotDescriptions() {
        val devices = "CPU\tARM CPU\nVulkan0\tImmortalis-G720\n"
        assertTrue(UnifiedVideoRouting.devicePresent(devices, "cpu"))
        assertTrue(UnifiedVideoRouting.devicePresent(devices, "vulkan"))
        assertFalse(UnifiedVideoRouting.devicePresent("CPU\tVulkan0 advertised only\n", "vulkan"))
        assertFalse(UnifiedVideoRouting.devicePresent("Vulkan1\tOther GPU\n", "vulkan"))
        assertFalse(UnifiedVideoRouting.devicePresent("", "cpu"))
    }
    @Test fun combinedBackendSelectionIsConservativeAndExplicit() {
        val installed = setOf("cpu", "vulkan")
        assertEquals("", UnifiedVideoRouting.resolve("", installed, true))
        assertEquals("cpu", UnifiedVideoRouting.resolve("auto", installed, true))
        assertEquals("cpu", UnifiedVideoRouting.resolve("auto", installed, false))
        assertEquals("vulkan", UnifiedVideoRouting.resolve("vulkan", installed, true))
        assertNull(UnifiedVideoRouting.resolve("vulkan", installed, false))
        assertNull(UnifiedVideoRouting.resolve("cpu", setOf("vulkan"), true))
        assertNull(UnifiedVideoRouting.resolve("auto", emptySet(), true))
        assertNull(UnifiedVideoRouting.resolve("invalid", installed, true))
    }
    @Test fun explicitBackendsKeepDiskResidencyAndCpuVae() {
        val image = File.createTempFile("karma-reference", ".png")
        try {
            val options = SdCliVideoOptions(
                diffusionModel = File("dit.gguf"), textEncoder = File("t5.gguf"), vae = File("vae.gguf"),
                output = File("video.webm"), prompt = "test", width = 256, height = 448,
                frames = 5, fps = 16, steps = 1, seed = 42, shift = 5f, initImage = image,
                useOpenCl = true, threads = 8, maxVramGb = 6f
            )
            for (backend in listOf("cpu", "vulkan")) {
                val command = UnifiedVideoRouting.command(options, backend)
                fun value(flag: String) = command[command.indexOf(flag) + 1]
                assertEquals(if (backend == "vulkan") "all=cpu,diffusion=vulkan0" else "cpu", value("--backend"))
                assertEquals("disk", value("--params-backend"))
                assertEquals("4", value("-t"))
                assertTrue(command.contains("--vae-tiling"))
                assertFalse(command.contains("--max-vram"))
                assertFalse(command.contains("--offload-to-cpu"))
                assertFalse(command.contains("--diffusion-fa"))
            }
            assertThrows(IllegalArgumentException::class.java) {
                UnifiedVideoRouting.command(options.copy(frames = 29), "vulkan")
            }
            assertThrows(IllegalArgumentException::class.java) {
                UnifiedVideoRouting.command(options, "opencl")
            }
        } finally {
            image.delete()
        }
    }
}
