package cn.mousebaoyan.mousepocket.forum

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Tag
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.SearchDoor
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Slidable
import cn.mousebaoyan.mousepocket.ui.Slide
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.flies
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberListOf
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.top
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** What to look at; those marked so are one's own. */
enum class View(val key: String, val label: String, val mine: Boolean = false) {
    LATEST("latest", "最新"),
    HOT("hot", "热门"),
    CREATED("created", "最新发布"),
    UNREAD("unread", "未读", mine = true),
    UNSOLVED("unsolved", "待解答"),
    UNANSWERED("unanswered", "暂无回复"),
    UNVOTED("unvoted", "待投票", mine = true),
}

/** 讨论 (docs/experience.md §4). */
@Composable
fun ForumPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    var board by rememberSaveable { mutableStateOf<String?>(null) }
    var view by rememberSaveable { mutableStateOf(View.LATEST) }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val signedIn = rememberSignIn()
    val boards by rememberKept(Keys.boards)

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchDoor("搜索帖子、学校和项目", { navigator.open(Screen.Search()) }, Modifier.weight(1f).flies("search", words = true))
            Pill("提问", {
                val kind = boards?.value?.find { it.slug == board }?.default_kind ?: "question"
                signedIn.then { navigator.open(Screen.Write(tags = listOfNotNull(tag), board = board, kind = kind)) }
            }, Modifier.padding(start = 8.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val paper = colors.paper
            LazyRow(
                Modifier.weight(1f).drawWithContent {
                    drawContent()
                    // What goes on to the right fades rather than being cut through.
                    val fade = 28.dp.toPx()
                    drawRect(Brush.horizontalGradient(listOf(paper.copy(alpha = 0f), paper), size.width - fade, size.width), Offset(size.width - fade, 0f), Size(fade, size.height))
                },
                contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item { BoardTab("全部", board == null) { board = null } }
                items(boards?.value.orEmpty().filter { it.can_read }, key = { it.slug }) { item ->
                    BoardTab(item.name, board == item.slug) { board = item.slug }
                }
            }
            Row(
                Modifier.clickable(role = Role.DropdownList) { picking = true }.heightIn(min = 48.dp).padding(start = 10.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Words(tag ?: view.label, style = Type.small, lines = 1, modifier = Modifier.padding(end = 2.dp))
                Mark(Icons.Down, 17.dp)
            }
        }
        Rule()
        ThreadListBody(ThreadQuery(view.key, board, tag), created = view == View.CREATED)
    }
    if (picking) {
        ViewSheet(view, tag, onClose = { picking = false }) { newView, newTag ->
            if (newView.mine) signedIn.then { view = newView; tag = newTag } else { view = newView; tag = newTag }
            picking = false
        }
    }
}

/** The one picked stands before half a sun, as in the app's mark. */
@Composable
fun BoardTab(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clickable(null, null, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).semantics { selected = on },
        Alignment.Center,
    ) {
        if (on) Box(Modifier.align(Alignment.BottomCenter).size(18.dp, 9.dp).background(colors.apricot, RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp)))
        Words(text, style = Type.small.copy(fontSize = Type.section.fontSize), color = if (on) colors.ink else colors.soft, weight = if (on) FontWeight.SemiBold else null, lines = 1)
    }
}

@Composable
private fun ViewSheet(view: View, tag: String?, onClose: () -> Unit, onPick: (View, String?) -> Unit) {
    val pocket = LocalContext.current.pocket
    val tags by rememberKept(Keys.tags)
    val typed = rememberTextFieldState()
    val query = typed.text.toString().trim()
    Sheet(onClose, full = true) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in View.entries) Chip(item.label, item == view, { onPick(item, tag) })
            }
            Field(typed, "搜索标签：学校、方向、话题", Modifier.fillMaxWidth().padding(top = 12.dp))
            for ((kind, label) in listOf("topic" to "话题", "school" to "院校", "major" to "方向")) {
                val found = tags?.value.orEmpty().filter { it.kind == kind && it.name.contains(query, ignoreCase = true) }
                if (found.isEmpty()) continue
                Heading(label)
                TagFlow(found.take(if (query.isBlank()) 18 else 40), tag) { onPick(view, if (it == tag) null else it) }
            }
        }
    }
}

