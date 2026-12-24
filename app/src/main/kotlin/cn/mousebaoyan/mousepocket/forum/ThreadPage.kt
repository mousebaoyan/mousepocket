package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.DraftReplyTo
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.Status
import cn.mousebaoyan.mousepocket.core.Summary
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.near
import cn.mousebaoyan.mousepocket.core.plain
import cn.mousebaoyan.mousepocket.core.status
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Waiting
import cn.mousebaoyan.mousepocket.me.UserCard
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.flies
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the page lists, in order. */
private sealed interface Row {
    val key: Any

    data object Head : Row { override val key = "head" }
    data object Strip : Row { override val key = "strip" }
    data object Top : Row { override val key = "top" }
    data object Card : Row { override val key = "card" }
    data object New : Row { override val key = "new" }
    data class Time(val at: Long, val floor: Int) : Row { override val key = "time $floor" }
    data class Said(val floor: Floor) : Row { override val key = floor.post.floor }
    data class Unsent(val waiting: Waiting) : Row { override val key = "unsent ${waiting.id}" }
}

private fun rowsOf(detail: ThreadDetail?, floors: List<Floor>, unsent: List<Waiting>, newFrom: Int?, byFloor: Boolean, strip: Boolean, top: Boolean): List<Row> = buildList {
    add(Row.Head)
    if (strip) add(Row.Strip)
    if (top) add(Row.Top)
    for (floor in floors) {
        if (floor.post.floor == newFrom) add(Row.New)
        if (!byFloor && floor.timed && floor.short) add(Row.Time(floor.post.created_at, floor.post.floor))
        add(Row.Said(floor))
        if (floor.post.floor == 1 && (detail?.poll != null || detail?.lottery != null)) add(Row.Card)
    }
    unsent.forEach { add(Row.Unsent(it)) }
}

/** What stands at the top of a long thread, so the best of it isn't found last. */
private sealed interface Best {
    data class Points(val summary: Summary) : Best
    data class Said(val post: Post, val accepted: Boolean) : Best
}

private fun bestOf(summary: Summary?, posts: List<Post>): Best? {
    summary?.let { return Best.Points(it) }
    val asker = posts.firstOrNull()?.author ?: return null
    // What is right below needn't be said twice.
    val further = posts.filter { it.floor > 8 && it.html != null }
    further.find { it.accepted }?.let { return Best.Said(it, true) }
    // A picture says nothing in a line of words.
    return further.filter { it.like_count >= 2 && !same(it.author, asker) }
        .sortedByDescending { it.like_count }.find { post -> bodyOf(post.html!!).any { it !is Block.Image } }?.let { Best.Said(it, false) }
}

/** A thread's floors laid out, and the best of them. */
private class Laid(val floors: List<Floor>, val best: Best?)

private const val SHORT = 80

