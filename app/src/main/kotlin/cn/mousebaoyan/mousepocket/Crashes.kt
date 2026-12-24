package cn.mousebaoyan.mousepocket

import android.content.Context
import cn.mousebaoyan.mousepocket.core.beijing
import cn.mousebaoyan.mousepocket.data.USER_AGENT
import cn.mousebaoyan.mousepocket.data.now
import java.io.File
import java.io.IOException

private val Context.crash get() = File(filesDir, "crash.txt")

/** Writes down why the app ended unasked. It stays on the phone unless its owner passes it on (docs/design.md §12). */
fun Context.keepCrashes() {
    val system = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, e ->
        try {
            crash.writeText("${now().beijing()} $USER_AGENT\n\n${e.stackTraceToString()}")
        } catch (_: IOException) {
            // The system has to hear of it all the same.
        }
        system?.uncaughtException(thread, e)
    }
}

/** What was written down the last time. */
fun Context.lastCrash(): String? = crash.takeIf { it.exists() }?.readText()
