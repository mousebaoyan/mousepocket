package cn.mousebaoyan.mousepocket.search

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.textclassifier.TextClassifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Between
import cn.mousebaoyan.mousepocket.core.Hits
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.SearchHit
import cn.mousebaoyan.mousepocket.core.SearchHits
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.find
import cn.mousebaoyan.mousepocket.core.marks
import cn.mousebaoyan.mousepocket.core.mentioned
import cn.mousebaoyan.mousepocket.core.reads
import cn.mousebaoyan.mousepocket.data.FREQUENT
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.Starter
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.schools.ProgramRow
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Filters
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.Loading
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.PeriodChip
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfold
import cn.mousebaoyan.mousepocket.ui.Within
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.openLink
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberListOf
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.rememberToday
import cn.mousebaoyan.mousepocket.ui.screenFor
import cn.mousebaoyan.mousepocket.ui.sliced
import cn.mousebaoyan.mousepocket.ui.top
import cn.mousebaoyan.mousepocket.ui.why
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** What is asked of the forum: [words], in threads from some [time] and of one [board] or of all, or only [within] some; in what order. */
private data class Asked(val words: String, val time: Between, val order: Order, val board: String?, val within: Within?)

private enum class Order(val key: String, val label: String) { RELEVANCE("relevance", "相关度"), CREATED("created", "最新发布"), LAST_POST("last_post", "最新回复"), HOT("hot", "最热") }

/** What the forum answers, or has [near] that where it has nothing, and the [words] it went by. */
private data class Found(val asked: Asked, val threads: List<SearchHit>, val near: List<SearchHit>, val words: List<String>, val next: String?, val people: List<Writer>)

/** The forum's part of a search, still there on coming back from what was found, for whoever was shown it. */
private class Searching(private val pocket: Pocket, private val member: Boolean) : ViewModel() {
    var found by mutableStateOf<Found?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private suspend fun threads(asked: Asked, cursor: String? = null) = pocket.forum.get<SearchHits>(
        "/search", "q" to asked.words.take(100), "sort" to asked.order.key, "since" to asked.time.since, "until" to asked.time.until, "board" to asked.board,
        "author" to asked.within?.by, "view" to asked.within?.view, "tag" to asked.within?.tags, "cursor" to cursor,
    )

    suspend fun search(asked: Asked) {
        error = null
        val words = asked.words
        // What members wrote is for members.
        if (!member || words.isEmpty() || found?.asked == asked) return
        // Only typing is waited for.
        if (found?.asked?.words != words) delay(300)
        trying {
            coroutineScope {
                val known = found?.takeIf { it.asked.words == words }?.people
                val people = async { known ?: if (asked.within == null && words.length in 2..12) pocket.forum.get<Page<Writer>>("/users/search", "q" to words).items.take(3) else emptyList() }
                val page = threads(asked)
                found = Found(asked, page.items, page.near, page.words, page.next_cursor, people.await())
            }
        }
    }

    fun more() {
        val before = found ?: return
        viewModelScope.launch {
            trying {
                val page = threads(before.asked, before.next)
                // Something else may have been typed meanwhile, or this tapped twice.
                if (found === before) found = before.copy(threads = (before.threads + page.items).distinctBy { it.thread.id }, next = page.next_cursor)
            }
        }
    }

    private suspend fun trying(work: suspend () -> Unit) = try {
        work()
    } catch (e: Unreachable) {
        error = "${pocket.why(e)}，仅显示本机保存的内容"
    } catch (e: ApiException) {
        error = e.message
    }
}

