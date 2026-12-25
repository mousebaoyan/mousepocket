package cn.mousebaoyan.mousepocket.schools

import android.text.format.Formatter
import android.webkit.MimeTypeMap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Attachment
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Snapshot
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.parseBody
import cn.mousebaoyan.mousepocket.forum.body
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.leaveFor
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.web.download
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A notice as 鼠钟 found it, there even when the college has taken it down. */
@Composable
fun SnapshotPage(id: Int) {
    val context = LocalContext.current
    val pocket = context.pocket
    val signIn = rememberSignIn()
    val now = rememberNow()
    var snapshot by remember { mutableStateOf<Snapshot?>(null) }
    val refresh = rememberRefresh(id) { snapshot = pocket.schools.snapshot(id) }
    val blocks by produceState<List<Block>>(emptyList(), snapshot) { value = snapshot?.let { withContext(Dispatchers.Default) { parseBody(it.html, it.notice.url) } }.orEmpty() }
    Column(Modifier.fillMaxSize()) {
        TopBar("通知快照") { snapshot?.let { Tap(Icons.Out, "查看原文", { context.leaveFor(it.notice.url) }) } }
        val shown = snapshot
        if (!signIn.signedIn) return@Column Blank("登录后可查看快照", action = "登录", onAction = { signIn.then {} })
        if (shown == null) return@Column Unfetched(refresh)
        SelectionContainer(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding(EDGE, bottom = 28.dp)) {
                item("head") {
                    Words(shown.notice.title, style = Type.title)
                    Words("保存于 ${moment(shown.fetched_at, now)}。以学院官网发布的原文为准", Modifier.padding(top = 6.dp), Type.small, colors.soft)
                }
                body(blocks)
                val files = shown.attachments.filter { it.size != null }
                if (files.isNotEmpty()) item("files") {
                    Heading("附件")
                    for (file in files) AttachmentRow(shown.id, file, Modifier.clip(RoundedCornerShape(12.dp)))
                }
            }
        }
    }
}

/** One of a notice's files, kept by 鼠钟. */
@Composable
fun AttachmentRow(snapshot: Int, file: Attachment, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val signIn = rememberSignIn()
    Row(
        modifier.fillMaxWidth().cell().clickable(onClickLabel = "下载") { signIn.then { context.download("${BuildConfig.CLOCK}/api/v1/snapshots/$snapshot/attachments/${file.position}", file.file) } }.heightIn(min = 56.dp).padding(horizontal = if (modifier == Modifier) EDGE else 0.dp, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Lead(Icons.Download, Tone.SKY, 36.dp)
        Words(file.file, Modifier.weight(1f), Type.small, lines = 2)
        Words(Formatter.formatShortFileSize(context, file.size!!), style = Type.tiny, color = colors.soft)
    }
}

/** Its name with the ending its kind has, by which a phone knows what opens it; none has one where the notice's site didn't say what it is. */
val Attachment.file: String
    get() = if (name.substringAfterLast('.', "").length in 2..5) name else MimeTypeMap.getSingleton().getExtensionFromMimeType(content_type)?.let { "$name.$it" } ?: name
