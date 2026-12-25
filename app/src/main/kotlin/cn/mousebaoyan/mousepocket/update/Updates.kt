package cn.mousebaoyan.mousepocket.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.app.PendingIntentCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.PhoneDns
import cn.mousebaoyan.mousepocket.core.Version
import cn.mousebaoyan.mousepocket.core.changelog
import cn.mousebaoyan.mousepocket.core.newestVersion
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.share
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import okhttp3.Request

/** latest.json beside each release's package. Versions before [oldest] no longer work with the sites; [log] is the changelog of the last ones. */
@Serializable
data class Release(val code: Int, val version: String, val file: String, val size: Long, val oldest: Int = 0, val log: String = "") {
    /** The versions someone gets by it, the newest first. */
    fun brings(): List<Version> = changelog(log).take(code - BuildConfig.VERSION_CODE)
}

sealed interface Update {
    val release: Release?

    data object None : Update {
        override val release = null
    }
    data class Found(override val release: Release) : Update
    data class Loading(override val release: Release, val share: Float) : Update
    data class Ready(override val release: Release) : Update
    data class Failed(override val release: Release) : Update
}

/** When someone last looked for a new version, in Unix seconds; or with an [error], why the last try came to nothing. */
data class Looked(val at: Long, val error: String? = null)

/** How old the last look may be as someone opens the app, and while nobody does. */
private const val OPENED = 3600L
private const val ALONE = 6 * 3600L
/** For how long a version that was put off isn't offered again. */
private const val PUT_OFF = 86_400L

/** Every release is put in both places, the same files under the same names. */
private enum class Source(val files: String) { GITHUB(BuildConfig.GITHUB), ATOMGIT(BuildConfig.ATOMGIT) }

/**
 * New versions from GitHub, or from AtomGit when that is slow or can't be reached, whichever did last
 * first (docs/design.md §11). Neither is trusted: the system takes a package only with this one's signature.
 */
class Updates(private val pocket: Pocket) {
    private val context = pocket.context
    private val saved = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    val latest = MutableStateFlow(saved.getString("latest", null)?.let { runCatching { ApiJson.decodeFromString<Release>(it) }.getOrNull() })
    val state = MutableStateFlow(latest.value?.let(::known) ?: Update.None)
    val looked = MutableStateFlow(Looked(saved.getLong("checked", 0) / 1000))
    private val looking = Mutex()
    private val working = Mutex()

    /** Whether what goes over the network now may cost something. */
    private val metered get() = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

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
                    pocket.usage.count("update.${source.name.lowercase()}")
                    saved.edit { putString("source", source.name) }
                }
            } catch (e: IOException) {
                pocket.usage.count("update.${source.name.lowercase()}_failed")
                if (last) throw e
                Journal.failed("$what from ${source.name}", e)
            }
        }
        error("No sources")
    }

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

    /** How far this one had come before the app was last closed. */
    private fun known(release: Release): Update = when {
        release.code <= BuildConfig.VERSION_CODE -> Update.None
        saved.getInt("file", 0) == release.code && file.length() == release.size -> Update.Ready(release)
        else -> Update.Found(release)
    }

    /** Looks for a new version, unless that was done within [after] seconds, and gets it ready where that costs nothing. */
    suspend fun check(after: Long = 0) {
        looking.withLock {
            // One yet to come was made with the phone's clock wrong.
            if (now() - looked.value.at in 0..<after) return@withLock
            try {
                val release = fetch()
                saved.edit { putLong("checked", System.currentTimeMillis()).putString("latest", ApiJson.encodeToString(Release.serializer(), release)) }
                latest.value = release
                if ((state.value as? Update.Loading)?.release?.code != release.code) state.value = known(release)
                looked.value = Looked(now())
                Journal.say("updates: the latest is ${release.version}")
            } catch (e: IOException) {
                Journal.failed("updates: neither answers", e)
                looked.value = looked.value.copy(error = if (pocket.listener.network.value == null) "网络未连接，无法检查更新" else "暂时无法检查更新，请稍后重试")
            }
        }
        when (val found = state.value) {
            is Update.None -> withContext(Dispatchers.IO) { file.delete() }
            is Update.Found, is Update.Failed -> if (!metered) found.release?.let { download(it) }
            else -> Unit
        }
    }

    /** Someone has the app in front of them, which may have been in the background for days. */
    suspend fun opened() {
        if (pocket.choices.now.looksForUpdates) check(after = OPENED)
    }

    /** Nobody has: a new version is got ready, and told of once. */
    suspend fun alone() {
        if (!pocket.choices.now.looksForUpdates || metered) return
        check(after = ALONE)
        val release = (state.value as? Update.Ready)?.release ?: return
        if (context.visible.value || saved.getInt("told", 0) == release.code || !pocket.notices.open(Kind.UPDATE)) return
        saved.edit { putInt("told", release.code) }
        pocket.notices.updatable(release)
    }

    /** Whether to offer it: it is here, or can be had for some of someone's data, and wasn't put off just now. */
    fun offers(update: Update): Boolean {
        val release = update.release ?: return false
        val there = update is Update.Ready || update is Update.Found && metered
        return there && !(saved.getInt("putOff", 0) == release.code && now() - saved.getLong("putOffAt", 0) < PUT_OFF)
    }

    fun putOff() {
        val release = state.value.release ?: return
        saved.edit { putInt("putOff", release.code).putLong("putOffAt", now()) }
    }

    /** Of one that isn't the latest any more there is nothing to tell. */
    private fun tell(update: Update) {
        if (update.release?.code == latest.value?.code) state.value = update
    }

    /** Whether it is ready to be installed then. Where a newer one came out meanwhile, that is the one it goes on with. */
    suspend fun download(release: Release): Boolean {
        val got = bring(release)
        val newer = latest.value?.takeIf { it.code > release.code }
        return if (newer != null) download(newer) else got
    }

    private suspend fun bring(release: Release): Boolean {
        if (!working.tryLock()) return false
        return try {
            withContext(Dispatchers.IO) { if (saved.getInt("file", 0) != release.code) file.delete() }
            saved.edit { putInt("file", release.code) }
            from("The package") { source, last -> take("${source.files}/download/v${release.version}/${release.file}", release, patient = last) }
            tell(Update.Ready(release))
            true
        } catch (e: IOException) {
            Journal.failed("updates: neither has the package", e)
            tell(Update.Failed(release))
            false
        } finally {
            working.unlock()
        }
    }

    /** Goes on from what is there. Not [patient], it gives up when two more minutes wouldn't do. */
    private suspend fun take(url: String, release: Release, patient: Boolean) = withContext(Dispatchers.IO) {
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
                    tell(Update.Loading(release, have / release.size.toFloat()))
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
    }

    /** Every version up to this one, from the changelog that came along. */
    val versions: List<Version> by lazy { changelog(context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }) }

    /** The versions since the one last used, once after an update. */
    fun news(): List<Version> {
        val seen = pocket.choices.now.seenVersion
        if (seen == BuildConfig.VERSION_CODE) return emptyList()
        pocket.choices.change { copy(seenVersion = BuildConfig.VERSION_CODE) }
        return if (seen in 1..<BuildConfig.VERSION_CODE) versions.take(BuildConfig.VERSION_CODE - seen) else emptyList()
    }

    /** The sites have moved on past this version. */
    val tooOld: Boolean get() = (latest.value?.oldest ?: 0) > BuildConfig.VERSION_CODE
}

/** The system asks to confirm where it won't go ahead by itself, and says why when it can't. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> context.pocket.say("安装失败：${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()}")
        }
    }
}