/** A thread (docs/experience.md §5). */
@OptIn(FlowPreview::class)
@Composable
fun ThreadPage(screen: Screen.Thread) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val id = screen.id
    val now = rememberNow()

    val detail by rememberKept(Keys.thread(id))
    val posts by rememberKept(Keys.posts(id))
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val unsent by remember(id) { pocket.threads.unsent(id) }.collectAsStateWithLifecycle(emptyList())
    val thread = detail?.value

    val refresh = rememberRefresh(id) {
        try {
            pocket.threads.open(id)
        } catch (e: Merged) {
            // What was being written goes along; should that fail, it does as this is opened next.
            if (signIn.signedIn) try {
                pocket.drafts.move(id, e.threadId)
                pocket.papers.draft(id)?.end()
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
            navigator.replace(Screen.Thread(e.threadId, e.floor))
        }
    }

    var onlyAsker by rememberSaveable { mutableStateOf(false) }
    val title = thread?.title ?: screen.title
    val summary = thread?.summary
    fun lay(all: List<Post>) = Laid(layOut(if (onlyAsker) all.filter { same(it.author, all[0].author) } else all, title), bestOf(summary, all))
    // Most are short enough to be there in the first frame; the long wait for a thread of their own.
    val laid by produceState(remember { posts?.value?.takeIf { it.size <= SHORT }?.let(::lay) }, posts, onlyAsker, title, summary) {
        val all = posts?.value ?: return@produceState
        value = withContext(Dispatchers.Default) { lay(all) }
    }
    val floors = laid?.floors.orEmpty()
    val best = laid?.best

    fun mine(writer: Writer) = if (writer.anonymous) writer.number == thread?.my_alias else writer.id == me?.id && me != null

    // What was unread when the page opened stays marked while it is read.
    val readBefore = remember(id, detail == null) { thread?.read_floors?.flatMapTo(HashSet()) { it[0]..it[1] } }
    val newFrom = remember(id, readBefore, floors.isEmpty()) {
        val read = readBefore?.takeIf { it.isNotEmpty() } ?: return@remember null
        val last = read.max()
        floors.firstOrNull { it.post.floor > last && !mine(it.post.author) }?.post?.floor
    }
    val school = remember(thread?.tags, places) { places.find { place -> place.school != null && place.tags.any { it.name in thread?.tags.orEmpty() } } }
    val cohort = choices.cohort ?: currentCohort(now)
    val programs = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val open = remember(programs, school, now / 3600) { programs.filter { it.school.name == school?.name && it.status(now) == Status.OPEN }.sortedBy { it.closes_at } }
    val rows = remember(thread, floors, unsent, newFrom, choices.byFloor, open.isEmpty(), best) {
        rowsOf(thread, floors, unsent, newFrom, choices.byFloor, open.isNotEmpty(), best != null)
    }

    val list = rememberLazyListState()
    var placed by rememberSaveable(id) { mutableStateOf(false) }
    var lit by remember { mutableStateOf<Int?>(null) }
    var cameFrom by remember { mutableStateOf<Int?>(null) }
    fun rowOf(floor: Int) = rows.indexOfFirst { it is Row.Said && it.floor.post.floor >= floor }
    fun jump(floor: Int, light: Boolean = true) {
        val to = rowOf(floor).takeIf { it >= 0 } ?: return
        scope.launch {
            list.animateScrollToItem(to, scrollOffset = -120)
            if (light) {
                lit = floor
                delay(1400)
                lit = null
            }
        }
    }
    // Opens where it was asked to, or at the first floor not read yet.
    LaunchedEffect(rows.size > 1, screen.floor) {
        if (placed || floors.isEmpty()) return@LaunchedEffect
        val target = screen.floor ?: newFrom ?: return@LaunchedEffect run { placed = true }
        val to = rowOf(target)
        if (to < 0) return@LaunchedEffect
        list.scrollToItem(if (screen.floor == null) (to - 1).coerceAtLeast(0) else to, scrollOffset = -80)
        placed = true
        if (screen.floor != null) {
            lit = target
            delay(1600)
            lit = null
        }
    }

    if (signIn.signedIn && posts != null) TrackReading(id, list, readBefore.orEmpty()) { it as? Int }
    LifecycleResumeEffect(id) {
        pocket.listener.openThread = id
        onPauseOrDispose { pocket.listener.openThread = null }
    }

    // Someone answering while it is open: at the end it comes in by itself, elsewhere it is said.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val seenLast = remember(id) { mutableStateOf<Int?>(null) }
    val atEnd by remember { derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == list.layoutInfo.totalItemsCount - 1 } }
    LaunchedEffect(id) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try {
                    pocket.forum.stream("/threads/$id/stream", silence = 45).debounce(400).collect { (event, _) ->
                        if (event.startsWith("post.")) pocket.threads.refreshFloors(id)
                    }
                } catch (_: IOException) {
                } catch (e: ApiException) {
                    if (e.status == 404) return@repeatOnLifecycle
                }
                delay(15_000)
            }
        }
    }
    val last = posts?.value?.lastOrNull()?.floor
    LaunchedEffect(last) {
        val before = seenLast.value
        if (before == null || atEnd) {
            if (before != null && last != null && last > before) list.animateScrollToItem(rows.size)
            seenLast.value = last
        }
    }
    LaunchedEffect(atEnd) { if (atEnd) seenLast.value = last }

    // ---- Writing
    val paper = rememberPaper(Papers.nameOf(id)) { ReplyPaper(it, id) }
    val focus = remember { FocusRequester() }
    var following by remember { mutableStateOf(false) }
    val mayHide = thread?.my_anonymity == "optional"
    fun send() = signIn.then {
        paper.send(mayHide)
        keyboard?.hide()
        following = true
    }
    // One's own reply is looked for at the end, as the keyboard goes, as it is sent and as it stands there.
    LaunchedEffect(following) {
        if (!following) return@LaunchedEffect
        withTimeoutOrNull(4000) {
            snapshotFlow { list.layoutInfo.viewportSize.height to list.layoutInfo.totalItemsCount }.collectLatest { (_, count) -> list.animateScrollToItem(count) }
        }
        following = false
    }

    var menu by remember { mutableStateOf<Floor?>(null) }
    var talk by remember { mutableStateOf<Post?>(null) }
    var card by remember { mutableStateOf<Writer?>(null) }
    var more by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var stuck by remember { mutableStateOf<Waiting?>(null) }
    var voting by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(voting) {
        voting?.join()
        voting = null
    }
    val blocked = when {
        thread == null || me == null -> null
        me?.restriction != null -> "你已被禁言" + (me?.restriction?.until?.let { "，${timeLeft(it, now)}后解除" } ?: "")
        me?.member_status == "frozen" -> "账号已冻结，仅可浏览"
        "reply" !in thread.can -> if (thread.locked) "帖子已锁定，无法回复" else "本帖暂时无法回复"
        else -> null
    }
    val actions = remember(id, me != null, rows, blocked) {
        object : FloorActions {
            override fun react(post: Post, emoji: String) = signIn.then {
                if (mine(post.author)) pocket.say("不能给自己点赞") else pocket.scope.launch { pocket.threads.react(post, emoji) }
            }
            override fun menu(floor: Floor) { menu = floor }
            override fun reply(post: Post) = signIn.then {
                if (blocked != null) return@then pocket.say(blocked)
                paper.to = post.answered()
                focus.requestFocus()
                keyboard?.show()
                scope.launch {
                    // Not out of sight once the keyboard is up.
                    delay(400)
                    val seen = list.layoutInfo.visibleItemsInfo.find { it.key == post.floor }
                    if (seen == null || seen.offset < 0) rowOf(post.floor).takeIf { it >= 0 }?.let { list.animateScrollToItem(it, scrollOffset = -80) }
                }
            }
            override fun jump(floor: Int) {
                cameFrom = list.firstVisibleItemIndex.let { at -> (rows.getOrNull(at) as? Row.Said)?.floor?.post?.floor ?: (rows.getOrNull(at + 1) as? Row.Said)?.floor?.post?.floor }
                jump(floor, true)
            }
            override fun conversation(post: Post) { talk = post }
            override fun card(writer: Writer) { if (!writer.anonymous) card = writer }
            override fun accept(post: Post) { pocket.act { pocket.threads.accept(post, !post.accepted) } }
        }
    }

    val headGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    Column(Modifier.fillMaxSize()) {
        TopBar(thread?.title ?: screen.title, titleShown = headGone) { if (thread != null) Tap(Icons.More, "更多", { more = true }) }
        Stale(refresh, posts?.at)
        Box(Modifier.weight(1f)) {
            if (laid == null) Column {
                if (screen.title.isNotEmpty()) ThreadHead(screen, null, now) {}
                Unfetched(refresh)
            } else CompositionLocalProvider(LocalTextScale provides choices.textScale) {
                LazyColumn(state = list, modifier = Modifier.fillMaxSize().standsOnItsFoot(list), contentPadding = PaddingValues(bottom = 18.dp)) {
                    items(rows, key = { it.key }, contentType = { it::class }) { row ->
                        when (row) {
                            Row.Head -> ThreadHead(screen, thread, now) { navigator.open(it) }
                            Row.Strip -> SchoolStrip(school, open, now) { navigator.open(Screen.School(school!!.name)) }
                            Row.Top -> best?.let { BestCard(it, actions::jump) }
                            Row.New -> NewLine()
                            is Row.Time -> TimeLine(row.at, now)
                            Row.Card -> {
                                thread?.poll?.let { poll ->
                                    PollCard(
                                        poll, now, places, canVote = me == null || "vote" in thread.can, canClose = "close_poll" in thread.can,
                                        voting = voting != null,
                                        onVote = { signIn.then { voting = pocket.act { pocket.threads.vote(id, it) } } },
                                        onClose = { pocket.act { pocket.threads.closePoll(id) } },
                                    )
                                }
                                thread?.lottery?.let { lottery ->
                                    LotteryCard(
                                        lottery, now,
                                        barred = when {
                                            me == null || "enter_lottery" in thread.can && me!!.level >= lottery.min_level -> null
                                            mine(thread.author) -> "发起人不能参与自己的抽奖"
                                            me!!.level < lottery.min_level -> "参与需要 L${lottery.min_level}，你目前是 L${me!!.level}"
                                            else -> "暂时无法参与"
                                        },
                                        onEnter = { enter ->
                                            signIn.then {
                                                pocket.act { pocket.threads.enterLottery(id, enter) }
                                                if (enter) pocket.asking.value = Kind.WON
                                            }
                                        },
                                        onUser = { navigator.open(Screen.User(it)) },
                                        // The forum's own page has what it takes to draw again.
                                        onCheck = { navigator.open(Screen.Web("${BuildConfig.FORUM}/t/$id")) },
                                    )
                                }
                            }
                            is Row.Said -> {
                                val post = row.floor.post
                                val gone = post.gone()
                                val standing = Standing(
                                    asker = post.floor > 1 && floors.firstOrNull()?.let { same(it.post.author, post.author) } == true,
                                    mine = mine(post.author), iAsked = thread != null && mine(thread.author),
                                )
                                when {
                                    gone != null -> GoneLine(gone)
                                    choices.byFloor -> ArticleFloor(row.floor, standing, lit == post.floor, actions, Modifier.animateItem(), numbered = true)
                                    else -> ChatFloor(row.floor, standing, lit == post.floor, actions, Modifier.animateItem())
                                }
                            }
                            is Row.Unsent -> UnsentFloor(row.waiting, signIn.signedIn) { stuck = row.waiting }
                        }
                    }
                }
                FloorSlider(list, floors.size, { index -> (rows.getOrNull(index) as? Row.Said)?.floor?.post ?: (rows.getOrNull(index + 1) as? Row.Said)?.floor?.post }, now, Modifier.align(Alignment.CenterEnd))
            }
            // Down where a thumb is: back to where one was, or on to what just came.
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                val came = (last ?: 0) - (seenLast.value ?: last ?: 0)
                AnimatedVisibility(came > 0 && !atEnd, enter = fadeIn(), exit = fadeOut()) {
                    Bubble("$came 条新回复") { jump((seenLast.value ?: 0) + 1, false) }
                }
                AnimatedVisibility(cameFrom != null, enter = fadeIn(), exit = fadeOut()) {
                    Bubble("返回原位置") {
                        cameFrom?.let { jump(it, false) }
                        cameFrom = null
                    }
                }
            }
        }
        // Nothing to answer where there is no such thread.
        if (laid == null) return@Column
        ReplyBar(
            paper.composer, paper.to?.let { to -> "${to.name}：${bodyOf(posts?.value?.find { it.id == to.id }?.html.orEmpty()).plain().take(40)}" }, { paper.to = null }, ::send, focus,
            blocked, start = screen.reply,
            anonymous = when (thread?.my_anonymity) { "anonymous" -> true; "optional" -> paper.anonymous; else -> null },
            canChoose = mayHide, onAnonymous = { paper.anonymous = it },
        )
    }

    menu?.let { floor ->
        FloorMenu(floor, thread, mine(floor.post.author), actions, onClose = { menu = null }, onRefresh = refresh::go)
    }
    talk?.let { from ->
        Sheet({ talk = null }, "对话", full = true) {
            val part = remember(from) { layOut(conversation(posts?.value.orEmpty(), from)) }
            LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                items(part, key = { it.post.floor }) { floor ->
                    floor.post.gone()?.let { GoneLine(it) } ?: ChatFloor(
                        floor, Standing(asker = same(floor.post.author, thread?.author ?: floor.post.author), mine = mine(floor.post.author)), floor.post.floor == from.floor, actions,
                    )
                }
            }
        }
    }
    card?.let { writer -> UserCard(writer, onClose = { card = null }) }
    if (more) ThreadMenu(id, thread, onlyAsker, { onlyAsker = it }, onShare = { more = false; sharing = true }, onJump = { more = false; jump(it) }, last ?: 1, onClose = { more = false })
    if (sharing) ShareSheet(thread, floors, onClose = { sharing = false })
    stuck?.let { waiting ->
        Sheet({ stuck = null }, "发送失败") {
            Words(waiting.error.orEmpty(), Modifier.padding(horizontal = 22.dp), Type.small, colors.clay)
            SheetItem("重新发送", { stuck = null; pocket.scope.launch { pocket.sync.retry(waiting.id) } }, Icons.Refresh)
            SheetItem("重新编辑", {
                stuck = null
                paper.putBack(waiting.write, waiting.write.repliedTo?.let { to -> posts?.value?.find { it.id == to } }?.answered())
                pocket.scope.launch(Dispatchers.Main) {
                    paper.save()
                    pocket.sync.drop(waiting.id)
                }
            }, Icons.Edit)
            SheetItem("放弃发送", { stuck = null; pocket.scope.launch { pocket.sync.drop(waiting.id) } }, Icons.Trash, danger = true)
        }
    }
}

