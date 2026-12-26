package cn.mousebaoyan.mousepocket

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.content.edit
import cn.mousebaoyan.mousepocket.core.beijing
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.usage.Crash
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * What went on, in a file on the phone, for someone to pass on when a reminder stayed away or the app ended by itself
 * (docs/design.md §12). It has words of the app's own, numbers and the system's names, and of a failure its kind and
 * place: never what anyone wrote, who they are, or an address.
 */
object Journal {
    /** The file goes aside at this size, in place of the one before. */
    private const val MOST = 256 * 1024L
    /** One that ends within this many milliseconds of being opened can't be used. */
    private const val SOON = 20_000L
    /** So far down a stack is enough to find a place in the code by. */
    private const val DEEP = 16
    /** What R8 puts for each source file: which of its mappings names it, the same all over. */
    private val MAPPING = Regex("r8-map-id-\\w+")
    private lateinit var dir: File
    private val writer = Executors.newSingleThreadExecutor()
    private val file get() = File(dir, "log.txt")
    private val older get() = File(dir, "older.txt")
    /** There from when the app ended by itself until that was passed on: the version and where it was, until the tally has them. */
    private val crash get() = File(dir, "crashed")

    val crashed: Boolean get() = crash.exists()

    /** Which version ended by itself, and how often without anyone leaving it in between. */
    private val falls get() = File(dir, "falls")
    /** When someone opened it in this process, or this began. */
    private var opened = Process.getStartElapsedRealtime()

    /** It has ended by itself again and again as it was opened, and is not to be opened that way once more (update/Rescue.kt). */
    var falling = false
        private set

