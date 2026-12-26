package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Fab
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.PickedAgain
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Round
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.SearchBar
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Within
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

/** 讨论 (docs/experience.md §4). */
@Composable
fun ForumPage() {
    val navigator = LocalNavigator.current
    var narrowed by rememberSaveable { mutableStateOf(Narrowed()) }
    val today = rememberToday()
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
                Round(Icons.Filter, "筛选", { picking = true }, on = narrowed != Narrowed())
            }
            Tabs(remember(boards) { listOf("全部") + boards.map { it.name } }, pager)
            AnimatedVisibility(narrowed != Narrowed()) { NarrowedTo(narrowed) { narrowed = it } }
            HorizontalPager(pager, Modifier.weight(1f), key = { boards.getOrNull(it - 1)?.slug.orEmpty() }) { page ->
                ThreadListBody(narrowed.of(ThreadQuery(board = boards.getOrNull(page - 1)?.slug), today), narrowed = narrowed != Narrowed(), created = narrowed.view == View.CREATED, again = page == pager.currentPage, below = 84.dp)
            }
        }
        Fab("提问", Icons.Edit, {
            val board = boards.getOrNull(pager.currentPage - 1)
            signIn.then { navigator.open(Screen.Write(tags = narrowed.tags, board = board?.slug, kind = board?.default_kind ?: "question")) }
        }, wordy, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }
    if (picking) NarrowSheet(ThreadQuery(board = boards.getOrNull(pager.currentPage - 1)?.slug), narrowed, { picking = false }, boards = false) { narrowed = it }
}

/** From a list, where nothing else shows that it was done. */
fun Pocket.bookmark(thread: Thread) {
    scope.launch { threads.bookmark(thread.id, true) }
    say("已收藏", "撤销") { scope.launch { threads.bookmark(thread.id, false) } }
}

/** One's own lists, a board or a tag opened by itself. */
@Composable
fun ThreadsPage(screen: Screen.Threads) {
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val boards by rememberKept(Keys.boards)
    val title = screen.board?.let { slug -> boards?.value?.find { it.slug == slug }?.name } ?: screen.title
    val list = remember(screen) { ThreadQuery(screen.view, screen.board, listOfNotNull(screen.tag)) }
    var narrowed by rememberSaveable { mutableStateOf(Narrowed()) }
    var picking by remember { mutableStateOf(false) }
    val query = narrowed.of(list, rememberToday())
    val further = rememberFurther(query)
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(title) {
            // Of the others the forum can't say what is found in them.
            val mine = screen.view.takeIf { it in SEARCHED }
            if (mine != null || screen.view == View.LATEST.key) Tap(Icons.Search, "搜索", {
                val within = Within((listOf(title) + narrowed.tags).joinToString("、"), view = mine, board = list.board ?: narrowed.board, tags = list.tags + narrowed.tags)
                signIn.then { navigator.open(Screen.Search(within = within)) }
            })
            Tap(Icons.Filter, "筛选", { picking = true }, color = if (narrowed == Narrowed()) colors.ink else colors.teal)
        }
        NarrowRow(query, narrowed, further) { narrowed = it }
        ThreadListBody(query, narrowed = narrowed != Narrowed(), created = narrowed.view == View.CREATED)
    }
    if (picking) NarrowSheet(list, narrowed, { picking = false }, further = further) { narrowed = it }
}

/** One's own lists that can be searched. */
private val SEARCHED = setOf("read", "posted", "bookmarked")

/** [again]: whether it is the one to go back to its top as 讨论 is picked once more; [below] is room for what lies over its end. */
@Composable
fun ThreadListBody(query: ThreadQuery, modifier: Modifier = Modifier, narrowed: Boolean = false, created: Boolean = false, again: Boolean = false, below: Dp? = null) {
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
                    if (items.isEmpty()) item { Blank(if (narrowed) "未找到符合条件的帖子" else "暂无帖子") }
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
