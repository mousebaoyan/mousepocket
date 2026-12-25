package cn.mousebaoyan.mousepocket.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.PendingIntentCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.PhoneDns
import cn.mousebaoyan.mousepocket.core.newestVersion
import cn.mousebaoyan.mousepocket.lastCrash
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.leaveFor
import cn.mousebaoyan.mousepocket.ui.share
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import okhttp3.Request

/** What a version changed, for people. */
@Serializable
data class Notes(val code: Int, val version: String, val changes: List<String>)

/** latest.json beside each release's package. Versions before [oldest] no longer work with the sites. */
@Serializable
data class Release(val code: Int, val version: String, val file: String, val size: Long, val oldest: Int = 0, val notes: List<Notes> = emptyList())

sealed interface Update {
    data object None : Update
    data class Found(val release: Release) : Update
    data class Loading(val release: Release, val share: Float) : Update
    data class Ready(val release: Release) : Update
    data class Failed(val release: Release) : Update
}

private const val EVERY = 6 * 3600_000L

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
    private val working = Mutex()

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
                return ask(source, last).also { saved.edit { putString("source", source.name) } }
            } catch (e: IOException) {
                if (last) throw e
                Log.i("Mousepocket", "$what from ${source.name}: ${e.message}")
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

    /** Now and then by itself, or when someone asks; throws when neither can be reached. */
    suspend fun check(asked: Boolean = false) {
        if (asked || System.currentTimeMillis() - saved.getLong("checked", 0) > EVERY) {
            val release = fetch()
            saved.edit { putLong("checked", System.currentTimeMillis()).putString("latest", ApiJson.encodeToString(Release.serializer(), release)) }
            latest.value = release
            state.value = known(release)
        }
        when (val found = state.value) {
            is Update.None -> withContext(Dispatchers.IO) { file.delete() }
            // Over a network that isn't paid for by the byte, it is got ready at once.
            is Update.Found -> if (asked || !context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered) download(found.release)
            else -> Unit
        }
    }

    suspend fun download(release: Release) {
        if (!working.tryLock()) return
        try {
            withContext(Dispatchers.IO) { if (saved.getInt("file", 0) != release.code) file.delete() }
            saved.edit { putInt("file", release.code) }
            from("The package") { source, last -> take("${source.files}/download/v${release.version}/${release.file}", release, patient = last) }
            state.value = Update.Ready(release)
        } catch (e: IOException) {
            Log.i("Mousepocket", "Neither had the package", e)
            state.value = Update.Failed(release)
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
                    state.value = Update.Loading(release, have / release.size.toFloat())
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

    /** What has changed since the version last used, once after an update. */
    fun news(): List<Notes> {
        val seen = pocket.choices.now.seenVersion
        val notes = latest.value?.notes.orEmpty().filter { it.code in seen + 1..BuildConfig.VERSION_CODE }
        if (seen != BuildConfig.VERSION_CODE) pocket.choices.change { copy(seenVersion = BuildConfig.VERSION_CODE) }
        return if (seen == 0) emptyList() else notes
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

@Composable
fun AboutBody() {
    val context = LocalContext.current
    val pocket = context.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val state by pocket.updates.state.collectAsStateWithLifecycle()
    val latest by pocket.updates.latest.collectAsStateWithLifecycle()
    var checking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        Mouse(size = 84.dp, asleep = false)
        Words("鼠兜", Modifier.padding(top = 6.dp), Type.page)
        Words("版本 ${BuildConfig.VERSION_NAME}", style = Type.small, color = colors.soft)
    }
    Card {
        if (state is Update.None) Item("检查更新", onClick = {
            checking = true
            pocket.always.launch {
                try {
                    pocket.updates.check(asked = true)
                    if (pocket.updates.state.value is Update.None) pocket.say("已是最新版本")
                } catch (_: IOException) {
                    pocket.say("暂时无法检查更新，请稍后重试")
                } finally {
                    checking = false
                }
            }
        }, lead = { Lead(Icons.Download) }) { if (checking) Words("正在检查", style = Type.small, color = colors.soft) }
        else Cell { UpdateCard(state) }
        Toggle("自动检查更新", "使用无线网络时自动下载，安装前由你确认", choices.looksForUpdates) { pocket.choices.change { copy(looksForUpdates = it) } }
    }
    val notes = latest?.notes.orEmpty().filter { it.code <= BuildConfig.VERSION_CODE }.take(5)
    if (notes.isNotEmpty()) Card(title = "更新记录") { notes.forEach { Cell { NotesView(it) } } }
    val crash = remember { context.lastCrash() }
    if (crash != null) Card { Go("发送意外退出记录", { context.share(crash) }, Icons.Info, Tone.ROSE, about = "仅保存在本机，发送后便于维护者排查") }
    Card(title = "开源") {
        Go("鼠兜的源代码", { context.leaveFor("https://github.com/mousebaoyan/mousepocket") }, Icons.Code, about = "MIT 许可证", to = To.OUT)
        Go("鼠群的 GitHub 组织", { context.leaveFor("https://github.com/mousebaoyan") }, Icons.Pack, Tone.PLUM, about = "官网、鼠洞、鼠钟等项目", to = To.OUT)
    }
}

@Composable
fun UpdateCard(state: Update) {
    val pocket = LocalContext.current.pocket
    when (state) {
        is Update.None -> Unit
        is Update.Found -> Pill("下载 ${state.release.version}（${state.release.size / 1_000_000} MB）", { pocket.always.launch { pocket.updates.download(state.release) } }, Modifier.fillMaxWidth(), wide = true)
        is Update.Loading -> Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            Words("正在下载 ${state.release.version}", style = Type.small)
            LinearProgressIndicator({ state.share }, Modifier.fillMaxWidth(), colors.teal, colors.line)
        }
        is Update.Ready -> Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            state.release.notes.filter { it.code > BuildConfig.VERSION_CODE }.forEach { NotesView(it) }
            Pill("安装 ${state.release.version}", { pocket.always.launch { pocket.updates.install() } }, Modifier.fillMaxWidth(), wide = true)
        }
        is Update.Failed -> Pill("下载失败，点击重试", { pocket.always.launch { pocket.updates.download(state.release) } }, Modifier.fillMaxWidth(), wide = true)
    }
}

@Composable
fun NotesView(notes: Notes) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Words(notes.version, style = Type.section)
        for (change in notes.changes) Words("• $change", style = Type.small)
    }
}
