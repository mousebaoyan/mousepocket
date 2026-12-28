package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.BoardRef
import cn.mousebaoyan.mousepocket.core.Draft
import cn.mousebaoyan.mousepocket.core.DraftLottery
import cn.mousebaoyan.mousepocket.core.DraftPoll
import cn.mousebaoyan.mousepocket.core.DraftPositioning
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.SimilarThread
import cn.mousebaoyan.mousepocket.core.Tag
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.core.mentioned
import cn.mousebaoyan.mousepocket.core.reaches
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.Still
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.screen
import java.io.IOException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** What can be written, as the forum's own editor has it. */
val WRITINGS = listOf("question" to "问答", "discussion" to "讨论", "poll" to "投票", "positioning" to "保研定位", "lottery" to "抽奖")

// Where the forum's own editor puts a 保研定位, and how it tags it (its docs/design.md §8.14).
private const val POSITIONING_BOARD = "qa"
private const val POSITIONING_TAG = "定位"

/** A question or anything else new (docs/experience.md §8.2). */
@OptIn(FlowPreview::class)
@Composable
fun WritePage(screen: Screen.Write) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val boards by rememberKept(Keys.boards)
    val tags by rememberKept(Keys.tags)
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val background by rememberKept(Keys.background)
    val paper = rememberPaper(Papers.nameOf(null), ::NewPaper)
    val (title, composer) = paper.title to paper.composer
    var draft by paper::rest
    var similar by remember { mutableStateOf(emptyList<Thread>()) }
    var masks by remember { mutableStateOf(false) }
    var boarding by remember { mutableStateOf(false) }
    var tagging by remember { mutableStateOf(false) }
    var dropping by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val text = remember { FocusRequester() }
    val focused = LocalFocusManager.current
    var titled by remember { mutableStateOf(true) }
    val place = rememberKeyboardPlace(onText = { if (titled) text.requestFocus() }) { (if (titled) focus else text).requestFocus() }

    // What this was opened with is put on it once. There is only one for what is new: with something half written on it, that is asked.
    var begun by rememberSaveable { mutableStateOf(screen.blank) }
    var asking by remember { mutableStateOf(false) }
    fun start() {
        paper.show(Draft(title = screen.title, body = screen.body, tags = screen.tags, kind = screen.kind, board = screen.board))
        composer.attach(screen.images.map { it.toUri() })
        begun = true
    }
    LaunchedEffect(paper.ready) {
        if (!paper.ready) return@LaunchedEffect
        if (!begun) {
            // One on its way is done with first, and this page isn't for what that became.
            snapshotFlow { paper.going }.first { !it }
            paper.became = null
            // Another device may have one, if the forum says so soon.
            withTimeoutOrNull(1500) { paper.look() }
            if (paper.isBlank) start() else asking = true
        } else if (paper.isBlank) draft = draft.copy(kind = screen.kind, board = screen.board)
    }
    LaunchedEffect(begun, paper.ready) { if (begun && paper.ready && !paper.going) focus.requestFocus() }
    LaunchedEffect(Unit) {
        if (pocket.store.get(Keys.boards) == null) try {
            pocket.threads.refreshBoards()
        } catch (_: IOException) {
        } catch (_: ApiException) {
        }
    }
    LaunchedEffect(paper.became) {
        val thread = paper.became ?: return@LaunchedEffect
        paper.became = null
        if (!navigator.published(Screen.Thread(thread.id, title = thread.title))) pocket.published(thread)
    }
    LaunchedEffect(Unit) {
        snapshotFlow { title.text.toString().trim() }.collectLatest { words ->
            if (words.length < 5) {
                similar = emptyList()
                return@collectLatest
            }
            delay(700)
            try {
                similar = pocket.forum.get<Items<SimilarThread>>("/search/similar", "text" to words).items.filter { it.score > 0.3 }.map { it.thread }.take(3)
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
        }
    }
    val kind = draft.kind ?: "question"
    // How someone described themselves last time does for this one, though it isn't something written here.
    val positioning = draft.positioning ?: DraftPositioning(background?.value.orEmpty())
    // Schools and directions in the title become tags by themselves, until let go of.
    val named = remember(title.text.toString(), tags, places) { recognise(title.text.toString(), places, tags?.value.orEmpty()) }
    val shown = (draft.tags + named.filter { it !in paper.let }).distinct().take(5)
    val open = boards?.value.orEmpty().filter { it.can_post }
    // Questions have a place of their own; where the rest goes is for its author to say.
    val board = open.find { it.slug == draft.board } ?: if (kind == "question") open.find { it.default_kind == "question" } else null
    val coins = me?.coins ?: 0
    val words = title.text.trim().length
    // Known before a word is written, so said on the page as well.
    val barred = when {
        kind == "question" && coins == 0 -> "发布问答帖需要 1 鼠币，当前余额不足，可以改为讨论帖"
        kind in setOf("poll", "lottery") && me?.reaches(2) != true -> "发布投票和抽奖需要 L2，你目前是 L${me?.level ?: 0}"
        else -> null
    }
    val lacking = barred ?: when {
        open.isEmpty() -> "尚未连接到鼠洞，暂时无法发布"
        words == 0 && kind != "positioning" -> "请填写标题"
        words in 1..3 -> "标题至少 4 个字"
        else -> draft.copy(kind = kind, positioning = positioning).lacks() ?: if (kind == "discussion" && composer.isBlank) "请填写正文" else if (board == null) "请选择版块" else null
    }

    fun turnInto(new: String) {
        if (new == kind) return
        draft = when {
            // Few would show their rank under their name.
            new == "positioning" -> draft.copy(
                kind = new, author_anonymous = true, board = open.find { it.slug == POSITIONING_BOARD }?.slug ?: draft.board,
                tags = (draft.tags + tags?.value.orEmpty().map { it.name }.filter { it == POSITIONING_TAG }).distinct(),
            )
            kind == "positioning" -> draft.copy(kind = new, author_anonymous = false, tags = draft.tags - POSITIONING_TAG)
            else -> draft.copy(kind = new)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(WRITINGS.toMap()[kind].orEmpty()) {
            // Apart from what goes on, not to be hit in its place; and only with something there to give up.
            if (!paper.going && !paper.isBlank) TextAction("放弃", { dropping = true }, Modifier.padding(end = 26.dp), colors.soft)
            // It goes out from its preview only.
            Pill(if (paper.going) "正在发布" else "预览", {
                if (lacking != null) return@Pill pocket.say(lacking)
                draft = draft.copy(kind = kind, positioning = positioning.takeIf { kind == "positioning" })
                focused.clearFocus()
                navigator.open(Screen.Preview(board!!.let { BoardRef(it.slug, it.name, it.color) }, shown))
            }, Modifier.padding(end = EDGE - 4.dp), enabled = !paper.going)
        }
        val cramped = isCramped()
        if (!cramped) Still(paper.going || !begun) { Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 6.dp), Arrangement.spacedBy(8.dp)) { for ((key, label) in WRITINGS) Chip(label, key == kind, { turnInto(key) }) } }
        Still(paper.going || !begun, Modifier.weight(1f)) { Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = EDGE)) {
            Field(
                title, if (kind == "positioning") "标题（非必填）" else if (kind == "question") "标题，请写明问题" else "标题", Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { if (it.isFocused) titled = true },
                Type.page.copy(fontSize = 20.sp), lines = 3, filled = false, only = InputTransformation.maxLengthTrim(80),
            )
            AnimatedVisibility(similar.isNotEmpty() && kind == "question") {
                Column(Modifier.padding(bottom = 8.dp)) {
                    Words("相关的帖子，可能已有答案", style = Type.small, color = colors.soft)
                    for (thread in similar) Row(Modifier.fillMaxWidth().clickable { navigator.open(thread.screen()) }.padding(vertical = 7.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Words(thread.title, Modifier.weight(1f), Type.small, colors.teal, lines = 2)
                        Words("${thread.reply_count} 条回复", style = Type.tiny, color = colors.soft)
                    }
                }
            }
            Rule()
            // Their fields start from what is on it, so anew when that is another.
            key(paper.filled) {
                when (kind) {
                    "poll" -> PollForm(draft.poll.orDefault()) { draft = draft.copy(poll = it) }
                    "lottery" -> LotteryForm(draft.lottery.orDefault()) { draft = draft.copy(lottery = it) }
                    "positioning" -> PositioningForm(positioning) { draft = draft.copy(positioning = it) }
                }
            }
            if (kind in listOf("poll", "lottery", "positioning")) Rule(Modifier.padding(top = 16.dp))
            Field(
                composer.text, if (kind == "question") "补充背景信息，便于他人回答（非必填）" else if (kind == "positioning") "补充说明（非必填）" else "正文",
                Modifier.fillMaxWidth().padding(vertical = 12.dp).focusRequester(text).onFocusChanged { if (it.isFocused) titled = false }.takesPictures(composer),
                lines = Int.MAX_VALUE, filled = false, minHeight = 120.dp, only = GoesOn,
            )
            Mentions(composer)
            Pictures(composer)
        } }
        // What goes with it, above the keyboard where a thumb is.
        Still(paper.going || !begun) { Column {
            if (!cramped) {
                if (barred != null) Words(barred, Modifier.padding(horizontal = EDGE).padding(bottom = 4.dp), Type.small, colors.red)
                else if (kind == "question") Words("消耗 1 鼠币，余额 $coins", Modifier.padding(horizontal = EDGE).padding(bottom = 4.dp), Type.tiny, colors.soft)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
                    Chip(board?.name ?: "选择版块", false, { boarding = true }, icon = Icons.Down)
                    // Who wins is told to all, so nobody in a lottery is anonymous.
                    if (kind != "lottery") Chip(
                        if (draft.author_anonymous && draft.anonymous_replies) "全部匿名" else if (draft.author_anonymous) "匿名发布" else if (draft.anonymous_replies) "回复匿名" else "不匿名",
                        draft.author_anonymous || draft.anonymous_replies, { masks = true }, icon = Icons.Down,
                    )
                    TagChips(shown, { tag -> if (tag in draft.tags) draft = draft.copy(tags = draft.tags - tag); paper.let += tag }) { tagging = true }
                }
                Rule()
                Tools(composer, place, roomy = true)
            }
            KeyboardRoom(place, composer, into = if (titled) title else composer.text)
        } }
    }
    if (asking) Ask(
        "有一份未完成的草稿", "继续草稿", { asking = false; begun = true }, { asking = false; navigator.back() },
        "「${title.text.toString().ifBlank { composer.text.text.toString() }.take(40)}」。新建帖子将覆盖这份草稿", no = "新建帖子", onNo = { asking = false; start() },
    )
    if (dropping) Ask("放弃这份草稿？", "删除", { dropping = false; paper.discard(); navigator.back() }, { dropping = false }, "直接返回会保留草稿", danger = true, no = "继续编辑")
    if (boarding) Sheet({ boarding = false }, "选择版块") {
        for (item in open) SheetPick(item.name, item == board, { boarding = false; draft = draft.copy(board = item.slug) }, item.description.ifEmpty { null })
    }
    if (masks) Sheet({ masks = false }, "匿名") {
        Toggle("匿名发布", "显示为「匿名鼠」，发布后不能更改，管理员可查看身份", draft.author_anonymous, padding = 22.dp) { draft = draft.copy(author_anonymous = it) }
        Toggle("回复匿名", "回复者均不显示名字", draft.anonymous_replies, padding = 22.dp) { draft = draft.copy(anonymous_replies = it) }
    }
    if (tagging) TagSheet(tags?.value.orEmpty(), shown, { tagging = false }) { tag -> draft = draft.copy(tags = if (tag in draft.tags) draft.tags - tag else draft.tags + tag); paper.let -= tag }
}

