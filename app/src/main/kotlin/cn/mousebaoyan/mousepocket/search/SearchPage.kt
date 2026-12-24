package cn.mousebaoyan.mousepocket.search

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.textclassifier.TextClassifier
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Hits
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.SearchHit
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.find
import cn.mousebaoyan.mousepocket.core.reads
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.schools.ProgramRow
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.flies
import cn.mousebaoyan.mousepocket.ui.openLink
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberListOf
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.top
import java.io.IOException
import kotlin.concurrent.thread
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** What the forum answers: threads, and to members, people. */
private data class Found(val query: String, val threads: List<SearchHit>, val next: String?, val people: List<Writer>)

/** The forum's part of a search, still there on coming back from what was found, for whoever was shown it. */
private class Searching(private val forum: Site, private val member: Boolean) : ViewModel() {
    var found by mutableStateOf<Found?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private suspend fun threads(words: String, cursor: String? = null) = forum.get<Page<SearchHit>>("/search", "q" to words.take(100), "cursor" to cursor)

    suspend fun search(words: String) {
        error = null
        if (words.isEmpty() || found?.query == words) return
        delay(300)
        trying {
            coroutineScope {
                val people = async { if (member && words.length in 2..12) forum.get<Page<Writer>>("/users/search", "q" to words).items.take(3) else emptyList() }
                val page = threads(words)
                found = Found(words, page.items, page.next_cursor, people.await())
            }
        }
    }

    fun more() {
        val before = found ?: return
        viewModelScope.launch {
            trying {
                val page = threads(before.query, before.next)
                // Something else may have been typed meanwhile, or this tapped twice.
                if (found === before) found = before.copy(threads = (before.threads + page.items).distinctBy { it.thread.id }, next = page.next_cursor)
            }
        }
    }

    private suspend fun trying(work: suspend () -> Unit) = try {
        work()
    } catch (_: IOException) {
        error = "网络未连接，仅显示本机保存的内容"
    } catch (e: ApiException) {
        error = e.message
    }
}

/** One box for schools, programs, threads and people (docs/experience.md §7). */
@Composable
fun SearchPage(start: String) {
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
    val content by pocket.schools.content.collectAsStateWithLifecycle()
    val cohort = choices.cohort ?: currentCohort(now)
    val programs = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val tags by rememberKept(Keys.tags)
    val searches by rememberKept(Keys.searches)
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val reads = remember(content) { content.reads() }
    val here = remember(query, places, programs, tags, reads) { find(query, places, programs, tags?.value.orEmpty(), reads, now) }
    val searching = viewModel(key = "search ${signIn.who}") { Searching(pocket.forum, signIn.signedIn) }
    val found = searching.found
    val error = searching.error

    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (start.isEmpty() && !opened) focus.requestFocus()
        opened = true
    }
    // What the phone has shows at each letter; the forum is asked once typing rests.
    LaunchedEffect(searching) { snapshotFlow { typed.text.toString().trim() }.collectLatest(searching::search) }
    fun remember() {
        if (query.isNotEmpty()) pocket.scope.launch { pocket.store.update(Keys.searches, emptyList()) { all -> (listOf(query) + all.filter { it != query }).take(12) } }
    }
    fun go(screen: Screen) {
        remember()
        keyboard?.hide()
        navigator.open(screen)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = EDGE, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.Back, "返回", { navigator.back() })
            Field(
                typed, "搜索学校、项目、帖子和群友", Modifier.weight(1f).flies("search", words = true).focusRequester(focus), keys = KeyboardOptions(imeAction = ImeAction.Search), onGo = { remember(); keyboard?.hide() },
                trail = { if (query.isNotEmpty()) Tap(Icons.Close, "清空", { typed.clearText(); focus.requestFocus() }, size = 16.dp, color = colors.soft) },
            )
        }
        Rule()
        if (query.isEmpty()) return@Column Before(searches?.value.orEmpty(), follows.map { it.school.name }.distinct(), places, onPick = { typed.setTextAndPlaceCursorAtEnd(it) }, onSchool = { go(Screen.School(it)) })
        val answer = found?.takeIf { it.query == query }
        LazyColumn(Modifier.weight(1f), rememberListOf(query), contentPadding = PaddingValues(bottom = 20.dp)) {
            top()
            mine(here, now, plan.mapTo(HashSet()) { it.program.id }, ::go)
            error?.let { item("error") { Words(it, Modifier.padding(EDGE), Type.small, colors.soft) } }
            val threads = answer?.threads ?: found?.threads.orEmpty().takeIf { found != null && error == null && query.startsWith(found.query) }.orEmpty()
            if (threads.isNotEmpty()) {
                item("threads") { Heading("帖子", Modifier.padding(horizontal = EDGE)) }
                items(threads, key = { "thread ${it.thread.id}" }) { hit -> HitRow(hit, query, now) { go(Screen.Thread(hit.thread.id, hit.post.floor.takeIf { it > 1 }, title = hit.thread.title)) } }
            }
            if (answer?.next != null) item("more") { TextAction("加载更多帖子", searching::more, Modifier.fillMaxWidth().padding(horizontal = EDGE)) }
            val people = answer?.people.orEmpty()
            if (people.isNotEmpty()) {
                item("people") { Heading("群友", Modifier.padding(horizontal = EDGE)) }
                items(people, key = { "user ${it.id}" }) { user ->
                    Row(Modifier.fillMaxWidth().clickable { go(Screen.User(user.id)) }.padding(horizontal = EDGE, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Avatar(user, 34.dp)
                        Words(user.display_name, lines = 1)
                    }
                }
            }
            if (here.reads.isNotEmpty()) {
                item("reads") { Heading("经验和资源", Modifier.padding(horizontal = EDGE)) }
                items(here.reads.take(6), key = { it.url }) { read ->
                    Column(Modifier.fillMaxWidth().clickable { go(Screen.Web(BuildConfig.HOME + read.url)) }.padding(horizontal = EDGE, vertical = 9.dp)) {
                        Words(read.title, style = Type.item, lines = 2)
                        Words(listOf(read.kind, read.about).filter { it.isNotEmpty() }.joinToString("，"), style = Type.small, color = colors.soft, lines = 1)
                    }
                }
            }
            item("ask") {
                Column(Modifier.padding(horizontal = EDGE).padding(top = 16.dp)) {
                    Words(if (answer != null && threads.isEmpty() && here.places.isEmpty()) "未找到相关内容" else "未找到所需内容？", style = Type.small, color = colors.soft)
                    TextAction("发帖提问", {
                        // Schools and directions recognised become the question's tags.
                        val about = places.filter { p -> query.contains(p.name) || p.school?.short_names.orEmpty().any { it.length > 1 && query.contains(it, ignoreCase = true) } }.mapNotNull { it.tag?.name }.take(3)
                        signIn.then { go(Screen.Write(tags = about, title = query)) }
                    })
                }
            }
        }
    }
}

