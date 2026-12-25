package cn.mousebaoyan.mousepocket.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Deck
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.experiences
import cn.mousebaoyan.mousepocket.core.parseBody
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.LocalTextScale
import cn.mousebaoyan.mousepocket.forum.body
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Photo
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Refresh
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Unfold
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.leaveFor
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.openLink
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.screenFor
import cn.mousebaoyan.mousepocket.ui.share
import cn.mousebaoyan.mousepocket.web.download
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something the main site has to read, by its address there. */
@Composable
fun ReadPage(screen: Screen.Read) = when (screen.path.split('/')[1]) {
    "experiences" -> StoryPage(screen.path)
    "resources" -> ToolPage(screen.path)
    else -> TalkPage(screen.path, screen.at)
}

@Composable
private fun StoryPage(path: String) {
    val pocket = LocalContext.current.pocket
    val year = rememberNow().beijingDay().year
    val content by pocket.library.content.collectAsStateWithLifecycle()
    val story by remember(path) { pocket.library.reading(Keys.story(path), path) }.collectAsStateWithLifecycle(null)
    val refresh = rememberRefresh(path) { pocket.library.open(Keys.story(path), path) }
    val listed = content.experiences.find { it.url == path }
    Article(path, story?.title ?: listed?.title.orEmpty(), story?.html, refresh) {
        val about = listOfNotNull(story?.author ?: listed?.author, (story?.date ?: listed?.date)?.let { dayOf(it).text(year) }, story?.let { "约 ${it.minutes} 分钟" })
        Words(about.joinToString("，"), style = Type.small, color = colors.soft)
        val school = story?.school ?: listed?.school.orEmpty()
        val target = story?.target ?: listed?.target.orEmpty()
        if (school.isNotEmpty() || target.isNotEmpty()) WentTo(school, target, Modifier.fillMaxWidth(), lines = 3)
    }
}

@Composable
private fun ToolPage(path: String) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val content by pocket.library.content.collectAsStateWithLifecycle()
    val tool by remember(path) { pocket.library.reading(Keys.tool(path), path) }.collectAsStateWithLifecycle(null)
    val refresh = rememberRefresh(path) { pocket.library.open(Keys.tool(path), path) }
    val listed = content.resources.find { it.url == path }
    Article(path, tool?.title ?: listed?.title.orEmpty(), tool?.html, refresh) {
        Words(tool?.description ?: listed?.description.orEmpty(), style = Type.small, color = colors.soft)
        tool?.let {
            val inside = screenFor(it.link) != null
            Pill(if (inside) "在鼠兜中打开" else "前往网站", { navigator.openLink(context, it.link) }, Modifier.fillMaxWidth(), icon = if (inside) null else Icons.Out, wide = true)
        }
    }
}

/** A long text under its title: [head] is what is said about it, and what is in it can be jumped to. */
@Composable
private fun Article(path: String, title: String, html: String?, refresh: Refresh, head: @Composable ColumnScope.() -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val choices by context.pocket.choices.flow.collectAsStateWithLifecycle()
    // Long ones take a moment, which the way in to the page isn't to stutter for.
    val blocks by produceState<List<Block>?>(null, html) { value = html?.let { withContext(Dispatchers.Default) { parseBody(it, BuildConfig.HOME + path).without(title) } } }
    val headings = remember(blocks) { blocks.orEmpty().withIndex().mapNotNull { (at, block) -> (block as? Block.Heading)?.takeIf { it.level <= 3 }?.let { at to it } } }
    val list = rememberLazyListState()
    val gone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    var contents by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(title, titleShown = gone) {
            if (headings.size > 2) Tap(Icons.Quote, "目录", { contents = true })
            Tap(Icons.Share, "分享", { context.share("$title\n${BuildConfig.HOME}$path") })
        }
        CompositionLocalProvider(LocalTextScale provides choices.textScale) {
            SelectionContainer(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = listPadding(EDGE, bottom = 32.dp)) {
                    item("head") {
                        Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
                            Words(title, Modifier.semantics { heading() }, Type.page)
                            head()
                        }
                    }
                    blocks?.let { body(it) } ?: item("body") { Unfetched(refresh) }
                }
            }
        }
    }
    if (contents) Sheet({ contents = false }, "目录", lazy = true) {
        LazyColumn {
            items(headings, { it.first }) { (at, heading) ->
                Words(
                    heading.text.text,
                    Modifier.fillMaxWidth().clickable { contents = false; scope.launch { list.scrollToItem(at + 1) } }.padding(start = 22.dp + 16.dp * (heading.level - headings.minOf { it.second.level }), end = 22.dp, top = 11.dp, bottom = 11.dp),
                    Type.body, if (heading.level == headings.minOf { it.second.level }) colors.ink else colors.soft, lines = 2,
                )
            }
        }
    }
}

