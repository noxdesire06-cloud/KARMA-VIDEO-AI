package com.tiggy.qwenimage.engine

import android.app.Application
import android.os.Build

/** Both artifacts export the same JNI name: load exactly one in each dedicated process. */
object UnifiedNativeBridge {
    private var loadedBackend: String? = null

    @Synchronized
    fun run(backend: String, args: Array<String>): Int {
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
            loadedBackend = backend
        }
        return nativeRun(args)
    }

    @JvmStatic
    private external fun nativeRun(args: Array<String>): Int
}