/** One box for schools, programs, threads and people, or for some of the threads (docs/experience.md §7). */
@Composable
fun SearchPage(screen: Screen.Search) {
    val start = screen.query
    val within = screen.within
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val keyboard = LocalSoftwareKeyboardController.current
    val now = rememberNow()
    val typed = rememberTextFieldState(start)
    val query = typed.text.toString().trim()
    val focus = remember { FocusRequester() }
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val content by pocket.library.content.collectAsStateWithLifecycle()
    val cohort = choices.cohort ?: currentCohort(now)
    val programs = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val tags by rememberKept(Keys.tags)
    val searches by rememberKept(Keys.searches)
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val reads = remember(content) { content.reads() }
    val here = remember(query, places, programs, tags, reads) { find(if (within == null) query else "", places, programs, tags?.value.orEmpty(), reads, now) }
    val searching = viewModel(key = "search ${signIn.who}") { Searching(pocket, signIn.signedIn) }
    var period by rememberSaveable { mutableStateOf(Period.ALL) }
    var order by rememberSaveable { mutableStateOf(Order.RELEVANCE) }
    var ordering by remember { mutableStateOf(false) }
    val boards = rememberKept(Keys.boards).value?.value.orEmpty().filter { it.can_read }
    var board by rememberSaveable { mutableStateOf(within?.board) }
    var boarding by remember { mutableStateOf(false) }
    val found = searching.found
    val error = searching.error

    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (start.isEmpty() && !opened) focus.requestFocus()
        opened = true
    }
    // What the phone has shows at each letter; the forum is asked once typing rests.
    val today = rememberToday()
    LaunchedEffect(searching, today) { snapshotFlow { Asked(typed.text.toString().trim(), period.on(today), order, board, within) }.collectLatest(searching::search) }
    fun remember() {
        if (query.isNotEmpty()) pocket.scope.launch { pocket.store.update(Keys.searches, emptyList()) { all -> (listOf(query) + all.filter { it != query }).take(12) } }
    }
    fun go(screen: Screen) {
        remember()
        keyboard?.hide()
        navigator.open(screen)
    }

    Column(Modifier.fillMaxSize().background(colors.ground).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = EDGE, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.Back, "返回", { navigator.back() })
            Field(
                typed, if (within == null) "搜索学校、项目、帖子和群友" else "在「${within.name}」中搜索", Modifier.weight(1f).focusRequester(focus), minHeight = 50.dp, shape = CircleShape, back = colors.card, keys = KeyboardOptions(imeAction = ImeAction.Search), onGo = { remember(); keyboard?.hide() },
                trail = { if (query.isNotEmpty()) Tap(Icons.Close, "清空", { typed.clearText(); focus.requestFocus() }, size = 16.dp, color = colors.soft) },
            )
        }
        if (query.isEmpty()) return@Column if (within != null) Unit else Before(searches?.value.orEmpty(), follows.map { it.school.name }.distinct(), places, onPick = { typed.setTextAndPlaceCursorAtEnd(it) }, onSchool = { go(Screen.School(it)) })
        val asked = Asked(query, period.on(today), order, board, within)
        val answer = found?.takeIf { it.asked == asked }
        LazyColumn(Modifier.weight(1f), rememberListOf(query), contentPadding = listPadding()) {
            top()
            mine(here, now, plan.associateBy { it.program.id }, ::go)
            error?.let { item("error") { Words(it, Modifier.padding(EDGE), Type.small, colors.soft) } }
            if (!signIn.signedIn) item("members") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Words("登录后可搜索帖子和群友", Modifier.weight(1f), Type.small, colors.soft)
                    Pill("登录", { signIn.then {} }, look = Look.TONAL)
                }
            }
            // While more is typed, what the beginning of it found.
            val threads = answer?.threads ?: found?.threads.orEmpty().takeIf { found != null && error == null && query.startsWith(found.asked.words) && found.asked.copy(words = query) == asked }.orEmpty()
            val near = answer?.near.orEmpty()
            val narrowed = !period.isAll || order != Order.RELEVANCE || board != within?.board
            // The choices stay while the same is asked for in another way.
            val again = answer == null && error == null && found?.asked?.words == query
            if (threads.isNotEmpty() || near.isNotEmpty() || answer != null && narrowed || again) {
                item("threads") {
                    Heading(if (near.isNotEmpty()) "相近的帖子" else within?.name ?: "帖子", Modifier.padding(horizontal = 24.dp))
                    Filters {
                        PeriodChip(period) { period = it }
                        if (near.isEmpty()) Chip(order.label, order != Order.RELEVANCE, { ordering = true }, icon = Icons.Down)
                        if (within?.board == null) Chip(boards.find { it.slug == board }?.name ?: "全部版块", board != null, { boarding = true }, icon = Icons.Down)
                    }
                    if (near.isNotEmpty()) Words("未找到完全匹配的内容", Modifier.padding(horizontal = 24.dp).padding(bottom = 10.dp), Type.small, colors.soft)
                    else if (threads.isEmpty()) if (again) Loading(rows = 4) else Blank("未找到符合条件的帖子", mouse = false)
                }
                sliced(threads + near, { "thread ${it.thread.id}" }) { hit -> HitRow(hit, found?.words.orEmpty(), now) { go(Screen.Thread(hit.thread.id, hit.post.floor.takeIf { it > 1 }, title = hit.thread.title)) } }
            }
            if (answer?.next != null) item("more") { Unfold("加载更多帖子", false, searching::more) }
            val people = answer?.people.orEmpty()
            if (people.isNotEmpty()) {
                item("people") { Heading("群友", Modifier.padding(horizontal = 24.dp)) }
                sliced(people, { "user ${it.id}" }) { user -> Item(user.display_name, onClick = { go(Screen.User(user.id)) }, lead = { Avatar(user, 40.dp) }, lines = 1) }
            }
            if (here.reads.isNotEmpty()) {
                item("reads") { Heading("保研资料", Modifier.padding(horizontal = 24.dp)) }
                sliced(here.reads.take(6), { it.url }) { read ->
                    Item(read.title, onClick = { screenFor(BuildConfig.HOME + read.url)?.let(::go) }, about = listOf(read.kind, read.about).filter { it.isNotEmpty() }.joinToString("，"), lead = { Lead(Icons.Book, Tone.SUN) }, aboutLines = 1)
                }
            }
            if (within != null) {
                if (answer == null) return@LazyColumn
                if (threads.isEmpty() && near.isEmpty() && !narrowed) item("nothing") { Blank("未找到相关帖子", mouse = false) }
                item("all") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Words("未找到所需内容？", Modifier.weight(1f), Type.small, colors.soft)
                        Pill("搜索全部内容", { navigator.replace(screen, Screen.Search(query)) }, look = Look.QUIET)
                    }
                }
            } else item("ask") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Words(if (answer != null && threads.isEmpty() && near.isEmpty() && here.places.isEmpty()) "未找到相关内容" else "未找到所需内容？", Modifier.weight(1f), Type.small, colors.soft)
                    Pill("发帖提问", {
                        // Schools and directions recognised become the question's tags.
                        val about = places.mentioned(query).mapNotNull { it.tag?.name }.take(3)
                        signIn.then { go(Screen.Write(tags = about, title = query)) }
                    }, look = Look.QUIET)
                }
            }
        }
    }
    if (ordering) Sheet({ ordering = false }, "排序") { for (one in Order.entries) SheetPick(one.label, one == order, { ordering = false; order = one }) }
    if (boarding) Sheet({ boarding = false }, "版块") {
        SheetPick("全部版块", board == null, { boarding = false; board = null })
        for (one in boards) SheetPick(one.name, one.slug == board, { boarding = false; board = one.slug })
    }
}

