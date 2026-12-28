package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.About
import cn.mousebaoyan.mousepocket.core.Fan
import cn.mousebaoyan.mousepocket.core.LikedPost
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.REACTIONS
import cn.mousebaoyan.mousepocket.core.Relation
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadRef
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.UserPost
import cn.mousebaoyan.mousepocket.core.UserStats
import cn.mousebaoyan.mousepocket.core.WonBadge
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.isStaff
import cn.mousebaoyan.mousepocket.core.runsOf
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.BodyView
import cn.mousebaoyan.mousepocket.forum.TopicRow
import cn.mousebaoyan.mousepocket.forum.bodyOf
import cn.mousebaoyan.mousepocket.manage.PersonSheet
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Filters
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Loading
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pages
import cn.mousebaoyan.mousepocket.ui.PeriodChip
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Unfold
import cn.mousebaoyan.mousepocket.ui.Within
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.paged
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberPages
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.said
import cn.mousebaoyan.mousepocket.ui.screen
import cn.mousebaoyan.mousepocket.ui.slice
import cn.mousebaoyan.mousepocket.ui.tail
import cn.mousebaoyan.mousepocket.ui.top
import cn.mousebaoyan.mousepocket.ui.upTo
import kotlinx.coroutines.launch

/** What there is of someone, a part at a time. */
enum class Part(val label: String) { ABOUT("概览"), THREADS("帖子"), REPLIES("回复"), SOLVED("被采纳"), BADGES("徽章"), LIKES("赞过") }

/** Where in the list the names of the parts are. */
private const val PARTS = 2