/** What is at the foot of the list stays there as the keyboard makes it shorter, and longer again. */
@Composable
private fun Modifier.standsOnItsFoot(list: LazyListState): Modifier {
    val before = remember(list) { IntArray(2) }
    return layout { measurable, constraints ->
        val (width, height) = before
        // Turned on its side, it stays by what is at the top.
        if (width == constraints.maxWidth && height != constraints.maxHeight) Snapshot.withoutReadObservation {
            // On its way elsewhere, this would end that.
            if (!list.isScrollInProgress) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset + height - constraints.maxHeight)
        }
        before[0] = constraints.maxWidth
        before[1] = constraints.maxHeight
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

@Composable
private fun Bubble(text: String, onClick: () -> Unit) {
    Words(
        text, Modifier.clip(CircleShape).background(colors.ink).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        Type.button, colors.paper,
    )
}

@Composable
private fun ThreadHead(screen: Screen.Thread, thread: ThreadDetail?, now: Long, onOpen: (Screen) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE).padding(bottom = 4.dp), Arrangement.spacedBy(6.dp)) {
        Words(thread?.title ?: screen.title, Modifier.flies("title ${screen.id}", words = true).semantics { heading() }, Type.title.copy(fontSize = Type.page.fontSize * 0.92f, fontWeight = FontWeight.Bold))
        // Room for the board and tags until they come, so nothing moves when they do.
        if (thread == null) return@Column Spacer(Modifier.height(48.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy((-14).dp)) {
            TextAction(thread.board.name, { onOpen(Screen.Threads(thread.board.name, board = thread.board.slug)) })
            for (tag in thread.tags) TextAction("#$tag", { onOpen(Screen.Threads(tag, tag = tag)) }, color = colors.soft)
        }
        val notes = listOfNotNull(
            thread.bounty_until?.let { "悬赏中：回答可获得鼠币奖励，${timeLeft(it, now)}后结束" },
            if (thread.solved) "已解决" else null,
            if (thread.status == "pending") "待审核，通过后他人可见" else if (thread.status == "hidden") "已隐藏" else null,
        )
        for (note in notes) Words(note, style = Type.small, color = colors.clay)
    }
}

