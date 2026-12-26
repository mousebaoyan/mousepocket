package cn.mousebaoyan.mousepocket.ui

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import cn.mousebaoyan.mousepocket.MainActivity
import cn.mousebaoyan.mousepocket.R
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.AT_ONCE
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.schools.ProgramRow
import java.io.IOException

private const val SEARCH = "cn.mousebaoyan.mousepocket.SEARCH"
private const val ASK = "cn.mousebaoyan.mousepocket.ASK"
private const val PLAN = "cn.mousebaoyan.mousepocket.PLAN"

/** Held down, the icon offers these. */
fun Context.offerShortcuts() {
    fun shortcut(id: String, label: String, action: String) = ShortcutInfoCompat.Builder(this, id).setShortLabel(label)
        .setIcon(IconCompat.createWithResource(this, R.mipmap.icon)).setIntent(Intent(action, null, this, MainActivity::class.java)).build()
    ShortcutManagerCompat.setDynamicShortcuts(this, listOf(shortcut("plan", "我的计划", PLAN), shortcut("ask", "提问", ASK), shortcut("search", "搜索", SEARCH)))
}

/** An intent of the app's own notifications says so. */
const val NOTIFIED = "notified"

/** How someone came to the app, but for its icon. */
val Intent.origin: String? get() = when (action) {
    Intent.ACTION_VIEW -> if (hasExtra(NOTIFIED)) "notification" else if (hasCategory(Intent.CATEGORY_BROWSABLE)) "link" else null
    SEARCH, ASK, PLAN -> "shortcut"
    Intent.ACTION_PROCESS_TEXT -> "selection"
    Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> "share"
    else -> null
}

/** What opened the app: a link, a shortcut, or something shared, which [onShared] asks about. */
fun Navigator.receive(intent: Intent, signIn: SignIn, onShared: (String) -> Unit) {
    when (intent.action) {
        Intent.ACTION_VIEW -> intent.dataString?.let(::screenFor)?.let(::arrive)
        SEARCH -> arrive(Screen.Search())
        ASK -> signIn.then { arrive(Screen.Write()) }
        PLAN -> arrive(Screen.Schools)
        Intent.ACTION_PROCESS_TEXT -> arrive(Screen.Search(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.trim()?.take(40)?.toString().orEmpty()))
        Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
            // Only what another app offers: a path could be to one of this app's own files.
            val images = (IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)))
                .filter { it.scheme == ContentResolver.SCHEME_CONTENT }
            // No more than a post may have: it goes along with the pages, which the phone keeps only so much of.
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim().take(30_000)
            if (images.isNotEmpty()) signIn.then { arrive(Screen.Write(images = images.take(AT_ONCE).map(Uri::toString), body = text)) }
            else if (text.isNotEmpty()) {
                val own = LINK.find(text)?.value?.let(::screenFor)
                if (own != null) arrive(own) else onShared(text)
            }
        }
    }
}

private val LINK = Regex("https?://[^\\s\"'<>，。）]+")

/** Something from another app: a college's notice goes to its programs, words to searching or asking. */
@Composable
fun Shared(text: String, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val url = remember(text) { LINK.find(text)?.value }
    var programs by remember { mutableStateOf<List<Program>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        try {
            programs = pocket.schools.byNotice(url)
        } catch (_: IOException) {
            failed = true
        } catch (_: ApiException) {
            failed = true
        }
        val only = programs?.singleOrNull() ?: return@LaunchedEffect
        onClose()
        navigator.arrive(Screen.Program(only.id))
    }
    val words = text.replace(LINK, "").trim()
    Sheet(onClose, "选择操作") {
        Words(text, Modifier.padding(horizontal = 22.dp), Type.small, colors.soft, lines = 3)
        val found = programs
        when {
            url == null -> Unit
            found == null && !failed -> Words("正在查询鼠钟是否已收录这条通知", Modifier.padding(22.dp), Type.small)
            !found.isNullOrEmpty() -> for (program in found) ProgramRow(program, now(), null) { onClose(); navigator.arrive(Screen.Program(program.id)) }
            else -> {
                Words(if (failed) "暂时无法查询这条通知" else "鼠钟暂未收录这条通知", Modifier.padding(horizontal = 22.dp, vertical = 8.dp), Type.small)
                if (!failed) SheetItem("求收录", { onClose(); navigator.arrive(Screen.Requests(site = url)) }, Icons.Plus, note = "申请收录该学院的通知")
            }
        }
        if (words.length > 1) SheetItem("搜索", { onClose(); navigator.arrive(Screen.Search(words.take(40))) }, Icons.Search)
        SheetItem("发帖提问", { onClose(); signIn.then { navigator.arrive(Screen.Write(title = words.take(80), body = url.orEmpty())) } }, Icons.Bubble)
    }
}