/** Someone else's page, or one's own as others see it (docs/experience.md §10.2). */
@Composable
fun UserPage(id: Int, first: Part) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val now = rememberNow()
    val today = now.beijingDay()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val kept by rememberKept(Keys.user(id))
    val about by rememberKept(Keys.about(id))
    var part by rememberSaveable { mutableStateOf(first) }
    var period by rememberSaveable { mutableStateOf(Period.ALL) }
    var badge by remember { mutableStateOf<WonBadge?>(null) }
    var managing by remember { mutableStateOf(false) }
    val refresh = rememberRefresh(id) { together({ pocket.people.open(id) }, { pocket.people.look(id) }) }
    val user = kept?.value
    val self = me?.id == id
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val headGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val within = period.on(today)
    val span = arrayOf<Pair<String, Any?>>("since" to within.since, "until" to within.until)
    val threads = if (part != Part.THREADS) null else rememberPages("threads $id $within", { it.id }) { pocket.forum.get<Page<Thread>>("/users/$id/threads", *span, "cursor" to it) }
    val replies = if (part != Part.REPLIES) null else rememberPages("posts $id $within", { it.id }) { pocket.forum.get<Page<UserPost>>("/users/$id/posts", *span, "cursor" to it) }
    val solved = if (part != Part.SOLVED) null else rememberPages("solved $id $within", { it.id }) { pocket.forum.get<Page<UserPost>>("/users/$id/posts", "solved" to true, *span, "cursor" to it) }
    val likes = if (part != Part.LIKES) null else rememberPages("likes $id $within", { it.id }) { pocket.forum.get<Page<LikedPost>>("/users/$id/likes", *span, "cursor" to it) }
    fun open(thread: ThreadRef, floor: Int? = null) = navigator.open(Screen.Thread(thread.id, floor, title = thread.title))
    fun show(new: Part) {
        part = new
        period = Period.ALL
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(user?.display_name.orEmpty(), titleShown = headGone) {
            if (user != null && me?.isStaff == true && !self && user.role !in setOf("bot", "owner")) Tap(Icons.Shield, "管理成员", { managing = true })
            if (user != null) Tap(Icons.Search, if (self) "搜索我的帖子" else "搜索 TA 的帖子", { navigator.open(Screen.Search(within = Within("${user.display_name} 的帖子", by = id))) })
        }
        Stale(refresh, kept?.at)
        if (user == null) return@Column Unfetched(refresh)
        LazyColumn(Modifier.weight(1f), list, contentPadding = listPadding()) {
            item("card") {
                Portrait(user, user.display_name, user.avatar_url, user.id, standingOf(user.level, user.role, user.title), Modifier.padding(horizontal = SIDE).clip(CARD).background(colors.card), onFigure = {
                    if (it == null) navigator.openFigure(id, null) else {
                        show(it)
                        // With the names of the parts at the top, there is room for what they asked for.
                        scope.launch { list.animateScrollToItem(PARTS) }
                    }
                })
            }
            item("acts") {
                Row(Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                    if (self) Pill("编辑资料", { navigator.open(Screen.Settings("profile")) }, Modifier.weight(1f), Look.QUIET, Icons.Edit, wide = true)
                    else {
                        FollowButton(user, Modifier.weight(1f), wide = true, onCard = false)
                        val on = user.endorsed == true
                        Pill(if (on) "已认可" else "认可", { signIn.then { pocket.scope.launch { pocket.people.endorse(user, !on) } } }, Modifier.weight(1f), Look.QUIET, Icons.Check.takeIf { on }, wide = true)
                    }
                }
            }
            stickyHeader("parts") {
                val parts = Part.entries.filter { (it != Part.SOLVED || user.stats.solved > 0) && (it != Part.LIKES || self || user.relations_public) }
                Tabs(parts.map { it.label }, parts.indexOf(part), {
                    show(parts[it])
                    // From down in one part another begins at its top, under these names.
                    if (list.firstVisibleItemIndex > PARTS) list.requestScrollToItem(PARTS)
                }, Modifier.fillMaxWidth().background(colors.ground).padding(top = 4.dp, bottom = 6.dp))
            }
            if (part in setOf(Part.THREADS, Part.REPLIES, Part.SOLVED, Part.LIKES)) item("period") { Filters { PeriodChip(period) { period = it } } }
            val none = if (period.isAll) "暂无内容" else "所选时间内暂无内容"
            when (part) {
                Part.ABOUT -> {
                    about?.value?.let { overview(user, it, self, now, { part = Part.BADGES }) }
                    if (about == null) item("about") { if (refresh.busy) Loading(rows = 4) }
                }
                Part.THREADS -> threads?.let { paged(it, none) { thread -> TopicRow(thread, now, emptyMap(), { navigator.open(thread.screen()) }, created = true, lead = false) } }
                Part.REPLIES -> replies?.let { replies(it, none, now) { post -> open(post.thread, post.floor) } }
                Part.SOLVED -> solved?.let { replies(it, none, now) { post -> open(post.thread, post.floor) } }
                Part.LIKES -> likes?.let {
                    paged(it, none) { post -> Said(post.excerpt, "${REACTIONS[post.emoji].orEmpty()} ${post.thread.title}", ago(post.liked_at, now)) { open(post.thread, post.floor) } }
                }
                Part.BADGES -> item("badges") {
                    val won = about?.value?.badges.orEmpty()
                    if (won.isEmpty()) Blank("暂未获得徽章", mouse = false)
                    else FlowRow(Modifier.fillMaxWidth().padding(horizontal = SIDE), maxItemsInEachRow = 4) {
                        for (one in won) Box(Modifier.weight(1f)) { BadgeCell(one.name, one.tier, if (one.count > 1) "×${one.count}" else one.granted_at.beijingDay().text(today.year), won = true, secret = false) { badge = one } }
                        // The last row keeps its columns.
                        repeat((4 - won.size % 4) % 4) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    if (managing && user != null) me?.let { PersonSheet(user, about?.value?.showcase?.showcase_html, it) { managing = false } }
    badge?.let { BadgeSheet(it.name, it.tier, it.description, it.count, "${it.granted_at.beijingDay().text(today.year)}获得", onClose = { badge = null }) }
}

/** Replies that follow each other in one thread go under its title together, with what is past the first few for the asking. */
private fun LazyListScope.replies(pages: Pages<UserPost>, none: String, now: Long, onOpen: (UserPost) -> Unit) {
    val runs = runsOf(pages.items.orEmpty())
    itemsIndexed(runs, { _, run -> run.first().id }) { i, run ->
        if (i >= runs.size - 4) LaunchedEffect(pages.items?.size) { pages.more() }
        var all by rememberSaveable { mutableStateOf(false) }
        Column(Modifier.slice(i == 0, i == runs.lastIndex).padding(vertical = 7.dp)) {
            Words(run.first().thread.title, Modifier.padding(horizontal = EDGE).padding(top = 5.dp, bottom = 2.dp), Type.item, lines = 1)
            val some = if (all) run else run.upTo(FEW)
            for (post in some) Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(post) }.padding(horizontal = EDGE, vertical = 5.dp), Arrangement.spacedBy(12.dp)) {
                Words(post.excerpt.ifEmpty { "图片" }, Modifier.weight(1f).alignByBaseline(), Type.small, lines = 2)
                Words(ago(post.created_at, now), Modifier.alignByBaseline(), Type.tiny, colors.soft)
            }
            if (some.size < run.size) TextAction("展开其余 ${run.size - some.size} 条", { all = true }, Modifier.padding(horizontal = EDGE))
        }
    }
    tail(pages, none)
}

/** How many replies in one thread are listed before the rest is asked for. */
private const val FEW = 3

/** A floor in a list of what someone wrote or liked. */
@Composable
private fun Said(excerpt: String, about: String, time: String, onOpen: () -> Unit) =
    Column(Modifier.fillMaxWidth().cell().clickable(role = Role.Button, onClick = onOpen).padding(horizontal = EDGE, vertical = 12.dp), Arrangement.spacedBy(3.dp)) {
        Words(excerpt.ifEmpty { "图片" }, style = Type.small, lines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Words(about, Modifier.weight(1f), Type.tiny, colors.soft, lines = 1)
            Words(time, style = Type.tiny, color = colors.soft)
        }
    }

/** Who they are at a glance: what they put forward, what others liked, how they take part, and whom they know. */
private fun LazyListScope.overview(user: User, about: About, self: Boolean, now: Long, onBadges: () -> Unit) {
    val (showcase, digest, badges) = about
    val whose = if (self) "我" else "TA"
    showcase.showcase_html?.let { html -> item("showcase") { Card(title = "展柜") { Long(html) } } }
    if (showcase.pins.isNotEmpty()) item("pins") {
        val navigator = LocalNavigator.current
        Card(title = "代表作") {
            for (pin in showcase.pins) Item(pin.title, onClick = { navigator.open(Screen.Thread(pin.id, title = pin.title)) }, about = listOfNotNull(pin.board.name, "${pin.reply_count} 条回复", "${pin.like_count} 个赞".takeIf { pin.like_count > 0 }).joinToString("，"))
        }
    }
    if (digest.top_posts.isNotEmpty()) item("top") {
        val navigator = LocalNavigator.current
        Card(title = "获赞最多") {
            for (post in digest.top_posts.take(3)) Said(post.excerpt, post.thread.title, "${post.like_count} 个赞") { navigator.open(Screen.Thread(post.thread.id, post.floor, title = post.thread.title)) }
        }
    }
    if (badges.isNotEmpty()) item("won") {
        Card(title = "徽章", action = "全部 ${badges.size} 枚", onAction = onBadges) {
            // The rarest first.
            val best = badges.sortedBy { listOf("gold", "silver", "bronze").indexOf(it.tier) }.take(7)
            Row(Modifier.fillMaxWidth().cell().clickable(role = Role.Button, onClickLabel = "查看全部徽章", onClick = onBadges).padding(horizontal = EDGE, vertical = 14.dp).said(best.joinToString("、") { it.name }), Arrangement.SpaceBetween) {
                for (one in best) Medal(one.tier, 36.dp)
                repeat(7 - best.size) { Spacer(Modifier.size(36.dp)) }
            }
        }
    }
    item("numbers") {
        val stats = user.stats
        val tenths = stats.read_seconds / 360
        val read = if (tenths < 10) "${stats.read_seconds / 60} 分钟" else (if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10f}") + " 小时"
        Card(title = "活跃情况") {
            Column(Modifier.cell().padding(vertical = 14.dp), Arrangement.spacedBy(14.dp)) {
                for (row in listOf(
                    listOf("访问天数" to "${stats.days_visited}", "阅读时间" to read, "读过的帖子" to "${stats.threads_read}"),
                    listOf("读过的楼层" to "${stats.posts_read}", "被阅读次数" to "${stats.reads}", "帮助的人数" to "${stats.people_reached}"),
                )) Row { for ((label, value) in row) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Words(value, style = Type.title.copy(fontFeatureSettings = "tnum"))
                    Words(label, style = Type.tiny, color = colors.soft)
                } }
            }
        }
    }
    val fans = listOf("最常赞${whose}的人" to digest.likers.orEmpty(), "${whose}最常赞的人" to digest.liked.orEmpty()).filter { it.second.isNotEmpty() }
    if (fans.isNotEmpty()) item("fans") { Card(title = "互动") { for ((label, some) in fans) Fans(label, some) } }
    if (self || user.relations_public) item("relations") {
        val navigator = LocalNavigator.current
        Card(title = "关注和认可") {
            for (circle in Circle.entries) circle.count(user.stats)?.let { count -> Go(circle.of(self), { navigator.open(Screen.Relations(user.id, circle)) }, note = "$count") }
        }
    }
    val group = listOfNotNull(
        user.card?.takeIf { it.isNotBlank() && it != user.display_name }?.let { "群名片" to it }, user.joined_at?.let { "入群时间" to it.beijingDay().text(now.beijingDay().year) }, user.last_sent_at?.let { "最近发言" to ago(it, now) },
    )
    if (group.isNotEmpty()) item("group") { Card(title = "群内信息") { for ((label, value) in group) Item(label) { Words(value, Modifier.widthIn(max = 220.dp), Type.small, colors.soft, lines = 1) } } }
}

/** What someone wrote of themselves may go on for long: the beginning of it until all is asked for. */
@Composable
private fun Long(html: String) {
    val blocks = remember(html) { bodyOf(html) }
    var all by rememberSaveable { mutableStateOf(false) }
    var high by remember { mutableIntStateOf(0) }
    val most = 260.dp
    val more = high > with(LocalDensity.current) { most.roundToPx() }
    Column(Modifier.cell()) {
        Box(Modifier.fillMaxWidth().then(if (all) Modifier else Modifier.heightIn(max = most)).clipToBounds()) {
            BodyView(blocks, Modifier.wrapContentHeight(Alignment.Top, unbounded = true).onSizeChanged { high = it.height }.padding(horizontal = EDGE, vertical = 14.dp))
        }
        if (more) Unfold(if (all) "收起" else "展开全文", all, { all = !all })
    }
}

/** The people someone has the most to do with, each with how often. */
@Composable
private fun Fans(label: String, fans: List<Fan>) {
    val navigator = LocalNavigator.current
    Column(Modifier.cell().padding(top = 12.dp, bottom = 6.dp)) {
        Words(label, Modifier.padding(horizontal = EDGE), Type.small, colors.soft)
        LazyRow(contentPadding = PaddingValues(horizontal = EDGE - 6.dp)) {
            items(fans, { it.user.id }) { (who, count) ->
                Column(Modifier.width(62.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { navigator.open(Screen.User(who.id)) }.padding(vertical = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Avatar(who, 40.dp)
                    // Names in Latin letters are lower, which the counts under them aren't to follow.
                    Words(who.display_name, Modifier.height(18.dp).padding(horizontal = 3.dp), Type.tiny, lines = 1)
                    Words("$count 次", style = Type.tiny.copy(fontSize = 11.sp), color = colors.soft)
                }
            }
        }
    }
}

/** Whom someone knows here, one way or the other; [key] is the forum's name for the list. */
enum class Circle(val key: String, private val mine: String, private val theirs: String, val label: String) {
    FOLLOWING("following", "我关注的人", "TA 关注的人", "关注"),
    FOLLOWERS("followers", "我的粉丝", "TA 的粉丝", "粉丝"),
    ENDORSING("endorsing", "我认可的人", "TA 认可的人", "认可"),
    ENDORSERS("endorsers", "认可我的人", "认可 TA 的人", "被认可"),
    ;

    fun of(self: Boolean) = if (self) mine else theirs

    /** Null where the forum doesn't say. */
    fun count(stats: UserStats): Int? = when (this) {
        FOLLOWING -> stats.following
        FOLLOWERS -> stats.followers
        ENDORSING -> null
        ENDORSERS -> stats.endorsements
    }
}

/** Those lists, side by side. */
@Composable
fun RelationsPage(id: Int, first: Circle) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val self = me?.id == id
    val pager = rememberPagerState(first.ordinal) { Circle.entries.size }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("关注和认可")
        Tabs(remember { Circle.entries.map { it.label } }, pager)
        HorizontalPager(pager, Modifier.weight(1f)) { at ->
            val circle = Circle.entries[at]
            val people = rememberPages("${circle.key} $id", { it.user.id }) { pocket.forum.get<Page<Relation>>("/users/$id/relations", "list" to circle.key, "cursor" to it) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding(top = 6.dp)) {
                top()
                paged(people, if (self && circle == Circle.FOLLOWING) "暂未关注他人" else "暂无${circle.of(self)}") { (user) ->
                    Item(user.display_name, onClick = { navigator.open(Screen.User(user.id)) }, about = standingOf(user.level, user.role, user.title), lead = { Avatar(user, 40.dp) }, lines = 1, aboutLines = 1)
                }
            }
        }
    }
}
