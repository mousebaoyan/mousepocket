package cn.mousebaoyan.mousepocket.forum

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Boost
import cn.mousebaoyan.mousepocket.core.DraftReplyTo
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.PollOption
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.Status
import cn.mousebaoyan.mousepocket.core.Summary
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.near
import cn.mousebaoyan.mousepocket.core.nobody
import cn.mousebaoyan.mousepocket.core.plain
import cn.mousebaoyan.mousepocket.core.reaches
import cn.mousebaoyan.mousepocket.core.reveal
import cn.mousebaoyan.mousepocket.core.status
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.core.toOthers
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Waiting
import cn.mousebaoyan.mousepocket.me.UserCard
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Loading
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Press
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Turning
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.quick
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** What the page lists, in order. */
sealed interface Piece {
    val key: Any

    data object Head : Piece { override val key = "head" }

    data object Strip : Piece { override val key = "strip" }

    data object Top : Piece { override val key = "top" }

    data object Card : Piece { override val key = "card" }

    data object New : Piece { override val key = "new" }

    /** Of [only] the asker's, or of everyone's. */
    data class Replies(val count: Int, val only: Boolean) : Piece { override val key = "replies" }

    data class Said(val floor: Floor) : Piece { override val key = floor.post.floor }

    /** A floor that hasn't been fetched yet, in the place it will have. */
    data class Missing(val floor: Int) : Piece { override val key = floor }

    data class Unsent(val waiting: Waiting) : Piece { override val key = "unsent ${waiting.id}" }
}

/** The floor a row is or stands for. */
private val Piece.floor get() = when (this) {
    is Piece.Said -> floor.post.floor
    is Piece.Missing -> floor
    else -> null
}

/** [count] is how many floors there are; of those [laid] has the parts that are here. Of [only] the asker's, none is missing. */
private fun rowsOf(detail: ThreadDetail?, count: Int, laid: Map<Int, List<Floor>>, unsent: List<Waiting>, newFrom: Int?, only: Boolean, strip: Boolean, top: Boolean): List<Piece> = buildList {
    add(Piece.Head)
    for (part in 0..partOf(count.coerceAtLeast(1))) {
        val floors = laid[part]
        if (floors == null) {
            if (!only) for (floor in part * PART + 1..minOf((part + 1) * PART, count)) add(Piece.Missing(floor))
            continue
        }
        for (floor in floors) {
            val first = floor.post.floor == 1
            if (floor.post.floor == newFrom) add(Piece.New)
            add(Piece.Said(floor))
            if (!first) continue
            if (detail?.poll != null || detail?.lottery != null) add(Piece.Card)
            if (strip) add(Piece.Strip)
            if (top) add(Piece.Top)
            add(Piece.Replies(if (only) laid.values.sumOf { it.size } - 1 else detail?.reply_count ?: (count - 1), only))
        }
    }
    unsent.forEach { add(Piece.Unsent(it)) }
}

/** What stands at the top of a long thread, so the best of it isn't found last. */
private sealed interface Best {
    data class Points(val summary: Summary) : Best

    data class Said(val post: Post, val accepted: Boolean) : Best
}

/** [posts] are all there are, or none where that is more than one part. */
private fun bestOf(thread: ThreadDetail?, posts: List<Post>): Best? {
    thread?.summary?.let { return Best.Points(it) }
    val asker = posts.firstOrNull()?.author ?: return null
    // What is right below needn't be said twice.
    val further = posts.filter { it.floor > 8 && it.html != null }
    further.find { it.accepted }?.let { return Best.Said(it, true) }
    // A picture says nothing in a line of words.
    return further.filter { it.like_count >= 2 && !same(it.author, asker) }
        .sortedByDescending { it.like_count }.find { post -> bodyOf(post.html!!).any { it !is Block.Image } }?.let { Best.Said(it, false) }
}

/** A thread's floors laid out, a part at a time, and the best of them. */
private class Laid(val parts: Map<Int, List<Floor>>, val best: Best?)

private const val SHORT = 80

