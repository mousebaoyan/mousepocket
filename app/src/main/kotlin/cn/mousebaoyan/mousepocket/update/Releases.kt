package cn.mousebaoyan.mousepocket.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.app.PendingIntentCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.PhoneDns
import cn.mousebaoyan.mousepocket.core.newestVersion
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import okhttp3.Request

/** Every release is put in both places, the same files under the same names. */
private enum class Source(val files: String) { GITHUB(BuildConfig.GITHUB), ATOMGIT(BuildConfig.ATOMGIT) }

/** Why a new version wasn't installed, for the page that is open. */
val refused = MutableSharedFlow<String>(extraBufferCapacity = 1)

/**
 * Finds the latest release on GitHub, or on AtomGit when that is slow or can't be reached, whichever did last first, fetches
 * its package and has the system install it. It needs nothing else of the app, which Rescue.kt counts on.
 */
class Releases(private val context: Context, private val count: (String) -> Unit = {}) {
    private val saved = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    // Neither the sites' cookies nor what phone this is goes to either.
    private val client = OkHttpClient.Builder().dns(PhoneDns()).connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val file get() = File(context.cacheDir, "update.apk")

    private fun get(url: String, from: Long = 0) = client.newCall(Request.Builder().url(url).apply { if (from > 0) header("Range", "bytes=$from-") }.build())

    private suspend fun text(url: String): String = withContext(Dispatchers.IO) {
        get(url).execute().use { if (it.isSuccessful) it.body.string() else throw IOException("$url answered ${it.code}") }
    }

    /** Tries both, the one that did last time first, and remembers which did. */
    private suspend fun <T> from(what: String, ask: suspend (Source, last: Boolean) -> T): T {
        val sources = Source.entries.sortedByDescending { it.name == saved.getString("source", null) }
        for (source in sources) {
            val last = source == sources.last()
            try {
                return ask(source, last).also {
                    count("update.${source.name.lowercase()}")
                    saved.edit { putString("source", source.name) }
                }
            } catch (e: IOException) {
                count("update.${source.name.lowercase()}_failed")
                if (last) throw e
                Journal.failed("$what from ${source.name}", e)
            }
        }
        error("No sources")
    }

    /** The latest there was, as of the last look. */
    val last: Release? get() = saved.getString("latest", null)?.let { runCatching { ApiJson.decodeFromString<Release>(it) }.getOrNull() }

    /** Asks for the latest there is. */
    suspend fun look(): Release = fetch().also { saved.edit { putString("latest", ApiJson.encodeToString(it)) } }

    private suspend fun fetch(): Release = from("The latest") { source, _ ->
        val at = when (source) {
            Source.GITHUB -> "latest/download"
            Source.ATOMGIT -> "download/v${newestVersion(text(BuildConfig.ATOMGIT_TAGS)) ?: throw IOException("No versions")}"
        }
        try {
            ApiJson.decodeFromString(text("${source.files}/$at/latest.json"))
        } catch (e: SerializationException) {
            // AtomGit answers with a page where there is no such file, as while a release is on its way there.
            throw IOException("Not a release", e)
        }
    }

    /** Whether the whole package of this one is here. */
    fun has(release: Release) = saved.getInt("file", 0) == release.code && file.length() == release.size

    suspend fun clear() = withContext(Dispatchers.IO) { file.delete() }

    /** Fetches its package, from where an earlier try ended. */
    suspend fun download(release: Release, onShare: (Float) -> Unit) {
        withContext(Dispatchers.IO) { if (saved.getInt("file", 0) != release.code) file.delete() }
        saved.edit { putInt("file", release.code) }
        from("The package") { source, last -> take("${source.files}/download/v${release.version}/${release.file}", release, patient = last, onShare) }
    }

    /** Goes on from what is there. Not [patient], it gives up when two more minutes wouldn't do. */
    private suspend fun take(url: String, release: Release, patient: Boolean, onShare: (Float) -> Unit) = withContext(Dispatchers.IO) {
        var have = file.length()
        if (have == release.size) return@withContext
        if (have > release.size) {
            file.delete()
            have = 0
        }
        get(url, have).execute().use { response ->
            if (!response.isSuccessful) throw IOException("${response.code}")
            // One that sends it all again starts it over.
            val append = response.code == 206
            if (!append) have = 0
            val began = System.currentTimeMillis()
            val start = have
            FileOutputStream(file, append).use { out ->
                val source = response.body.source()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    have += read
                    onShare(have / release.size.toFloat())
                    val spent = System.currentTimeMillis() - began
                    if (!patient && spent > 10_000 && (release.size - have) / ((have - start) / spent.toFloat()).coerceAtLeast(0.001f) > 120_000) throw IOException("Too slow")
                }
            }
        }
        if (file.length() != release.size) throw IOException("Ended at ${file.length()} of ${release.size}")
    }

    /** An app may replace itself without being asked again, where the phone lets it. */
    @SuppressLint("RequestInstallPackagesPolicy")
    suspend fun install() = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            // Whatever the file is, it goes in this one's place or nowhere, and so has to have its signature.
            params.setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("base", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val done = checkNotNull(PendingIntentCompat.getBroadcast(context, id, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT, true))
                session.commit(done.intentSender)
            }
        } catch (e: IOException) {
            // No room for it, say.
            Journal.failed("updates: can't install", e)
            refused.emit("无法安装新版本，请检查存储空间后重试")
        } catch (e: SecurityException) {
            Journal.failed("updates: may not install", e)
            refused.emit("此设备不允许安装应用")
        }
    }
}

/** The system asks to confirm where it won't go ahead by itself, and says why when it can't. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> refused.tryEmit("安装失败：${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()}")
        }
    }
}