/** Schools, colleges, programs and tags the phone has. */
private fun LazyListScope.mine(here: Hits, now: Long, planned: Map<Int, Planned>, go: (Screen) -> Unit) {
    if (here.places.isNotEmpty() || here.colleges.isNotEmpty()) item("places") { Heading("院校", Modifier.padding(horizontal = 24.dp), top = 6.dp) }
    val found = here.places.take(4).map { it to null } + here.colleges.take(5).map { null to it }
    sliced(found, { (place, college) -> place?.let { "place ${it.name}" } ?: "college ${college!!.second.id}" }) { (place, college) ->
        if (place != null) Found(
            place.name, { go(Screen.School(place.name)) }, place, listOfNotNull(place.school?.let { "${it.colleges.size} 个学院" }, "${place.threads} 个帖子".takeIf { place.threads > 0 }).joinToString("，"),
        ) else college?.let { (school, it) -> Found(it.name, { go(Screen.College(it.id)) }, Place(school.name, school, emptyList()), school.name) }
    }
    if (here.programs.isNotEmpty()) item("programs") { Heading("项目", Modifier.padding(horizontal = 24.dp)) }
    sliced(here.programs.take(if (here.places.isEmpty()) 8 else 3), { "program ${it.id}" }) { ProgramRow(it, now, planned[it.id]) { go(Screen.Program(it.id, it)) } }
    if (here.tags.isNotEmpty()) item("tags") {
        Heading("标签", Modifier.padding(horizontal = 24.dp))
        FlowRow(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) { for (tag in here.tags.take(6)) Chip("#${tag.name}", false, { go(Screen.Threads(tag.name, tag = tag.name)) }) }
    }
}