/** The thread is about a school that can be applied to now: one line that leads there. */
@Composable
private fun SchoolStrip(place: Place?, open: List<Program>, now: Long, onOpen: () -> Unit) {
    val next = open.firstOrNull() ?: return
    val end = next.apply?.end
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 9.dp),
        Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
    ) {
        SchoolLogo(next.school.name, place?.school?.logo, 26.dp)
        Words("${next.school.name} ${open.size} 个项目报名中", Modifier.weight(1f), Type.small, lines = 1)
        if (end != null) Words(end.near(now.beijingDay()), style = Type.small, color = colors.clay, weight = FontWeight.SemiBold)
        Mark(Icons.Next, 16.dp, colors.soft)
    }
}

@Composable
private fun BestCard(best: Best, onJump: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val modifier = Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(colors.tealWash)
    when (best) {
        is Best.Points -> Column(modifier.clickable { open = !open }.padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Words(best.summary.lead, Modifier.weight(1f), Type.small.copy(fontSize = Type.section.fontSize), weight = FontWeight.Medium)
                Mark(if (open) Icons.Down else Icons.Next, 17.dp, colors.soft, if (open) "收起要点" else "查看要点")
            }
            if (open) {
                for (point in best.summary.points) {
                    Words("• ${point.text}", style = Type.small)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (floor in point.floors.take(4)) TextAction("$floor 楼", { onJump(floor) })
                    }
                }
                Words("AI 根据 ${best.summary.replies} 条回复生成，请以原帖为准", style = Type.tiny, color = colors.soft)
            }
        }
        is Best.Said -> Column(modifier.clickable(onClickLabel = "跳转到本层") { onJump(best.post.floor) }.padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(3.dp)) {
            Words("${best.post.author.display_name}：${bodyOf(best.post.html.orEmpty()).plain()}", style = Type.small.copy(fontSize = Type.section.fontSize), lines = 3)
            Words(if (best.accepted) "已采纳的回答，${best.post.floor} 楼" else "获赞最多，${best.post.like_count} 个赞，${best.post.floor} 楼", style = Type.tiny, color = colors.teal)
        }
    }
}

private fun Post.answered() = DraftReplyTo(id, floor, author.display_name)
