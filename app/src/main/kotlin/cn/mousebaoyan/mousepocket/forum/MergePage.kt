package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.SimilarThread
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Foot
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.PickRow
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val TAGS = 5
private val LINKED = Regex("""/t/(\d+)|^(\d+)$""")

/** Puts a thread and another about the same thing into one: those that say much the same are offered first (docs/experience.md §5.7). */
@Composable
fun MergePage(screen: Screen.Merge) {
    val pocket = LocalContext.current.pocket
    val typed = rememberTextFieldState()
    var similar by remember { mutableStateOf(emptyList<Thread>()) }
    var pair by remember { mutableStateOf<Pair<ThreadDetail, ThreadDetail>?>(null) }
    fun pick(id: Int) = pocket.act {
        val (one, other) = listOf(screen.id, id).map { pocket.forum.get<ThreadDetail>("/threads/$it") }.sortedBy { it.created_at }
        pair = one to other
    }
    LaunchedEffect(Unit) {
        snapshotFlow { typed.text.trim().toString() }.collectLatest { words ->
            if (words.isNotEmpty()) delay(500)
            if (LINKED.containsMatchIn(words)) return@collectLatest
            try {
                similar = pocket.forum.get<Items<SimilarThread>>("/search/similar", "text" to words.ifEmpty { screen.title }).items.map { it.thread }.filter { it.id != screen.id }
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
        }
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("合并帖子")
        pair?.let { (older, newer) -> return@Column Joined(screen, older, newer) }
        Field(typed, "标题关键词，或帖子的链接", Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(bottom = 6.dp), back = colors.card)
        LazyColumn(contentPadding = listPadding()) {
            val linked = LINKED.find(typed.text.trim())?.groupValues?.drop(1)?.firstNotNullOfOrNull { it.toIntOrNull() }
            item("found") {
                Card(title = if (linked != null) "链接中的帖子" else "相近的帖子") {
                    if (linked != null) Item("编号 $linked 的帖子", onClick = { pick(linked) })
                    else for (thread in similar) Item(thread.title, onClick = { pick(thread.id) }, about = "${thread.board.name}，${thread.reply_count} 条回复，${moment(thread.created_at, now())}")
                }
            }
        }
    }
}

/** What of the two stays. */
@Composable
private fun Joined(screen: Screen.Merge, older: ThreadDetail, newer: ThreadDetail) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val both = listOf(older, newer)
    var stays by remember { mutableStateOf(older) }
    var title by remember { mutableStateOf(older.title) }
    var board by remember { mutableStateOf(older.board) }
    var kind by remember { mutableStateOf(older.kind) }
    val all = remember { (older.tags + newer.tags).distinct() }
    var tags by remember { mutableStateOf(all.take(TAGS)) }
    var sure by remember { mutableStateOf(false) }
    @Composable
    fun <T> Either(what: String, of: (ThreadDetail) -> T, picked: T, name: (T) -> String, onPick: (T) -> Unit) {
        if (of(older) != of(newer)) Card(title = what) { for (one in both.map(of)) PickRow(name(one), one == picked, { onPick(one) }) }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item("both") {
                Card(title = "保留的帖子") {
                    for (one in both) PickRow(one.title, one.id == stays.id, { stays = one; title = one.title; board = one.board; kind = one.kind }, "${one.author.display_name}，${one.reply_count} 条回复，${moment(one.created_at, now())}")
                }
                Either("标题", { it.title }, title, { it }) { title = it }
                Either("版块", { it.board }, board, { it.name }) { board = it }
                Either("类型", { it.kind }, kind, { WRITINGS.toMap()[it].orEmpty() }) { kind = it }
                if (all.isNotEmpty()) Card(title = "标签", note = "最多 $TAGS 个") {
                    Cell { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (tag in all) Chip(tag, tag in tags, { tags = if (tag in tags) tags - tag else (tags + tag).take(TAGS) }) } }
                }
                Words("两个帖子的楼层将按发布时间重新编号，合并后不能撤销", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), Type.small, colors.soft)
            }
        }
        Foot { Pill("合并", { sure = true }, Modifier.weight(1f), wide = true) }
    }
    if (sure) Ask("合并这两个帖子？", "合并", {
        sure = false
        pocket.act {
            val goes = both.first { it.id != stays.id }
            val place = pocket.threads.merge(goes.id, stays.id, title, board.slug, tags, kind)
            pocket.papers.move(goes.id, stays.id)
            // Of what waits in either the floors are others now.
            pocket.scope.launch { pocket.moderation.refresh() }
            // In place of this page, and of the one that is gone.
            for (left in listOf(screen, Screen.Thread(goes.id))) navigator.replace(left, Screen.Thread(place.thread_id, place.floor))
            pocket.say("帖子已合并")
        }
    }, { sure = false }, "「${both.first { it.id != stays.id }.title}」的楼层将并入保留的帖子", danger = true)
}