/** What its form still needs, for people. */
private fun Draft.lacks(): String? = when (kind) {
    "poll" -> poll.orDefault().options.map(String::trim).filter(String::isNotEmpty).let { if (it.size < 2) "请至少填写两个选项" else "选项不能重复".takeIf { _ -> it.distinct().size < it.size } }
    "lottery" -> lottery.orDefault().let { if (it.prizes.all { prize -> prize.name.isBlank() }) "请填写奖品" else if (it.days == null && it.draws_at == null) "请选择开奖时间" else null }
    "positioning" -> positioning.orDefault().let { asked ->
        val schools = asked.schools.map(String::trim).filter(String::isNotEmpty)
        BACKGROUND.find { asked.fields[it.key].isNullOrBlank() }?.let { "请填写「${it.label}」" } ?: if (schools.isEmpty()) "请填写目标院校" else "目标院校不能重复".takeIf { schools.distinct().size < schools.size }
    }
    else -> null
}

fun DraftPoll?.orDefault() = this ?: DraftPoll()
fun DraftLottery?.orDefault() = this ?: DraftLottery()
fun DraftPositioning?.orDefault() = this ?: DraftPositioning()

/** Schools by any name they go by, and directions, that a title mentions. */
private fun recognise(title: String, places: List<Place>, tags: List<Tag>): List<String> {
    if (title.length < 2) return emptyList()
    val schools = places.mentioned(title).mapNotNull { it.tag?.name }
    val majors = tags.filter { it.kind == "major" && it.name.length > 1 && title.contains(it.name, ignoreCase = true) }.sortedByDescending { it.name.length }.map { it.name }
    return (schools.take(3) + majors.take(1)).distinct()
}

