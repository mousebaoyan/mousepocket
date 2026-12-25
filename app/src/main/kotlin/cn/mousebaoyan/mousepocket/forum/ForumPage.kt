package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Between
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.Tag
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Fab
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Filters
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.PeriodChip
import cn.mousebaoyan.mousepocket.ui.PeriodChips
import cn.mousebaoyan.mousepocket.ui.PickedAgain
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Round
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.SearchBar
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
import cn.mousebaoyan.mousepocket.ui.Tabs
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
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.rememberToday
import cn.mousebaoyan.mousepocket.ui.screen
import cn.mousebaoyan.mousepocket.ui.slice
import cn.mousebaoyan.mousepocket.ui.top
import kotlin.math.abs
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
    val navigator = LocalNavigator.current
    var view by rememberSaveable { mutableStateOf(View.LATEST) }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var period by rememberSaveable { mutableStateOf(Period.ALL) }
    val today = rememberToday()
    val narrowed = view != View.LATEST || tag != null || !period.isAll
    var picking by remember { mutableStateOf(false) }
    val signIn = rememberSignIn()
    val boards = rememberKept(Keys.boards).value?.value.orEmpty().filter { it.can_read }
    // The first is all of them together.
    val pager = rememberPagerState { boards.size + 1 }
    // Its word goes as the list moves on, and is back on the way up.
    var wordy by remember { mutableStateOf(true) }
    val follow = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (abs(available.y) > 6) wordy = available.y > 0
                return Offset.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().background(colors.ground)) {
        Column(Modifier.nestedScroll(follow)) {
            SearchBar("搜索帖子、学校和群友", { navigator.open(Screen.Search()) }) {
                Round(Icons.Filter, "筛选", { picking = true }, on = narrowed)
            }
            Tabs(remember(boards) { listOf("全部") + boards.map { it.name } }, pager)
            // Each is let go of with a tap.
            AnimatedVisibility(narrowed) {
                Filters {
                    if (view != View.LATEST) Chip(view.label, true, { view = View.LATEST }, icon = Icons.Close)
                    if (!period.isAll) Chip(period.label(today.year), true, { period = Period.ALL }, icon = Icons.Close)
                    tag?.let { Chip("#$it", true, { tag = null }, icon = Icons.Close) }
                }
            }
            HorizontalPager(pager, Modifier.weight(1f), key = { boards.getOrNull(it - 1)?.slug.orEmpty() }) { page ->
                ThreadListBody(ThreadQuery(view.key, boards.getOrNull(page - 1)?.slug, tag, period.on(today)), created = view == View.CREATED, again = page == pager.currentPage, below = 84.dp)
            }
        }
        Fab("提问", Icons.Edit, {
            val board = boards.getOrNull(pager.currentPage - 1)
            signIn.then { navigator.open(Screen.Write(tags = listOfNotNull(tag), board = board?.slug, kind = board?.default_kind ?: "question")) }
        }, wordy, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }
    if (picking) {
        ViewSheet(view, tag, period, onClose = { picking = false }, onPeriod = { period = it; picking = false }) { newView, newTag ->
            if (newView.mine) signIn.then { view = newView; tag = newTag } else { view = newView; tag = newTag }
            picking = false
        }
    }
}

@Composable
private fun ViewSheet(view: View, tag: String?, period: Period, onClose: () -> Unit, onPeriod: (Period) -> Unit, onPick: (View, String?) -> Unit) {
    val pocket = LocalContext.current.pocket
    val tags by rememberKept(Keys.tags)
    val typed = rememberTextFieldState()
    val query = typed.text.toString().trim()
    Sheet(onClose, "筛选", full = true) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in View.entries) Chip(item.label, item == view, { onPick(item, tag) })
            }
            Heading("时间")
            PeriodChips(period, onPeriod)
            Heading("标签")
            Field(typed, "搜索标签：学校、方向、话题", Modifier.fillMaxWidth())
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
    var period by rememberSaveable { mutableStateOf(Period.ALL) }
    val today = rememberToday()
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(title)
        Filters { PeriodChip(period) { period = it } }
        ThreadListBody(ThreadQuery(screen.view, screen.board, screen.tag, period.on(today)))
    }
}