/** How many floors ahead the next part is asked for. */
private const val AHEAD = 30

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
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val unsent by remember(id) { pocket.threads.unsent(id) }.collectAsStateWithLifecycle(emptyList())
    // Who the anonymous ones are, for an admin who asked; on this page alone, and until it is left.
    var who by remember(id) { mutableStateOf<Map<Int, Writer>?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val thread = remember(detail, who) { detail?.value?.let { it.copy(author = it.author.reveal(who.orEmpty())) } }
    // Before anything is asked for, which the effects below do.
    SideEffect { screen.pass?.let { pocket.forum.passes[id] = it } }
    var named by rememberSaveable(id) { mutableStateOf(screen.title) }
    val refresh = rememberRefresh(id) {
        try {
            pocket.threads.open(id)
        } catch (e: ApiException) {
            // Of one for members only, its title is told.
            e.details["title"]?.jsonPrimitive?.contentOrNull?.let { named = it }
            throw e
        } catch (e: Merged) {
            if (signIn.signedIn) pocket.papers.move(id, e.threadId)
            navigator.replace(screen, Screen.Thread(e.threadId, e.floor))
        }
    }
    // What was unread when the page opened stays marked while it is read.
    val readBefore = remember(id, detail == null) { thread?.read_floors?.flatMapTo(HashSet()) { it[0]..it[1] } }
    val lastRead = remember(readBefore) { readBefore?.maxOrNull()?.takeIf { it < maxOf(thread!!.floor_count, screen.floors) } }
    // The floor at the top and how far from there it is, for a page put together again: its rows aren't there at once, and may be others.
    val list = remember { LazyListState() }
    val left = rememberSaveable(saver = Saver<IntArray, IntArray>({ list.layoutInfo.visibleItemsInfo.firstOrNull { it.key is Int }?.let { intArrayOf(it.key as Int, it.offset) } }, { it })) { intArrayOf() }
    // Where it opens. Of a long thread only the parts looked at are here, and those are watched.
    val start = left.firstOrNull() ?: screen.floor ?: lastRead?.plus(1) ?: 1
    var wanted by remember(id) { mutableStateOf(setOf(0, partOf(start))) }
    var refused by remember(id) { mutableStateOf(emptySet<Int>()) }
    var onlyAsker by rememberSaveable { mutableStateOf(false) }
    val kept = wanted.sorted().mapNotNull { part -> key(part) { rememberKept(Keys.posts(id, part)).value?.let { part to it } } }.toMap()
    val parts = remember(kept, who) { kept.mapValues { (_, part) -> who?.let { part.value.map { post -> post.reveal(it) } } ?: part.value } }
    val count = maxOf(thread?.floor_count ?: 0, parts.values.maxOfOrNull { it.lastOrNull()?.floor ?: 0 } ?: 0)
    val counted by rememberUpdatedState(count)
    LaunchedEffect(start, onlyAsker, partOf(count.coerceAtLeast(1))) { wanted += if (onlyAsker) (0..partOf(count.coerceAtLeast(1))).toSet() else setOf(partOf(start)) }
    // Opening brings the first. Whatever came between two times of listening is fetched as the later one begins.
    var missed by remember(id) { mutableIntStateOf(0) }
    // Where the next would be written, which is a part of its own once the last is full.
    LaunchedEffect(missed, count) { if (missed > 0) wanted += partOf(count + 1) }
    for (part in wanted) if (part > 0 || missed > 0) key(part) {
        LaunchedEffect(id, signIn.who, missed) {
            while (true) try {
                return@LaunchedEffect pocket.threads.refreshFloors(id, part)
            } catch (_: IOException) {
                delay(5000)
            } catch (e: ApiException) {
                // For good, unless there was too much asked or something wrong there just now.
                if (e.status != 429 && e.status < 500) return@LaunchedEffect run { refused += part }
                delay((e.retryAfterSeconds ?: 5) * 1000)
            }
        }
    }
    val title = thread?.title ?: named
    val before = remember(id) { HashMap<Int, Pair<List<Any?>, List<Floor>>>() }
    fun lay(all: Map<Int, List<Post>>): Laid {
        var last: Floor? = null
        fun shown(posts: List<Post>) = if (onlyAsker) posts.filter { same(it.author, thread?.author ?: posts[0].author) } else posts
        val laid = all.mapValues { (part, posts) ->
            // One nothing has changed in is as it was.
            val from = last?.takeIf { it.post.floor == part * PART }
            val next = shown(all[part + 1].orEmpty().take(BELOW))
            val of = listOf(posts, title, onlyAsker, from?.post?.id, next)
            val same = synchronized(before) { before[part] }?.takeIf { it.first == of }
            (same?.second ?: layOut(shown(posts), title, from, next)).also {
                synchronized(before) { before[part] = of to it }
                last = it.lastOrNull()
            }
        }
        return Laid(laid, bestOf(thread, all[0].orEmpty().takeIf { count <= PART }.orEmpty()))
    }
    // Most are short enough to be there in the first frame; the long wait for a thread of their own.
    val laid by produceState(remember { parts.takeIf { all -> all.isNotEmpty() && all.values.sumOf { it.size } <= SHORT }?.let(::lay) }, parts, onlyAsker, title, thread?.summary) {
        value = if (parts.isEmpty()) null else withContext(Dispatchers.Default) { lay(parts) }
    }
    val floors = remember(laid) { laid?.parts?.values?.flatten().orEmpty() }
    val best = laid?.best
    fun mine(writer: Writer) = if (writer.anonymous) writer.number == thread?.my_alias else writer.id == me?.id && me != null
    /** Whoever is here, as others see them in this thread. */
    fun self(anonymous: Boolean): Writer? = me?.let { if (anonymous) nobody(thread?.my_alias ?: 0) else Writer(it.id, it.display_name, it.avatar_url, it.role, it.level) }
    val newFrom = remember(lastRead, laid?.parts?.containsKey(partOf(start))) { lastRead?.let { last -> floors.firstOrNull { it.post.floor > last && !mine(it.post.author) }?.post?.floor } }
    val school = remember(thread?.tags, places) { places.find { place -> place.school != null && place.tags.any { it.name in thread?.tags.orEmpty() } } }
    val cohort = choices.cohort ?: currentCohort(now)
    val programs = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val open = remember(programs, school, now / 3600) { programs.filter { it.school.name == school?.name && it.status(now) == Status.OPEN }.sortedBy { it.closes_at } }
    val rows = remember(thread, count, laid, unsent, newFrom, open.isEmpty()) {
        rowsOf(thread, count, laid?.parts.orEmpty(), unsent, newFrom, onlyAsker, open.isNotEmpty(), best != null)
    }
    val ready = laid?.parts?.containsKey(partOf(start)) == true
    var placed by remember(id) { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var lit by remember { mutableStateOf<Int?>(null) }
    var cameFrom by remember { mutableStateOf<Int?>(null) }
    fun rowOf(floor: Int) = rows.indexOfFirst { row -> row.floor?.let { it >= floor } == true }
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
    // The parts around what is looked at; not each one the bar is dragged past.
    LaunchedEffect(id) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int }.let { if (it.isEmpty()) null else it.first() to it.last() } to held }.distinctUntilChanged().collectLatest { (seen, dragged) ->
            val (first, last) = seen ?: return@collectLatest
            if (dragged) delay(150)
            wanted += (partOf((first - AHEAD).coerceAtLeast(1))..partOf(last + AHEAD)).filter { it * PART < counted }
        }
    }
    // Opens where it was left, where it was asked to, or at the first floor not read yet.
    LaunchedEffect(ready, screen.floor) {
        if (placed || !ready) return@LaunchedEffect
        val target = left.firstOrNull() ?: screen.floor ?: newFrom ?: return@LaunchedEffect run { placed = true }
        val to = rowOf(target)
        if (to < 0) return@LaunchedEffect
        if (left.isNotEmpty()) list.scrollToItem(to, scrollOffset = -left[1])
        else list.scrollToItem(if (screen.floor == null) (to - 1).coerceAtLeast(0) else to, scrollOffset = -80)
        placed = true
        if (left.isEmpty() && screen.floor != null) {
            lit = target
            delay(1600)
            lit = null
        }
    }
    LifecycleResumeEffect(id) {
        pocket.listener.openThread = id
        onPauseOrDispose { pocket.listener.openThread = null }
    }
    // Someone answering while it is open: at the end it comes in by itself, elsewhere it is said.
    val seenLast = remember(id) { mutableStateOf<Int?>(null) }
    val atEnd by remember { derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == list.layoutInfo.totalItemsCount - 1 } }
    LaunchedEffect(id, signIn.who) {
        var again = false
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // A burst is asked for at once.
            val told = mutableSetOf<Int>()
            while (true) {
                try {
                    pocket.forum.stream("/threads/$id/stream", silence = 45).onEach { (event, floor) ->
                        if (event == "open" && again) missed++
                        if (event.startsWith("post.")) told += floor.toInt()
                    }.debounce(400).collect {
                        val floors = told.toSet().also { told.clear() }
                        if (floors.isNotEmpty()) pocket.threads.refreshThese(id, floors)
                    }
                } catch (_: IOException) {
                } catch (e: ApiException) {
                    // Merged into another, taken away or closed to them since, which opening it anew tells.
                    if (e.status in 401..404) {
                        if (again) refresh.go()
                        return@repeatOnLifecycle
                    }
                } finally {
                    again = true
                }
                delay(15_000)
            }
        }
    }
    val last = count.takeIf { ready }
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
    if (signIn.signedIn && ready) TrackReading(id, list, { paper.composer.text.text }) { key -> (key as? Int)?.takeIf { it !in readBefore.orEmpty() && laid?.parts?.containsKey(partOf(it)) == true } }
    val focus = remember { FocusRequester() }
    var following by remember { mutableStateOf(false) }
    val mayHide = thread?.my_anonymity == "optional"
    val hides = if (mayHide) paper.anonymous else thread?.my_anonymity == "anonymous"
    var expanded by rememberSaveable { mutableStateOf(false) }
    fun send() = signIn.then {
        expanded = false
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
    var remark by remember { mutableStateOf<Pair<Post, Boost>?>(null) }
    var asked by remember { mutableStateOf<PollOption?>(null) }
    var managing by remember { mutableStateOf(false) }
    var revealing by remember { mutableStateOf<Job?>(null) }
    var looked by remember { mutableStateOf(false) }
    if (looked) Unpictured()
    LifecycleResumeEffect(id) {
        looked = false
        onPauseOrDispose {
            revealing?.cancel()
            if (who != null) {
                who = null
                // These have the names as well.
                card = null
                remark = null
            }
        }
    }
    var drawing by remember { mutableStateOf(false) }
    var voting by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(voting) {
        voting?.join()
        voting = null
    }
    val blocked = when {
        thread == null || me == null -> null
        me?.restriction != null -> "你已被禁言" + (me?.restriction?.until?.let { "，${timeLeft(it, now)}后解除" } ?: "")
        me?.member_status == "frozen" -> "账号已冻结，无法回复"
        "reply" !in thread.can -> if (thread.locked) "帖子已锁定，无法回复" else "本帖暂时无法回复"
        else -> null
    }
    val full = expanded && blocked == null
    val actions = remember(id, me, rows, blocked, thread?.my_alias, thread?.my_anonymity) {
        object : FloorActions {
            override val self = self(thread?.my_anonymity == "anonymous")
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
                cameFrom = list.firstVisibleItemIndex.let { at -> rows.getOrNull(at)?.floor ?: rows.getOrNull(at + 1)?.floor }
                jump(floor, true)
            }
            override fun conversation(post: Post) { talk = post }
            override fun card(writer: Writer) { if (!writer.anonymous) signIn.then { card = writer } }
            override fun accept(post: Post) { pocket.act { pocket.threads.accept(post, !post.accepted) } }
            override fun remark(post: Post, boost: Boost) { remark = post to boost }
        }
    }

    val headGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val focused = LocalFocusManager.current
    val answering = paper.to?.let { to -> "${to.name}：${floors.find { it.post.id == to.id }?.blocks.orEmpty().plain().take(40)}" }
    val onAnonymous = if (mayHide) ({ on: Boolean -> paper.anonymous = on }) else null
    val risen = remember { MutableTransitionState(full) }
    risen.targetState = full
    Box(Modifier.fillMaxSize()) {
        // What is under the whole page to write on isn't there for a screen reader, nor drawn once all of it is covered: Android 10 lets some of it through.
        Column(Modifier.fillMaxSize().drawWithContent { if (!risen.isIdle || !risen.currentState) drawContent() }.then(if (full) Modifier.clearAndSetSemantics { } else Modifier)) {
            if (isCramped()) Spacer(Modifier.statusBarsPadding()) else TopBar(title, titleShown = headGone) { if (thread != null) Tap(Icons.More, "更多", { more = true }) }
            Stale(refresh, kept.values.minOfOrNull { it.at })
            Box(Modifier.weight(1f)) {
                if (!ready) Column {
                    if (title.isNotEmpty()) ThreadHead(title, null, now)
                    Unfetched(refresh)
                } else CompositionLocalProvider(LocalTextScale provides choices.textScale) {
                    LazyColumn(state = list, modifier = Modifier.fillMaxSize().standsOnItsFoot(list, paper.ready), contentPadding = PaddingValues(bottom = 18.dp)) {
                        items(rows, key = { it.key }, contentType = { it::class }) { row ->
                            when (row) {
                                Piece.Head -> Column {
                                    ThreadHead(title, thread, now) { navigator.open(it) }
                                    for (one in thread?.suggestions.orEmpty()) key(one.id) { SuggestionCard(one, thread!!, now) }
                                }
                                Piece.Strip -> SchoolStrip(school, open, now) { navigator.open(Screen.School(school!!.name)) }
                                Piece.Top -> best?.let { BestCard(it, actions::jump) }
                                is Piece.Replies -> RepliesLine(row.count, row.only) { onlyAsker = false }
                                Piece.New -> NewLine()
                                Piece.Card -> {
                                    thread?.poll?.let { poll ->
                                        PollCard(
                                            poll, now, places, canVote = me == null || "vote" in thread.can, canClose = "close_poll" in thread.can,
                                            voting = voting != null,
                                            onVote = { signIn.then { voting = pocket.act { pocket.threads.vote(id, it) } } },
                                            onClose = { pocket.act { pocket.threads.closePoll(id) } },
                                            onVoters = { asked = it },
                                        )
                                    }
                                    thread?.lottery?.let { lottery ->
                                        LotteryCard(
                                            lottery, now,
                                            barred = when {
                                                me == null || "enter_lottery" in thread.can && me!!.reaches(lottery.min_level) -> null
                                                mine(thread.author) -> "发起人不能参与自己的抽奖"
                                                !me!!.reaches(lottery.min_level) -> "参与需要 L${lottery.min_level}，你目前是 L${me!!.level}"
                                                else -> "暂时无法参与"
                                            },
                                            onEnter = { enter ->
                                                signIn.then {
                                                    pocket.act { pocket.threads.enterLottery(id, enter) }
                                                    if (enter) pocket.asking.value = Kind.WON
                                                }
                                            },
                                            onUser = { navigator.open(Screen.User(it)) },
                                            onDetails = { drawing = true },
                                            onCancel = if ("cancel_lottery" in thread.can) ({ pocket.act { pocket.threads.cancelLottery(id) } }) else null,
                                        )
                                    }
                                }
                                is Piece.Said -> {
                                    val post = row.floor.post
                                    val gone = post.gone()
                                    val standing = Standing(
                                        asker = post.floor > 1 && thread != null && same(thread.author, post.author),
                                        mine = mine(post.author), iAsked = thread != null && mine(thread.author),
                                    )
                                    when {
                                        gone != null -> GoneLine(gone)
                                        choices.byFloor || post.floor == 1 -> ArticleFloor(row.floor, standing, lit == post.floor, actions, Modifier.animateItem(), numbered = choices.byFloor)
                                        else -> ChatFloor(row.floor, standing, lit == post.floor, actions, Modifier.animateItem())
                                    }
                                }
                                is Piece.Missing -> MissingFloor()
                                is Piece.Unsent -> UnsentFloor(row.waiting, self(row.waiting.write.anonymous ?: (thread?.my_anonymity == "anonymous")), id) { stuck = row.waiting }
                            }
                        }
                    }
                    FloorBar(list, rows, count, now, { held = it }, Modifier.align(Alignment.CenterEnd))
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
            if (!ready) return@Column
            ReplyBar(paper.composer, self(hides), id, answering, { paper.to = null }, ::send, focus, blocked, start = screen.reply, onAnonymous, covered = full) { expanded = true; pocket.usage.count("use.expand") }
        }
        val typing = WindowInsets.isImeVisible
        fun shrink() {
            // The keyboard goes on with the line at the foot, where it was up.
            if (typing) focus.requestFocus() else focused.clearFocus()
            expanded = false
        }
        AnimatedVisibility(risen, enter = slideInVertically(quick()) { it }, exit = slideOutVertically(quick()) { it }) {
            BackHandler(onBack = ::shrink)
            FullEditor(
                paper.composer, if (hides) "匿名回复" else "回复", ::shrink, Modifier.pointerInput(Unit) { detectTapGestures() }, about = answering?.let { "回复 $it" },
                trail = { Anonymity(self(hides), onAnonymous) }, onSend = ::send,
            )
        }
    }

    menu?.let { floor ->
        FloorMenu(floor, thread, mine(floor.post.author), actions, onClose = { menu = null }, onRefresh = refresh::go)
    }
    remark?.let { (post, boost) -> RemarkSheet(post, boost) { remark = null } }
    asked?.let { option -> PeopleSheet("投给「${option.label}」的人", { asked = null }) { pocket.threads.voters(id, option).map { it to null } } }
    if (managing && thread != null) ManageSheet(thread, who != null, onReveal = { on ->
        revealing?.cancel()
        if (!on) who = null
        else revealing = pocket.act {
            who = pocket.threads.aliases(id)
            looked = true
        }
    }) { managing = false }
    talk?.let { from ->
        Sheet({ talk = null }, "对话", lazy = true) {
            // Any part may have what it answers, or what answers it.
            LaunchedEffect(partOf(count.coerceAtLeast(1))) { wanted += (0..partOf(count.coerceAtLeast(1))).toSet() }
            val said = remember(from, parts) { layOut(conversation(parts.values.flatten(), from)) }
            LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                items(said, key = { it.post.floor }) { floor ->
                    floor.post.gone()?.let { GoneLine(it) } ?: ChatFloor(
                        floor, Standing(asker = same(floor.post.author, thread?.author ?: floor.post.author), mine = mine(floor.post.author)), floor.post.floor == from.floor, actions,
                    )
                }
                if (wanted.any { it !in parts && it !in refused }) item("more") { Loading(rows = 2) }
            }
        }
    }
    card?.let { writer -> UserCard(writer, onClose = { card = null }) }
    if (more) ThreadMenu(id, thread, onlyAsker, { onlyAsker = it }, onShare = { more = false; sharing = true }, onJump = { more = false; jump(it) }, onManage = { more = false; managing = true }, count, onClose = { more = false })
    // A picture is for others, who aren't to learn from it what an admin was shown.
    if (sharing) ShareSheet(detail?.value, floors.map { it.copy(post = it.post.toOthers()) }, onClose = { sharing = false })
    thread?.lottery?.takeIf { drawing }?.let { DrawSheet(id, it, onUser = { user -> drawing = false; navigator.open(Screen.User(user)) }) { drawing = false } }
    stuck?.let { waiting ->
        Sheet({ stuck = null }, "发送失败") {
            Words(waiting.error.orEmpty(), Modifier.padding(horizontal = 22.dp), Type.small, colors.clay)
            SheetItem("重新发送", { stuck = null; pocket.scope.launch { pocket.sync.retry(waiting.id) } }, Icons.Refresh)
            SheetItem("重新编辑", {
                stuck = null
                paper.putBack(waiting.write, waiting.write.repliedTo?.let { to -> floors.find { it.post.id == to } }?.post?.answered())
                pocket.scope.launch(Dispatchers.Main) {
                    paper.save()
                    pocket.sync.drop(waiting.id)
                }
            }, Icons.Edit)
            SheetItem("放弃发送", { stuck = null; pocket.scope.launch { pocket.sync.drop(waiting.id) } }, Icons.Trash, danger = true)
        }
    }
}

