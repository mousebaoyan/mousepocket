package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadLine
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.flies

/** 一句话 as it reads: 阿岚：不卡，去年我们学校进了三个. */
@Composable
fun ThreadLine.words(): AnnotatedString = buildAnnotatedString {
    author?.let { withStyle(SpanStyle(colors.ink.copy(alpha = 0.8f), fontWeight = FontWeight.Medium)) { append(it.display_name + "：") } }
    append(text.replace('\n', ' '))
}

/**
 * A thread in a list, like a chat in the list of chats: its title and when, then one line of what was
 * said and how much (docs/experience.md §4).
 */
@Composable
fun TopicRow(thread: Thread, now: Long, seen: Map<Int, Int>, onOpen: () -> Unit, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, created: Boolean = false) {
    val more = thread.unreadCount(seen)
    val fresh = thread.isFresh(seen)
    val read = thread.isRead(seen)
    val state = listOfNotNull(if (fresh) "未读" else null, if (more > 0) "$more 条新回复" else null, if (read) "已读" else null)
    Box(
        modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onHold, onLongClickLabel = "预览")
            .semantics { if (state.isNotEmpty()) contentDescription = state.joinToString("，") },
    ) {
        if (fresh) Box(Modifier.offset(x = 6.dp, y = 21.dp).size(6.dp).background(colors.sun, CircleShape))
        Column(Modifier.padding(horizontal = EDGE, vertical = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Words(thread.title, Modifier.weight(1f).alignByBaseline().flies("title ${thread.id}", words = true), Type.item, if (read) colors.soft else colors.ink, lines = 2)
                Words(ago(if (created) thread.created_at else thread.last_post_at, now), Modifier.alignByBaseline(), Type.tiny, colors.soft)
            }
            Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val line = thread.line
                if (line == null) Words(notes(thread) ?: if (thread.reply_count == 0) "暂无回复" else thread.board.name, Modifier.weight(1f), Type.small, colors.soft, lines = 1)
                else Text(line.words(), Modifier.weight(1f), colors.soft, style = Type.small.copy(fontSize = 13.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                when {
                    more > 0 -> Words(
                        "+$more", Modifier.background(colors.tealWash, CircleShape).padding(horizontal = 7.dp), Type.tiny, colors.teal, weight = FontWeight.SemiBold,
                    )
                    thread.reply_count > 0 -> Words("${thread.reply_count}", style = Type.tiny, color = colors.soft)
                }
            }
        }
    }
}

/** What a thread is besides words, where there are none yet. */
private fun notes(thread: Thread): String? = when {
    thread.bounty_until != null -> "悬赏中"
    thread.kind == "poll" -> "投票"
    thread.kind == "lottery" -> "抽奖"
    else -> null
}

/** Kept at the top until read: one line. */
@Composable
fun PinnedRow(thread: Thread, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 10.dp),
        Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
    ) {
        Mark(Icons.Pin, 16.dp, colors.soft)
        Words(thread.title, style = Type.small.copy(fontSize = 14.sp), color = colors.soft, lines = 1)
    }
}
