package cn.mousebaoyan.mousepocket.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Entry
import cn.mousebaoyan.mousepocket.core.InboxFilter
import cn.mousebaoyan.mousepocket.core.Notification
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.of
import cn.mousebaoyan.mousepocket.core.quote
import cn.mousebaoyan.mousepocket.core.said
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.core.told
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Held
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.PeriodAction
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Slidable
import cn.mousebaoyan.mousepocket.ui.Slide
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberListOf
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.screenFor
import cn.mousebaoyan.mousepocket.ui.sliced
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
    var period by rememberSaveable { mutableStateOf(Period.ALL) }
    var opened by remember { mutableStateOf<Entry.OfDay?>(null) }
    val within = period.on(now.beijingDay())
    val refresh = rememberRefresh(Unit) { together({ pocket.messages.refreshForum() }, { pocket.messages.refreshClock() }) }
    val list = rememberListOf(filter, period)
    val near by remember(list) { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > list.layoutInfo.totalItemsCount - 6 } }
    // No further back than the period goes.
    val enough = kept?.value?.lastOrNull()?.let { it.created_at < (within.since ?: 0) } != false
    val network by pocket.listener.network.collectAsStateWithLifecycle()
    LaunchedEffect(near, kept?.value?.size, enough, network) { if (near && !enough) pocket.scope.launch { pocket.messages.more() } }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("消息") { if (unread > 0) TextAction("全部标为已读", { pocket.scope.launch { pocket.messages.markAllRead() } }, Modifier.padding(horizontal = 12.dp)) }
        Row(Modifier.fillMaxWidth().padding(end = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tabs(remember { InboxFilter.entries.map { it.label } }, filter.ordinal, { filter = InboxFilter.entries[it] }, Modifier.weight(1f))
            PeriodAction(period) { period = it }
        }
        Stale(refresh, kept?.at, other = entries.isNotEmpty())
        Pullable(refresh, Modifier.weight(1f)) {
            val shown = remember(entries, within, filter) { entries.of(within).filter { it.fits(filter) } }
            if (kept == null && entries.isEmpty()) return@Pullable Unfetched(refresh)
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = listPadding()) {
                top()
                item("held") { Held(setOf(Kind.REPLY), "有新消息时不会提醒") { Card { Cell { it() } } } }
                if (shown.isEmpty()) item { Blank(if (period.isAll) "暂无消息" else "所选时间内暂无消息") }
                sliced(shown, { it.key }) { entry ->
                    fun read() = pocket.scope.launch { pocket.messages.markRead(entry) }
                    Slidable(if (entry.unread) Slide("标为已读", Icons.Eye) { read() } else null, ground = colors.card) {
                        EntryRow(entry, now) {
                            read()
                            when (entry) {
                                is Entry.OfThread -> entry.items.first().screen(entry.floor)?.let(navigator::open)
                                is Entry.OfDay -> if (entry.type == "badge") navigator.open(Screen.Badges()) else opened = entry
                                is Entry.OfClock -> screenFor(BuildConfig.CLOCK + entry.message.link)?.let(navigator::open)
                            }
                        }
                    }
                }
            }
        }
    }
    opened?.let { DaySheet(it) { opened = null } }
}

/** Each of a day's likes or remarks, to go on to what it was left on. */
@Composable
private fun DaySheet(day: Entry.OfDay, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    Sheet(onClose, day.said(), lazy = true) {
        LazyColumn {
            items(day.items, { it.id }) { one ->
                Item(
                    one.quote().ifEmpty { "图片" }, onClick = { onClose(); one.screen(one.post?.floor)?.let(navigator::open) }, about = listOfNotNull(one.said(), one.thread?.title).joinToString("\n"),
                    lead = { one.actor?.let { Avatar(it, 40.dp) } }, aboutLines = 2,
                )
            }
        }
    }
}

private fun Notification.screen(floor: Int?): Screen? = when {
    thread != null -> Screen.Thread(thread!!.id, floor, title = thread!!.title)
    type == "badge" -> Screen.Badges(data["badge_id"]?.toIntOrNull())
    type == "level" -> Screen.Me
    else -> null
}

@Composable
private fun EntryRow(entry: Entry, now: Long, onOpen: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        if (entry.unread) Box(Modifier.offset(x = 5.dp, y = 28.dp).size(7.dp).background(colors.sun, CircleShape))
        Row(Modifier.padding(horizontal = EDGE, vertical = 13.dp), Arrangement.spacedBy(14.dp)) {
            when (entry) {
                is Entry.OfThread -> {
                    val first = entry.first
                    first.actor?.let { Avatar(it, 40.dp) } ?: Lead(if (first.type == "badge") Icons.Medal else Icons.Bell, Tone.SUN)
                    val more = entry.items.size - 1
                    val from = listOfNotNull(first.thread?.title?.ifEmpty { null }, "还有 $more 条".takeIf { more > 0 }).joinToString("，")
                    // One's own words are known already.
                    Told(first.said(), first.quote(), from, ago(entry.at, now), entry.unread, lines = if (first.type == "like") 1 else 2)
                }
                is Entry.OfDay -> {
                    if (entry.type == "badge") Lead(Icons.Medal, Tone.SUN) else Lead(if (entry.type == "like") Icons.Heart else Icons.Bubble, Tone.ROSE)
                    Told(entry.said(), entry.quote(), "", ago(entry.at, now), entry.unread, lines = 1)
                }
                is Entry.OfClock -> {
                    if (entry.message.kind.startsWith("deadline")) Lead(Icons.Clock, Tone.ROSE) else Lead(Icons.Cap)
                    val (first, then) = entry.message.told(entry.program, now)
                    Told(first, then, "", ago(entry.at, now), entry.unread)
                }
            }
        }
    }
}

/** What happened, what was said with it, and where. */
@Composable
private fun RowScope.Told(text: String, more: String, from: String, time: String, unread: Boolean, lines: Int = 2) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Words(text, Modifier.weight(1f).alignByBaseline(), Type.item, lines = 2, weight = if (unread) FontWeight.SemiBold else FontWeight.Normal)
            Words(time, Modifier.alignByBaseline(), Type.tiny, colors.soft)
        }
        if (more.isNotEmpty()) Words(more, style = Type.small, color = colors.soft, lines = lines)
        if (from.isNotEmpty()) Words(from, style = Type.tiny, color = colors.soft, lines = 1)
    }
}