    fun open(context: Context) {
        dir = File(context.filesDir, "journal").apply { mkdirs() }
        falling = fallen() > 1
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            // At once, as the process ends with it.
            write("crashed on ${thread.name}: ${places(e)}")
            try {
                // After it was in use for a while, it can be opened.
                falls.writeText("${BuildConfig.VERSION_CODE} ${if (SystemClock.elapsedRealtime() - opened < SOON) fallen() + 1 else 1}")
                crash.writeText("${BuildConfig.VERSION_NAME}\n${places(e)}")
            } catch (_: IOException) {
            }
            system?.uncaughtException(thread, e)
        }
        say(if (falling) "started, after ${fallen()} crashes" else "started")
        // The rest asks the app.
        if (!falling) writer.execute {
            (about(context) + ends(context)).forEach(::write)
            if (crash.length() == 0L) return@execute
            // Without its second half where the phone was full.
            crash.readText().split('\n', limit = 2).takeIf { it.size == 2 }?.let { (version, trace) ->
                runBlocking { context.pocket.usage.crashed(Crash(crash.lastModified() / 1000, frozen = false, trace), version).join() }
            }
            crash.writeText("")
        }
    }

    private fun fallen(): Int = try {
        // Half of it is all there may be, as the app was ending.
        val said = falls.readText().split(' ').map(String::toIntOrNull)
        if (said.first() == BuildConfig.VERSION_CODE) said.getOrNull(1) ?: 0 else 0
    } catch (_: IOException) {
        0
    }

    /** Someone has it in front of them, or no longer: whoever could leave it had it open. */
    fun seen(on: Boolean) {
        say(if (on) "in front" else "out of sight")
        if (on) opened = SystemClock.elapsedRealtime() else if (!falling) writer.execute { falls.delete() }
    }

    /** To be opened as ever. */
    fun risen() {
        falling = false
        falls.delete()
    }

    fun say(text: String) {
        Log.i("Mousepocket", text)
        writer.execute { write(text) }
    }

    /** [what] came to nothing with [e], of which the phone's own log has all. */
    fun failed(what: String, e: Throwable) {
        Log.i("Mousepocket", what, e)
        writer.execute { write("$what: ${kinds(e)}") }
    }

    /** What it was and what that came of. */
    private fun kinds(e: Throwable) = generateSequence(e) { it.cause }.take(4).joinToString(" < ") { it.javaClass.name }

    /** The same with where each was in the code, as scripts/retrace.sh reads it. */
    private fun places(e: Throwable) = generateSequence(e) { it.cause }.take(4)
        .joinToString("\nCaused by: ") { one -> (listOf(one.javaClass.name) + one.stackTrace.take(DEEP).map { "    at $it" }).joinToString("\n") }.replace(MAPPING, "SourceFile")

    /** Where the main thread was as the app stopped answering, from what the system wrote down of all of them. */
    @RequiresApi(30)
    private fun stuck(end: ApplicationExitInfo): String = end.traceInputStream?.bufferedReader()?.useLines { lines ->
        lines.dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.map { it.trim() }.filter { it.startsWith("at ") }.take(DEEP).joinToString("\n") { "    $it" }.replace(MAPPING, "SourceFile")
    }.orEmpty()

    @Synchronized
    private fun write(text: String) {
        try {
            if (file.length() > MOST) file.renameTo(older)
            file.appendText("${now().beijing().toString().replace('T', ' ')} $text\n")
        } catch (_: IOException) {
            // The phone is full, say, which is no reason to fail.
        }
    }

    /** What phone this is and what it lets the app do, as of now. */
    private fun about(context: Context): List<String> {
        val pocket = context.pocket
        val choices = pocket.choices.now
        val power = context.getSystemService(PowerManager::class.java)
        return listOf(
            "鼠兜 ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.DISPLAY}",
            "notifications ${pocket.notices.allowed}, exact alarms ${pocket.alarms.exact}, battery not restricted ${power.isIgnoringBatteryOptimizations(context.packageName)}, power saving ${power.isPowerSaveMode}, " +
                "calendars ${pocket.calendar.allowed}",
            "hears ${choices.hearing}, as alarm clock ${choices.asAlarmClock}, unseen ${choices.unseen}, muted ${choices.muted}",
        )
    }

    /** Why the app's processes since the last time ended, as the system has it. */
    private fun ends(context: Context): List<String> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        val saved = context.getSharedPreferences("journal", Context.MODE_PRIVATE)
        val seen = saved.getLong("ends", 0)
        val ends = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 8).filter { it.timestamp > seen }.sortedBy { it.timestamp }
        ends.lastOrNull()?.let { saved.edit { putLong("ends", it.timestamp) } }
        return ends.map { end ->
            val why = WHY.getOrElse(end.reason) { "for another reason" }
            context.pocket.usage.count("end.${why.replace(' ', '_')}")
            if (end.reason == ApplicationExitInfo.REASON_ANR) context.pocket.usage.crashed(Crash(end.timestamp / 1000, frozen = true, stuck(end)))
            "ended at ${(end.timestamp / 1000).beijing()}: $why, status ${end.status}, importance ${end.importance}"
        }
    }

    /** The reasons of [android.app.ApplicationExitInfo], by number. */
    private val WHY = listOf(
        "unknown", "by itself", "signaled", "low memory", "crashed", "crashed in native code", "not responding", "failed to start", "a permission changed", "too much of a resource",
        "asked for by the user", "stopped by the user", "what it depends on ended", "other", "frozen", "the package changed", "updated",
    )

    /** All of it in one file with how things stand now, for another app to read. */
    suspend fun gather(context: Context): Uri = withContext(Dispatchers.IO) {
        val to = File(context.cacheDir, "journal/mousepocket-log.txt").apply { parentFile!!.mkdirs() }
        // After what was said till now.
        writer.submit {
            to.writeText((if (falling) listOf("鼠兜 ${BuildConfig.VERSION_NAME}", "") else about(context) + "").joinToString("\n"))
            for (one in listOf(older, file)) if (one.exists()) to.appendBytes(one.readBytes())
        }.get()
        crash.delete()
        FileProvider.getUriForFile(context, "${context.packageName}.files", to)
    }
}