/** A thread as the forum takes it, the way its own editor sends each kind. */
fun newThread(draft: Draft, board: String): JsonObject {
    val common = arrayOf(
        "board" to board, "tags" to draft.tags,
        "anonymous" to (draft.author_anonymous && draft.kind != "lottery"), "anonymous_replies" to (draft.anonymous_replies && draft.kind != "lottery"),
    )
    val plain = arrayOf("title" to draft.title, "content" to json("markdown" to draft.body))
    return when (draft.kind) {
        "poll" -> draft.poll.orDefault().let { poll ->
            val options = poll.options.map { it.trim() }.filter { it.isNotEmpty() }
            json(
                *common, *plain, "kind" to "poll",
                "poll" to json(
                    "options" to options, "multiple" to poll.multiple, "max_choices" to poll.max_choices?.takeIf { poll.multiple && it < options.size },
                    "anonymous" to poll.anonymous, "results" to poll.results, "closes_at" to (poll.end() ?: JsonNull),
                ),
            )
        }
        "lottery" -> draft.lottery.orDefault().let { lottery ->
            json(
                *common, *plain, "kind" to "lottery",
                "lottery" to json(
                    "prizes" to lottery.prizes.filter { it.name.isNotBlank() }.map { json("name" to it.name.trim(), "winners" to it.winners) }, "entry" to lottery.entry, "min_level" to lottery.min_level,
                    "draws_at" to (lottery.end() ?: 0),
                ),
            )
        }
        "positioning" -> draft.positioning.orDefault().let { asked ->
            val schools = asked.schools.map { it.trim() }.filter { it.isNotEmpty() }
            json(
                *common, "kind" to "poll", "poll" to json("preset" to "positioning", "rows" to schools),
                "title" to draft.title.ifEmpty { "求定位：${schools.first()}${if (schools.size > 1) "等" else ""}" },
                "content" to json("markdown" to positioningBody(asked, schools, draft.body)),
            )
        }
        else -> json(*common, *plain, "kind" to (draft.kind ?: "discussion"))
    }
}

