package cn.mousebaoyan.mousepocket.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Entry
import cn.mousebaoyan.mousepocket.core.InboxFilter
import cn.mousebaoyan.mousepocket.core.Notification
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.quote
import cn.mousebaoyan.mousepocket.core.said
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.core.told
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Slidable
import cn.mousebaoyan.mousepocket.ui.Slide
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberListOf
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.screenFor
import cn.mousebaoyan.mousepocket.ui.top
import kotlinx.coroutines.launch

/** 消息: both sites' in one list, a thread's in one line (docs/experience.md §9). */
@Composable
fun InboxPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val now = rememberNow()
    val entries by pocket.messages.entries.collectAsStateWithLifecycle()
    val kept by rememberKept(Keys.notifications)
    val unread by pocket.messages.unread.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(InboxFilter.ALL) }
    val refresh = rememberRefresh(Unit) { together({ pocket.messages.refreshForum() }, { pocket.messages.refreshClock() }) }
    val list = rememberListOf(filter)
    val near by remember(list) { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > list.layoutInfo.totalItemsCount - 6 } }
    LaunchedEffect(near, entries.size) { if (near && kept != null) pocket.scope.launch { pocket.messages.more() } }
    Column(Modifier.fillMaxSize()) {
        TopBar("消息") { if (unread > 0) TextAction("全部标为已读", { pocket.scope.launch { pocket.messages.markAllRead() } }, Modifier.padding(horizontal = 12.dp)) }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = EDGE), Arrangement.spacedBy(8.dp)) {
            for (item in InboxFilter.entries) Chip(item.label, item == filter, { filter = item })
        }
        Rule(Modifier.padding(top = 4.dp))
        Stale(refresh, kept?.at, other = entries.isNotEmpty())
        Pullable(refresh, Modifier.weight(1f)) {
            val shown = entries.filter { it.fits(filter) }
            if (kept == null && entries.isEmpty()) return@Pullable Unfetched(refresh)
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                top()
                if (shown.isEmpty()) item { Blank("暂无消息。他人的回复和学院通知会显示在这里") }
                items(shown, key = { it.key }) { entry ->
                    fun read() = pocket.scope.launch { pocket.messages.markRead(entry) }
                    Slidable(null, if (entry.unread) Slide("标为已读", Icons.Eye) { read() } else null, Modifier.animateItem()) {
                        EntryRow(entry, now) {
                            read()
                            when (entry) {
                                is Entry.OfThread -> entry.items.first().screen(entry.floor)?.let(navigator::open)
                                is Entry.OfClock -> screenFor(BuildConfig.CLOCK + entry.message.link)?.let(navigator::open)
                            }
                        }
                    }
                    Rule(Modifier.padding(horizontal = EDGE))
                }
            }
        }
    }
}

private fun Notification.screen(floor: Int?): Screen? = when {
    thread != null -> Screen.Thread(thread!!.id, floor, title = thread!!.title)
    type == "badge" -> data["badge_id"]?.let { Screen.Web("${BuildConfig.FORUM}/badges/$it") }
    type == "sponsor" -> Screen.Web("${BuildConfig.FORUM}/sponsor")
    type == "level" -> Screen.Me
    else -> null
}

@Composable
private fun EntryRow(entry: Entry, now: Long, onOpen: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        if (entry.unread) Box(Modifier.offset(x = 6.dp, y = 22.dp).size(6.dp).background(colors.sun, CircleShape))
        Row(Modifier.padding(horizontal = EDGE, vertical = 11.dp), Arrangement.spacedBy(12.dp)) {
            when (entry) {
                is Entry.OfThread -> {
                    val first = entry.first
                    first.actor?.let { Avatar(it, 36.dp) } ?: Badge(Icons.Trophy)
                    Column(Modifier.weight(1f)) {
                        Top(first.said(), ago(entry.at, now), entry.unread)
                        if (first.quote().isNotEmpty()) Words(first.quote(), style = Type.small, lines = 2)
                        val more = entry.items.size - 1
                        val about = listOfNotNull(first.thread?.title?.ifEmpty { null }, "还有 $more 条".takeIf { more > 0 })
                        if (about.isNotEmpty()) Words(about.joinToString("，"), style = Type.tiny, color = colors.soft, lines = 1)
                    }
                }
                is Entry.OfClock -> {
                    Badge(if (entry.message.kind.startsWith("deadline")) Icons.Clock else Icons.Bell)
                    Column(Modifier.weight(1f)) {
                        val (first, then) = entry.message.told(entry.program, now)
                        Top(first, ago(entry.at, now), entry.unread)
                        if (then.isNotEmpty()) Words(then, style = Type.small, color = colors.soft, lines = 3)
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(icon: ImageVector) {
    Box(Modifier.size(36.dp).background(colors.clayWash, CircleShape), Alignment.Center) { Mark(icon, 19.dp, colors.clay) }
}

@Composable
private fun Top(text: String, time: String, unread: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Words(text, Modifier.weight(1f).alignByBaseline(), lines = 2, weight = if (unread) FontWeight.SemiBold else null)
        Words(time, Modifier.alignByBaseline(), Type.tiny, colors.soft)
    }
}