/** To a school, by its emblem, or a college of it. */
@Composable
private fun Found(title: String, onClick: () -> Unit, of: Place, about: String) =
    Item(title, onClick = onClick, about = about.ifEmpty { null }, lead = { SchoolLogo(of.name, of.school?.logo, 40.dp) }, lines = 1, aboutLines = 1) { Mark(Icons.Next, 17.dp, colors.soft.copy(alpha = 0.65f)) }

@Composable
private fun HitRow(hit: SearchHit, words: List<String>, now: Long, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 13.dp), Arrangement.spacedBy(14.dp)) {
        Starter(hit.thread)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(lit(hit.thread.title, words), style = Type.item, color = colors.ink, maxLines = 2)
            Text(lit(hit.snippet, words), style = Type.small, color = colors.soft, maxLines = 2)
            Words("${hit.thread.board.name}，${hit.thread.reply_count} 条回复，${ago(hit.thread.last_post_at, now)}", style = Type.tiny, color = colors.soft, lines = 1)
        }
    }
}

/** What was looked for stands out in what was found. */
@Composable
private fun lit(text: String, words: List<String>): AnnotatedString {
    val color = colors.teal
    return remember(text, words, color) {
        buildAnnotatedString {
            append(text)
            for (at in text.marks(words)) addStyle(SpanStyle(color, fontWeight = FontWeight.SemiBold), at.first, at.last + 1)
        }
    }
}

/** Before anything is typed: what was searched for lately, and one's schools. */
@Composable
private fun Before(searches: List<String>, mine: List<String>, places: List<Place>, onPick: (String) -> Unit, onSchool: (String) -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val link = remember { context.hasLink() }
    val signIn = rememberSignIn()
    Column(Modifier.verticalScroll(rememberScrollState())) {
        // Reading what was copied shows a notice, so only when asked to.
        if (link) Card { Go("打开已复制的链接", {
            val url = context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(context)?.let { Regex("https?://\\S+").find(it)?.value }
            if (url != null) navigator.openLink(context, url)
        }, Icons.Link) }
        Card { Go("高频问题", { signIn.then { navigator.open(Screen.Threads("高频问题", view = FREQUENT)) } }, Icons.Bubble, Tone.SUN, about = "提问前可先查看是否已有答案") }
        if (searches.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = SIDE + 10.dp, top = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Words("最近搜索", Modifier.semantics { heading() }, Type.section)
                TextAction("清空", { pocket.scope.launch { pocket.store.remove(Keys.searches) } }, color = colors.soft)
            }
            FlowRow(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) { for (search in searches) Chip(search, false, { onPick(search) }) }
        }
        if (mine.isNotEmpty()) Card(title = "关注的学校") {
            for (name in mine.take(6)) Item(name, onClick = { onSchool(name) }, lead = { SchoolLogo(name, places.find { it.name == name }?.school?.logo, 36.dp) })
        }
    }
}

private fun Context.hasLink(): Boolean {
    val about = getSystemService(ClipboardManager::class.java).primaryClipDescription ?: return false
    if (!about.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)) return false
    // From Android 12 on the system says whether it looks like a link without showing it to the app.
    return Build.VERSION.SDK_INT >= 31 && about.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE &&
        about.getConfidenceScore(TextClassifier.TYPE_URL) > 0.7f
}
