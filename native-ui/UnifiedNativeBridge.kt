package com.tiggy.qwenimage.engine

import android.app.Application
import android.os.Build
import android.system.Os
import java.io.FileDescriptor
import java.io.FileInputStream

/** Both artifacts export the same JNI name: load exactly one in each dedicated process. */
object UnifiedNativeBridge {
    private var loadedBackend: String? = null

    @Synchronized
    fun run(backend: String, args: Array<String>, callback: LogByteCallback): Int {
        check(Build.VERSION.SDK_INT >= 28)
        require(backend == "cpu" || backend == "vulkan")
        check(Application.getProcessName().endsWith(":engine_unified_$backend")) {
            "Unified native engine must run in its dedicated $backend inference worker"
        }
        check(loadedBackend == null || loadedBackend == backend) {
            "Cannot load both experimental engines into a single process"
        }
        require(args.isNotEmpty())
        if (loadedBackend == null) {
            System.loadLibrary("karma_unified_$backend")
            System.loadLibrary("karma_unified_runtime")
            loadedBackend = backend
        }
        return captureOutput(callback) {
            if (args.getOrNull(1) != "--version") {
                val devices = nativeListDevices(backend).toString(Charsets.UTF_8)
                callback.onBytes(("Périphériques ggml détectés :\n$devices\n").toByteArray(Charsets.UTF_8))
                check(UnifiedVideoRouting.devicePresent(devices, backend)) {
                    "Le moteur $backend ne détecte pas son périphérique de calcul."
                }
                // App-only request; never forward this sentinel to the upstream CLI.
                if (args.size == 2 && args[1] == "--karma-probe-devices") return@captureOutput 0
            }
            nativeRun(args)
        }
    }

    /**
     * Native CLI uses stdout/stderr (not Android Log). Redirect only in this dedicated process.
     * Drain continuously to avoid blocking native inference on a full pipe.
     */
    private fun captureOutput(callback: LogByteCallback, block: () -> Int): Int {
        val pipe = Os.pipe()
        var savedOut: FileDescriptor? = null
        var savedErr: FileDescriptor? = null
        var input: FileInputStream? = null
        var reader: Thread? = null
        var writerOpen = true
        var outRedirected = false
        var errRedirected = false
        try {
            val originalOut = Os.dup(FileDescriptor.out)
            savedOut = originalOut
            val originalErr = Os.dup(FileDescriptor.err)
            savedErr = originalErr
            val stream = FileInputStream(pipe[0])
            input = stream
            val drain = Thread({
                val chunk = ByteArray(4096)
                try {
                    while (true) {
                        val count = stream.read(chunk)
                        if (count < 0) break
                        if (count > 0) runCatching { callback.onBytes(chunk.copyOf(count)) }
                    }
                } catch (_: java.io.IOException) { }
            }, "karma-unified-log").apply { isDaemon = true }
            reader = drain
            drain.start()
            nativeFlushOutput()
            Os.dup2(pipe[1], 1)
            outRedirected = true
            Os.dup2(pipe[1], 2)
            errRedirected = true
            Os.close(pipe[1])
            writerOpen = false
            return block()
        } finally {
            runCatching { nativeFlushOutput() }
            if (outRedirected) savedOut?.let { runCatching { Os.dup2(it, 1) } }
            if (errRedirected) savedErr?.let { runCatching { Os.dup2(it, 2) } }
            savedOut?.let { runCatching { Os.close(it) } }
            savedErr?.let { runCatching { Os.close(it) } }
            if (writerOpen) runCatching { Os.close(pipe[1]) }
            reader?.let { runCatching { it.join(2000L) } }
            input?.let { runCatching { it.close() } }
            if (pipe[0].valid()) runCatching { Os.close(pipe[0]) }
        }
    }

    @JvmStatic
    private external fun nativeRun(args: Array<String>): Int
    @JvmStatic
    private external fun nativeListDevices(backend: String): ByteArray
    @JvmStatic
    private external fun nativeFlushOutput()
}