/** Schools, colleges, programs and tags the phone has. */
private fun LazyListScope.mine(here: Hits, now: Long, planned: Set<Int>, go: (Screen) -> Unit) {
    items(here.places.take(4), key = { "place ${it.name}" }) { place ->
        Row(Modifier.fillMaxWidth().clickable { go(Screen.School(place.name)) }.padding(horizontal = EDGE, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            SchoolLogo(place.name, place.school?.logo, 38.dp)
            Column(Modifier.weight(1f)) {
                Words(place.name, weight = FontWeight.Medium, lines = 1)
                Words(listOfNotNull(place.school?.let { "${it.colleges.size} 个学院" }, "${place.threads} 个帖子".takeIf { place.threads > 0 }).joinToString("，"), style = Type.small, color = colors.soft)
            }
            Mark(Icons.Next, 17.dp, colors.soft)
        }
    }
    items(here.programs.take(if (here.places.isEmpty()) 8 else 3), key = { "program ${it.id}" }) { ProgramRow(it, now, it.id in planned) { go(Screen.Program(it.id, it)) } }
    items(here.colleges.take(5), key = { "college ${it.second.id}" }) { (school, college) ->
        Row(Modifier.fillMaxWidth().clickable { go(Screen.College(college.id)) }.padding(horizontal = EDGE, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            SchoolLogo(school.name, school.logo, 38.dp)
            Column {
                Words(college.name, lines = 1)
                Words(school.name, style = Type.small, color = colors.soft, lines = 1)
            }
        }
    }
    if (here.tags.isNotEmpty()) item("tags") {
        FlowRow(Modifier.padding(horizontal = EDGE), Arrangement.spacedBy(8.dp)) { for (tag in here.tags.take(6)) Chip("#${tag.name}", false, { go(Screen.Threads(tag.name, tag = tag.name)) }) }
    }
}

@Composable
private fun HitRow(hit: SearchHit, query: String, now: Long, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 10.dp)) {
        Text(lit(hit.thread.title, query), style = Type.item, color = colors.ink, maxLines = 2)
        Text(lit(hit.snippet, query), style = Type.small, color = colors.soft, maxLines = 2)
        Words("${hit.thread.board.name}，${hit.thread.reply_count} 条回复，${ago(hit.thread.last_post_at, now)}", style = Type.tiny, color = colors.soft, lines = 1)
    }
}

/** What was searched for stands out in what was found. */
@Composable
private fun lit(text: String, query: String): AnnotatedString {
    val color = colors.teal
    return remember(text, query, color) {
        buildAnnotatedString {
            append(text)
            for (word in query.split(' ').filter { it.isNotEmpty() }) {
                var at = text.indexOf(word, ignoreCase = true)
                while (at >= 0) {
                    addStyle(SpanStyle(color, fontWeight = FontWeight.SemiBold), at, at + word.length)
                    at = text.indexOf(word, at + word.length, ignoreCase = true)
                }
            }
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
    Column(Modifier.padding(horizontal = EDGE)) {
        // Reading what was copied shows a notice, so only when asked to.
        if (link) TextAction("打开已复制的链接", {
            val url = context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(context)?.let { Regex("https?://\\S+").find(it)?.value }
            if (url != null) navigator.openLink(context, url)
        })
        if (searches.isNotEmpty()) {
            Heading("最近搜索", action = "清空", onAction = { pocket.scope.launch { pocket.store.remove(Keys.searches) } })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (search in searches) Chip(search, false, { onPick(search) }) }
        }
        if (mine.isNotEmpty()) {
            Heading("关注的学校")
            for (name in mine.take(6)) Row(Modifier.fillMaxWidth().clickable { onSchool(name) }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                SchoolLogo(name, places.find { it.name == name }?.school?.logo, 30.dp)
                Words(name)
            }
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