/** [again]: whether it is the one to go back to its top as 讨论 is picked once more; [below] is room for what lies over its end. */
@Composable
fun ThreadListBody(query: ThreadQuery, modifier: Modifier = Modifier, created: Boolean = false, again: Boolean = false, below: Dp? = null) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val list by rememberKept(Keys.threads(query))
    val seenKept by rememberKept(Keys.seen)
    val seen = seenKept?.value.orEmpty()
    val state = rememberListOf(query)
    val refresh = rememberRefresh(query) {
        pocket.threads.refresh(query, reading = state.firstVisibleItemIndex)
        if (!pocket.store.isFresh(Keys.boards, 3600)) pocket.threads.refreshBoards()
    }
    var preview by remember { mutableStateOf<Thread?>(null) }
    val now = rememberNow()

    PickedAgain(Tab.FORUM, state, refresh, again)
    // Over all boards at once, what is kept at the top takes a line, and only until it is read.
    val brief = query.view == "latest" && query.board == null
    val shown = remember(list, seen) { list?.value?.items?.filter { it.pinned == 0 || !brief || !it.isRead(seen) } }
    val listed by rememberUpdatedState(shown)
    // Those in sight are fetched ahead; the next page as the end comes near, or once there is a network for it again.
    val network by pocket.listener.network.collectAsStateWithLifecycle()
    LaunchedEffect(query, list?.value?.items?.size, network) {
        if (list == null) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } to state.isScrollInProgress }.distinctUntilChanged().collect { (visible, moving) ->
            val items = listed.orEmpty()
            if (visible.isEmpty()) return@collect
            // Under the first row, which is none of them.
            if (!moving) pocket.threads.prefetch(visible.mapNotNull { items.getOrNull(it - 1) })
            if (visible.last() > items.size - 8 && list?.value?.next != null) pocket.scope.launch { pocket.threads.more(query) }
        }
    }

    Column(modifier.fillMaxSize()) {
        TitlesOnly()
        Stale(refresh, list?.at)
        Pullable(refresh, Modifier.weight(1f)) {
            val items = shown
            if (items == null) {
                Unfetched(refresh)
            } else {
                LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = if (below != null) PaddingValues(top = 6.dp, bottom = below) else listPadding(top = 6.dp)) {
                    top()
                    if (items.isEmpty()) item { Blank(if (query.within == Between.ALL) "暂无帖子" else "所选时间内暂无帖子") }
                    itemsIndexed(items, key = { _, it -> it.id }, contentType = { _, it -> brief && it.pinned > 0 }) { i, thread ->
                        val open = { navigator.open(thread.screen()) }
                        Box(Modifier.animateItem().slice(i == 0, i == items.lastIndex)) {
                            if (brief && thread.pinned > 0) PinnedRow(thread, open)
                            // There is nothing to see ahead of what one can't open.
                            else TopicRow(thread, now, seen, open, onHold = { if (thread.author == null) open() else preview = thread }, created = created, pinned = query.board != null && thread.pinned > 0)
                        }
                    }
                }
            }
        }
    }
    preview?.let { ThreadPreview(it, onClose = { preview = null }) }
}

/** What someone signed out or frozen gets to see, and the way to the rest. */
@Composable
private fun TitlesOnly() {
    val signIn = rememberSignIn()
    val me by LocalContext.current.pocket.account.me.collectAsStateWithLifecycle()
    val frozen = me?.member_status == "frozen"
    if (signIn.signedIn && !frozen) return
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !frozen, onClickLabel = "登录") { signIn.then {} }.background(colors.bubble).padding(horizontal = EDGE, vertical = 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Words(if (frozen) "账号已冻结，仅可查看公告" else "访客仅可查看公告，登录后查看全部内容", Modifier.weight(1f), Type.small, colors.soft)
        if (!frozen) Words("登录", style = Type.small, color = colors.teal, weight = FontWeight.SemiBold)
    }
}
