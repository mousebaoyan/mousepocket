package cn.mousebaoyan.mousepocket.update

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Version
import cn.mousebaoyan.mousepocket.core.changelog
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.share
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** latest.json beside each release's package. Versions before [oldest] have to be updated before they go on; [log] is the changelog of the last ones. */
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

/** When to look for a new version, and what to offer of it (docs/design.md §11). */
class Updates(private val pocket: Pocket) {
    private val context = pocket.context
    private val releases = Releases(context) { pocket.usage.count(it) }
    private val saved = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    val latest = MutableStateFlow(releases.last)
    val state = MutableStateFlow(latest.value?.let(::known) ?: Update.None)
    val looked = MutableStateFlow(Looked(saved.getLong("checked", 0) / 1000))

    init {
        pocket.always.launch { refused.collect(pocket::say) }
    }

    private val looking = Mutex()
    private val working = Mutex()

    /** Whether what goes over the network now may cost something. */
    private val metered get() = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /** How far this one had come before the app was last closed. */
    private fun known(release: Release): Update = when {
        release.code <= BuildConfig.VERSION_CODE -> Update.None
        releases.has(release) -> Update.Ready(release)
        else -> Update.Found(release)
    }

    /** Looks for a new version, unless that was done within [after] seconds, and gets it ready where that costs nothing. */
    suspend fun check(after: Long = 0) {
        looking.withLock {
            // One yet to come was made with the phone's clock wrong.
            if (now() - looked.value.at in 0..<after) return@withLock
            try {
                val release = releases.look()
                saved.edit { putLong("checked", System.currentTimeMillis()) }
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
            is Update.None -> releases.clear()
            is Update.Found, is Update.Failed -> if (!metered) found.release?.let { download(it) }
            else -> Unit
        }
    }

    /** Someone has the app in front of them, which may have been in the background for days. */
    suspend fun opened() {
        check(after = OPENED)
    }

    /** Nobody has: a new version is got ready, and told of once. */
    suspend fun alone() {
        if (metered) return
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
            releases.download(release) { tell(Update.Loading(release, it)) }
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

    /** Once someone has the app in front of them, as the system may ask them first; from behind other apps it can't. */
    suspend fun install() {
        context.visible.first { it }
        releases.install()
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

    /** There is no going on with this version (docs/design.md §9). */
    val tooOld: Boolean get() = (latest.value?.oldest ?: 0) > BuildConfig.VERSION_CODE
}