@Composable
fun TagFlow(tags: List<Tag>, picked: String?, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // One picked and further down than those listed is still there to be let go.
        val shown = if (picked != null && tags.none { it.name == picked }) tags else tags.sortedByDescending { it.name == picked }
        for (tag in shown) Chip(tag.name, tag.name == picked, { onPick(tag.name) })
    }
}

/** From a list, where nothing else shows that it was done. */
fun Pocket.bookmark(thread: Thread) {
    scope.launch { threads.bookmark(thread.id, true) }
    say("已收藏", "撤销") { scope.launch { threads.bookmark(thread.id, false) } }
}

/** One's own lists, a board or a tag opened by itself. */
@Composable
fun ThreadsPage(screen: Screen.Threads) {
    val pocket = LocalContext.current.pocket
    val boards by rememberKept(Keys.boards)
    val title = screen.board?.let { slug -> boards?.value?.find { it.slug == slug }?.name } ?: screen.title
    Column(Modifier.fillMaxSize()) {
        TopBar(title)
        ThreadListBody(ThreadQuery(screen.view, screen.board, screen.tag))
    }
}

@Composable
fun ThreadListBody(query: ThreadQuery, modifier: Modifier = Modifier, created: Boolean = false) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signedIn = rememberSignIn()
    val list by rememberKept(Keys.threads(query))
    val seenKept by rememberKept(Keys.seen)
    val seen = seenKept?.value.orEmpty()
    val state = rememberListOf(query)
    val refresh = rememberRefresh(query) {
        pocket.threads.refresh(query, reading = state.firstVisibleItemIndex)
        if ((pocket.store.get(Keys.boards)?.at ?: 0) < now() - 3600) pocket.threads.refreshBoards()
    }
    var preview by remember { mutableStateOf<Thread?>(null) }
    val now = rememberNow()

    LaunchedEffect(navigator.again) {
        if (navigator.again == 0) return@LaunchedEffect
        if (state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0) state.animateScrollToItem(0) else refresh.go()
    }
    // Those in sight are fetched ahead; the next page as the end comes near.
    LaunchedEffect(query, list?.value?.items?.size) {
        val items = list?.value?.items ?: return@LaunchedEffect
        snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } to state.isScrollInProgress }.distinctUntilChanged().collect { (visible, moving) ->
            if (visible.isEmpty()) return@collect
            // Under the first row, which is none of them.
            if (!moving) pocket.threads.prefetch(visible.mapNotNull { items.getOrNull(it - 1) })
            if (visible.last() > items.size - 8 && list?.value?.next != null) pocket.scope.launch { pocket.threads.more(query) }
        }
    }

    Column(modifier.fillMaxSize()) {
        Stale(refresh, list?.at)
        Pullable(refresh, Modifier.weight(1f)) {
            val items = list?.value?.items
            if (items == null) {
                Unfetched(refresh)
            } else {
                LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    top()
                    if (items.isEmpty()) item { Blank("暂无帖子") }
                    items(items, key = { it.id }, contentType = { it.pinned > 0 }) { thread ->
                        val open = { navigator.open(Screen.Thread(thread.id, title = thread.title)) }
                        Column(Modifier.animateItem()) {
                            if (thread.pinned > 0 && query.view == "latest") {
                                if (!thread.isRead(seen)) {
                                    PinnedRow(thread, open)
                                    Rule(Modifier.padding(horizontal = EDGE))
                                }
                                return@Column
                            }
                            Slidable(
                                toRight = Slide("收藏", Icons.Star) { signedIn.then { pocket.bookmark(thread) } },
                                toLeft = if (thread.last_read_floor == null) null
                                else if (thread.isRead(seen)) Slide("标为未读", Icons.EyeOff) { pocket.scope.launch { pocket.threads.markSeen(thread, false) } }
                                else Slide("标为已读", Icons.Eye) {
                                    pocket.scope.launch { pocket.threads.markSeen(thread, true) }
                                    pocket.say("已标为已读", "撤销") { pocket.scope.launch { pocket.threads.markSeen(thread, false) } }
                                },
                            ) { TopicRow(thread, now, seen, open, onHold = { preview = thread }, created = created) }
                            Rule(Modifier.padding(horizontal = EDGE))
                        }
                    }
                }
            }
        }
    }
    preview?.let { ThreadPreview(it, onClose = { preview = null }) }
}