fun DraftPoll.end(): Long? = days?.let { now() + it * 86_400L } ?: closes_at

fun DraftLottery.end(): Long? = days?.let { now() + it * 86_400L } ?: draws_at

/** The background as a table, which is how the forum's own editor opens such a thread. */
private fun positioningBody(asked: DraftPositioning, schools: List<String>, text: String): String {
    fun row(label: String, value: String) = "| $label | ${value.trim().replace("|", "\\|")} |"
    val rows = BACKGROUND.map { row(it.label, asked.fields[it.key].orEmpty()) }.toMutableList()
    rows.add(rows.size - 1, row("目标院校", schools.joinToString("、")))
    return listOf((listOf("| 项目 | 内容 |", "| --- | --- |") + rows).joinToString("\n"), text.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
}

/** The tags of a thread being written or changed, each let go of with a tap, and room for more. */
@Composable
fun TagChips(tags: List<String>, onDrop: (String) -> Unit, onMore: () -> Unit) {
    for (tag in tags) Chip("#$tag", true, { onDrop(tag) }, icon = Icons.Close)
    if (tags.size < 5) Chip("标签", false, onMore, icon = Icons.Plus)
}

@Composable
fun TagSheet(tags: List<Tag>, picked: List<String>, onClose: () -> Unit, onPick: (String) -> Unit) {
    val typed = rememberTextFieldState()
    val query = typed.text.toString().trim()
    Sheet(onClose, "标签，最多 5 个", foot = { Pill("完成", onClose, Modifier.fillMaxWidth(), wide = true) }) {
        Column(Modifier.padding(horizontal = 22.dp)) {
            Field(typed, "搜索标签", Modifier.fillMaxWidth())
            for ((kind, label) in listOf("school" to "院校", "major" to "方向", "topic" to "话题")) {
                val found = tags.filter { it.kind == kind && it.goesBy(query) }.take(if (query.isEmpty()) 15 else 30)
                if (found.isEmpty()) continue
                Heading(label)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (tag in found) Chip(tag.name, tag.name in picked, { if (tag.name in picked || picked.size < 5) onPick(tag.name) }) }
            }
        }
    }
}
