package com.tiggy.qwenimage.engine

import android.app.Application
import android.os.Build

/** Experimental native binding; never load into the main application process. */
object UnifiedNativeBridge {
    private var loaded = false

    @Synchronized
    fun run(args: Array<String>): Int {
        check(Build.VERSION.SDK_INT >= 28)
        check(Application.getProcessName().endsWith(":engine")) {
            "Unified native engine must run in the dedicated inference worker"
        }
        require(args.isNotEmpty())
        if (!loaded) {
            System.loadLibrary("karma_unified_jni")
            loaded = true
        }
        return nativeRun(args)
    }

    @JvmStatic
    private external fun nativeRun(args: Array<String>): Int
}
