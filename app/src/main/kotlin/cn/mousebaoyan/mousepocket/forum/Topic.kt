package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadLine
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.combinedClickable

/** 一句话 as it reads in a list, where who said it would take the room of what was said. */
fun ThreadLine.words(): String = text.replace('\n', ' ')

/** Whoever began it; or its board, for someone signed out, who isn't told who did. */
@Composable
fun Starter(thread: Thread) {
    val author = thread.author
    if (author != null) return Avatar(author, 40.dp, seed = thread.id)
    val color = Color(thread.board.color.toColorInt())
    Box(Modifier.size(40.dp).background(color.copy(alpha = 0.16f), CircleShape), Alignment.Center) {
        Words(thread.board.name.take(1), style = Type.item, color = lerp(color, colors.ink, 0.3f), weight = FontWeight.SemiBold)
    }
}

/**
 * A thread in a list, like a chat in the list of chats: who began it, its title and when, then one line of
 * what was said and how much (docs/experience.md §4). Without a [lead] all of a list are the same person's.
 */
@Composable
fun TopicRow(thread: Thread, now: Long, seen: Map<Int, Int>, onOpen: () -> Unit, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, created: Boolean = false, pinned: Boolean = false, lead: Boolean = true) {
    val more = thread.unreadCount(seen)
    val fresh = thread.isFresh(seen)
    val read = thread.isRead(seen)
    val state = listOfNotNull(if (fresh) "未读" else null, if (more > 0) "$more 条新回复" else null, if (read) "已读" else null)
    Row(
        modifier.fillMaxWidth().cell().combinedClickable(onClick = onOpen, onLongClick = onHold, onLongClickLabel = "预览")
            .semantics { if (state.isNotEmpty()) contentDescription = state.joinToString("，") }.padding(horizontal = EDGE, vertical = 13.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        if (lead) Starter(thread)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // What hasn't been opened stands out by its weight, what has been read through steps back.
                Words(thread.title, Modifier.weight(1f).alignByBaseline(), Type.item, if (read) colors.soft else colors.ink, lines = 2, weight = if (fresh) FontWeight.SemiBold else if (read) FontWeight.Normal else null)
                Words(ago(thread.listed_at ?: if (created) thread.created_at else thread.last_post_at, now), Modifier.alignByBaseline(), Type.tiny, colors.soft)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val line = thread.line
                if (line == null) Words(notes(thread) ?: if (thread.reply_count == 0) "暂无回复" else thread.board.name, Modifier.weight(1f), Type.small, colors.soft, lines = 1)
                else Words(line.words(), Modifier.weight(1f), Type.small, colors.soft, lines = 1)
                if (pinned) Mark(Icons.Pin, 15.dp, colors.clay, "置顶")
                when {
                    more > 0 -> Words("+$more", Modifier.background(colors.tealWash, CircleShape).padding(horizontal = 8.dp, vertical = 1.dp), Type.tiny, colors.teal, weight = FontWeight.SemiBold)
                    thread.reply_count > 0 -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mark(Icons.Bubble, 13.dp, colors.soft.copy(alpha = 0.7f))
                        Words("${thread.reply_count}", style = Type.tiny, color = colors.soft)
                    }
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
    Row(Modifier.fillMaxWidth().cell().clickable(onClick = onOpen).heightIn(min = 52.dp).padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.width(40.dp), Alignment.Center) { Mark(Icons.Pin, 19.dp, colors.clay) }
        Words(thread.title, Modifier.weight(1f), Type.small, lines = 1, weight = FontWeight.Medium)
        Words("置顶", style = Type.tiny, color = colors.soft)
    }
}