/** While this is there, the system keeps no picture of the app for its list of what was open lately. Before Android 13 it can't be told that without letting nobody take one. */
@Composable
private fun Unpictured() {
    val activity = LocalActivity.current ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) DisposableEffect(activity) {
        activity.setRecentsScreenshotEnabled(false)
        onDispose { activity.setRecentsScreenshotEnabled(true) }
    }
}

/** What is at the foot of the list stays there as the keyboard makes it shorter, and longer again; not as a draft [ready] beneath does, which comes after the floor it opens at. */
@Composable
private fun Modifier.standsOnItsFoot(list: LazyListState, ready: Boolean): Modifier {
    val before = remember(list, ready) { IntArray(2) }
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

/** Without [onOpen] what it is about leads nowhere yet. */
@Composable
fun ThreadHead(title: String, thread: ThreadDetail?, now: Long, onOpen: ((Screen) -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE)) {
        Words(title, Modifier.semantics { heading() }, Type.page.copy(fontSize = 20.sp))
        // Room for the board and tags until they come, so nothing moves when they do.
        if (thread == null) return@Column Spacer(Modifier.height(40.dp))
        FlowRow(Modifier.padding(top = 2.dp), Arrangement.spacedBy(7.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun State(text: String, ink: Color, ground: Color) = Words(text, Modifier.background(ground, CircleShape).padding(horizontal = 10.dp, vertical = 3.dp), Type.tiny, ink, weight = FontWeight.Medium)
            (heldBack(thread.status) ?: thread.bounty_until?.let { "悬赏中，${timeLeft(it, now)}后结束" })?.let { State(it, colors.clay, colors.clayWash) }
            for (state in listOfNotNull(
                "已解决".takeIf { thread.solved }, listOf(null, "置顶", "全站置顶").getOrNull(thread.pinned), "精华".takeIf { thread.featured }, "已锁定".takeIf { thread.locked },
                when {
                    thread.author_anonymous && thread.anonymous_replies -> "全部匿名"
                    thread.author_anonymous -> "楼主匿名"
                    thread.anonymous_replies -> "回复匿名"
                    else -> null
                },
            )) State(state, colors.teal, colors.tealWash)
            About(thread.board.name, onOpen?.let { { it(Screen.Threads(thread.board.name, board = thread.board.slug)) } })
            for (tag in thread.tags) About("#$tag", onOpen?.let { { it(Screen.Threads(tag, tag = tag)) } })
        }
    }
}

/** What a thread is about, which leads to more of it. */
@Composable
private fun About(text: String, onClick: (() -> Unit)?) = Press(onClick ?: {}, CircleShape, enabled = onClick != null, height = 38.dp, inside = Modifier.background(colors.bubble).padding(horizontal = 10.dp, vertical = 3.dp)) {
    Words(text, style = Type.tiny, color = colors.soft, lines = 1)
}

/** Where the post ends and what was answered begins. */
@Composable
private fun RepliesLine(count: Int, only: Boolean, onAll: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).background(colors.ground))
        Row(Modifier.fillMaxWidth().padding(horizontal = EDGE).padding(top = 5.dp).heightIn(min = 38.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val whose = if (only) "楼主" else ""
            Words(if (count == 0) "${whose}暂无回复" else if (only) "楼主的 $count 条回复" else "$count 条回复", Modifier.semantics { heading() }, Type.section)
            if (only) TextAction("查看全部", onAll)
        }
    }
}