/** Some start with their title once more. */
private fun List<Block>.without(title: String): List<Block> {
    val first = firstOrNull() as? Block.Heading ?: return this
    return if (first.level == 1 || first.text.text.trim() == title.trim()) drop(1) else this
}

/** A talk: where to watch it, and every slide. */
@Composable
private fun TalkPage(path: String, at: String?) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val year = rememberNow().beijingDay().year
    val content by pocket.library.content.collectAsStateWithLifecycle()
    val talk by remember(path) { pocket.library.reading(Keys.recording(path), path) }.collectAsStateWithLifecycle(null)
    val refresh = rememberRefresh(path) { pocket.library.open(Keys.recording(path), path) }
    val listed = content.talks.find { it.url == path }
    val title = talk?.title ?: listed?.title.orEmpty()
    val list = rememberLazyListState()
    val gone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    fun open(deck: Deck, page: Int) = navigator.open(Screen.Images(deck.pages.map { Photo(BuildConfig.HOME + it.thumb, BuildConfig.HOME + it.image) }, page.coerceIn(deck.pages.indices)))
    var shown by rememberSaveable { mutableStateOf(false) }
    // A link to one of the slides goes on to it.
    LaunchedEffect(talk) {
        val decks = talk?.decks
        if (decks == null || at == null || shown) return@LaunchedEffect
        shown = true
        decks.find { it.id == at.substringBeforeLast('-') }?.let { open(it, (at.substringAfterLast('-').toIntOrNull() ?: 1) - 1) }
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(title, titleShown = gone) { Tap(Icons.Share, "分享", { context.share("$title\n${BuildConfig.HOME}$path") }) }
        LazyColumn(Modifier.weight(1f), list, contentPadding = listPadding()) {
            item("head") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
                    Words(title, Modifier.semantics { heading() }, Type.page)
                    val about = listOfNotNull((talk?.speakers ?: listed?.speakers)?.joinToString("、"), (talk?.date ?: listed?.date)?.let { dayOf(it).text(year) }, talk?.minutes?.let(::lasting))
                    Words(about.joinToString("，"), style = Type.small, color = colors.soft)
                    Words(talk?.summary ?: listed?.summary.orEmpty(), style = Type.small)
                    talk?.let { Pill("在哔哩哔哩观看", { context.leaveFor(it.video) }, Modifier.fillMaxWidth().padding(top = 6.dp), icon = Icons.Play, wide = true) }
                }
            }
            if (talk == null) item("body") { Unfetched(refresh) }
            items(talk?.decks.orEmpty(), { it.id }) { deck ->
                Slides(deck, if (deck.speaker.isEmpty() || deck.speaker in deck.title) deck.title else deck.speaker + (if (deck.speaker.last().code < 128) " " else "") + "的课件", { open(deck, it) }) { context.download(BuildConfig.HOME + deck.pdf, "$title ${deck.speaker}.pdf") }
            }
        }
    }
}

/** How many chapters are listed before the rest is asked for. */
private const val FEW = 4

/** A talk's slides to pass through, the chapters they come in, and all of them to keep. */
@Composable
private fun Slides(deck: Deck, title: String, onOpen: (Int) -> Unit, onKeep: () -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    Card(title = title, note = "${deck.pages.size} 页") {
        LazyRow(Modifier.fillMaxWidth().cell(), contentPadding = PaddingValues(EDGE), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(deck.pages) { page, slide ->
                AsyncImage(
                    BuildConfig.HOME + slide.thumb, "课件第 ${page + 1} 页",
                    Modifier.height(124.dp).aspectRatio(deck.ratio).clip(RoundedCornerShape(10.dp)).background(colors.bubble).clickable { onOpen(page) }, contentScale = ContentScale.Crop,
                )
            }
        }
        for (chapter in if (all) deck.chapters else deck.chapters.take(FEW)) Item(chapter.title, onClick = { onOpen(chapter.page - 1) }, lines = 1) { Words("第 ${chapter.page} 页", style = Type.small, color = colors.soft) }
        if (deck.chapters.size > FEW) Unfold(if (all) "收起" else "展开其余 ${deck.chapters.size - FEW} 章", all, { all = !all })
        Go("下载课件", onKeep, Icons.Download, Tone.SKY, about = "PDF")
    }
}

private fun lasting(minutes: Int) = if (minutes < 60) "$minutes 分钟" else "${minutes / 60} 小时 ${minutes % 60} 分钟"
