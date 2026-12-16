package com.tiggy.qwenimage

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Experimental adapter. Invoke on a worker thread, never the Android UI thread. */
object UnifiedEngineProcess {
    data class Result(val exitCode: Int, val timedOut: Boolean, val log: String)

    @Synchronized
    fun run(executable: File, arguments: List<String>, workingDirectory: File,
            timeoutSeconds: Long): Result {
        require(executable.isFile && executable.canExecute())
        require(workingDirectory.isDirectory)
        require(timeoutSeconds in 1..7200)
        val builder = ProcessBuilder(listOf(executable.absolutePath) + arguments)
            .directory(workingDirectory)
            .redirectErrorStream(true)
        builder.environment()["LD_LIBRARY_PATH"] = executable.parentFile!!.absolutePath
        val process = builder.start()
        val log = StringBuilder()
        val reader = thread(isDaemon = true, name = "unified-engine-log") {
            try {
                process.inputStream.bufferedReader().use { input ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        synchronized(log) {
                            log.append(buffer, 0, count)
                            if (log.length > 65536) log.delete(0, log.length - 65536)
                        }
                    }
                }
            } catch (_: java.io.IOException) { }
        }
        try {
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroy()
                if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly()
                process.waitFor(5, TimeUnit.SECONDS)
            }
            reader.join(2000)
            return Result(if (process.isAlive) -1 else process.exitValue(), !finished,
                synchronized(log) { log.toString() })
        } finally {
            if (process.isAlive) process.destroyForcibly()
            process.inputStream.close()
        }
    }
}