/** The thread is about a school that can be applied to now: one line that leads there. */
@Composable
private fun SchoolStrip(place: Place?, open: List<Program>, now: Long, onOpen: () -> Unit) {
    val next = open.firstOrNull() ?: return
    val end = next.apply?.end
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(colors.bubble).clickable(onClick = onOpen).padding(horizontal = 13.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        SchoolLogo(next.school.name, place?.school?.logo, 34.dp)
        Column(Modifier.weight(1f)) {
            Words("${next.school.name} ${open.size} 个项目报名中", style = Type.small, weight = FontWeight.Medium, lines = 1)
            if (end != null) Words("${end.near(now.beijingDay())} 截止", style = Type.small, color = colors.clay)
        }
        Mark(Icons.Next, 16.dp, colors.soft)
    }
}

@Composable
private fun BestCard(best: Best, onJump: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val modifier = Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(colors.tealWash)
    when (best) {
        is Best.Points -> Column(modifier.clickable(onClickLabel = if (open) "收起要点" else "查看要点") { open = !open }.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(best.summary.lead, Modifier.weight(1f), Type.small.copy(fontSize = 14.sp), weight = FontWeight.Medium)
                Turning(open)
            }
            Folds(open) {
                for (point in best.summary.points) Column(Modifier.padding(top = 9.dp)) {
                    Words("• ${point.text}", style = Type.small)
                    Row(Modifier.padding(start = 9.dp), Arrangement.spacedBy(12.dp)) { for (floor in point.floors.take(4)) TextAction("$floor 楼", { onJump(floor) }) }
                }
                Words("AI 生成，请以原帖为准", Modifier.padding(top = 6.dp), Type.tiny, colors.soft)
            }
        }
        is Best.Said -> Column(modifier.clickable(onClickLabel = "跳转到本层") { onJump(best.post.floor) }.padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(3.dp)) {
            Words(if (best.accepted) "已采纳的回答，${best.post.floor} 楼" else "获赞最多，${best.post.like_count} 个赞，${best.post.floor} 楼", style = Type.tiny, color = colors.teal, weight = FontWeight.Medium)
            Words("${best.post.author.display_name}：${bodyOf(best.post.html.orEmpty()).plain()}", style = Type.small.copy(fontSize = 14.sp), lines = 3)
        }
    }
}

/** As everyone sees it, for this is kept with what is written. */
private fun Post.answered() = DraftReplyTo(id, floor, author.toOthers().display_name)
