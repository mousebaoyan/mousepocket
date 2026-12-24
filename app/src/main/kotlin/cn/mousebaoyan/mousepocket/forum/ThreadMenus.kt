package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.REACTIONS
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.plain
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Edit
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Loading
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Whole
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberCopy
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.share
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What can be done to one floor: reactions to tap at once, the rest under them. */
@Composable
fun FloorMenu(floor: Floor, thread: ThreadDetail?, mine: Boolean, actions: FloorActions, onClose: () -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val copy = rememberCopy()
    val signIn = rememberSignIn()
    val scope = rememberCoroutineScope()
    val post = floor.post
    var asking by remember { mutableStateOf<String?>(null) }
    fun leave(act: suspend () -> Unit) {
        onClose()
        pocket.act(act)
    }
    if (asking == null) Sheet(onClose, full = true) {
        if (!mine) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.SpaceBetween) {
                for ((key, face) in REACTIONS) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(if (post.my_reaction == key) colors.tealWash else colors.paper)
                            .clickable(role = Role.Button, onClickLabel = key) { onClose(); actions.react(post, key) },
                        Alignment.Center,
                    ) { Words(face, style = Type.title.copy(fontSize = 21.sp)) }
                }
            }
            Rule(Modifier.padding(vertical = 6.dp))
        }
        SheetItem("回复", { onClose(); actions.reply(post) }, Icons.Reply)
        if (!mine) SheetItem(if (post.my_boost == null) "发表短评" else "修改短评", { signIn.then { asking = "boost" } }, Icons.Bubble, note = "不超过 16 个字，显示在本层下方")
        SheetItem("复制", { onClose(); copy(floor.blocks.plain()) }, Icons.Copy)
        SheetItem("选择文字", { asking = "select" }, Icons.Quote)
        SheetItem("复制本层链接", { onClose(); copy("${BuildConfig.FORUM}/t/${post.thread_id}?floor=${post.floor}") }, Icons.Link)
        if ("accept" in post.can) SheetItem(if (post.accepted) "取消采纳" else "采纳为答案", { onClose(); actions.accept(post) }, Icons.Check)
        if ("edit" in post.can) SheetItem("编辑", { asking = "edit" }, Icons.Edit)
        if ("delete" in post.can || post.floor == 1 && "delete" in thread?.can.orEmpty()) SheetItem(if (post.floor == 1) "删除帖子" else "删除", { asking = "delete" }, Icons.Trash, danger = true)
        if (!mine) SheetItem("举报", { signIn.then { asking = "report" } }, Icons.Flag)
        if (post.via == "qq") {
            SheetItem(if (post.my_archive_flag == true) "撤回收录反馈" else "反馈收录有误", { signIn.then { leave { pocket.threads.flagArchive(post, post.my_archive_flag != true); pocket.say(if (post.my_archive_flag == true) "已撤回反馈" else "已反馈收录有误") } } }, Icons.Flag, note = "本层由群聊收录，内容或作者有误时可反馈")
        }
    }
    when (asking) {
        "delete" -> Ask(if (post.floor == 1) "删除这个帖子？" else "删除这条回复？", "删除", { leave { pocket.threads.delete(post); onRefresh() } }, onClose, danger = true)
        "boost" -> Typing("短评", "不超过 16 个字", post.my_boost.orEmpty(), 16, onClose, extra = if (post.my_boost != null) "删除短评" to { leave { pocket.threads.boost(post, null) } } else null) { leave { pocket.threads.boost(post, it) } }
        "report" -> Typing("举报", "请说明原因", "", 200, onClose) { leave { pocket.threads.report(post, it); pocket.say("举报已提交，版主会尽快处理") } }
        "select" -> AlertDialog(
            onClose, { TextButton(onClose) { Words("关闭", style = Type.button, color = colors.teal) } }, containerColor = colors.paper,
            text = { SelectionContainer(Modifier.verticalScroll(rememberScrollState())) { Words(floor.blocks.plain()) } },
        )
        "edit" -> EditFloor(post, onClose)
    }
}

/** The whole screen to change a floor on. What is typed is kept until it is saved or given up. */
@OptIn(FlowPreview::class)
@Composable
private fun EditFloor(post: Post, onClose: () -> Unit) {
    val paper = rememberPaper("change ${post.id}") { ChangePaper(it, post) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(paper.done) {
        if (!paper.done) return@LaunchedEffect
        paper.done = false
        onClose()
    }
    fun leave() = if (paper.changed && !paper.going) leaving = true else onClose()
    Whole(::leave) {
        FullEditor(paper.composer, "编辑第 ${post.floor} 楼", if (paper.going) "正在保存" else "保存", ::leave, paper.said, paper.going || paper.from == null, paper::send)
        if (leaving) Ask("修改尚未保存", "放弃修改", { paper.discard(); onClose() }, { leaving = false }, danger = true, no = "继续编辑")
    }
}

/** A few words asked for in a box of their own. */
@Composable
fun Typing(title: String, hint: String, start: String, most: Int, onClose: () -> Unit, extra: Pair<String, () -> Unit>? = null, onDone: (String) -> Unit) {
    val state = rememberTextFieldState(start)
    val text = state.text.toString()
    // An emoji is one, however many pieces it is written with.
    val length = text.codePointCount(0, text.length)
    AlertDialog(
        onClose, { TextButton({ onDone(text.trim()) }, enabled = text.isNotBlank() && length <= most) { Words("确定", style = Type.button, color = if (text.isNotBlank() && length <= most) colors.teal else colors.soft) } },
        dismissButton = {
            extra?.let { (label, act) -> TextButton(act) { Words(label, style = Type.button, color = colors.clay) } }
            TextButton(onClose) { Words("取消", style = Type.button, color = colors.soft) }
        },
        title = { Words(title, style = Type.title) },
        text = {
            Column {
                Field(state, hint, lines = if (most <= 40) 1 else 4, shape = RoundedCornerShape(16.dp))
                Words("$length / $most", Modifier.padding(top = 4.dp), Type.tiny, if (length > most) colors.clay else colors.soft)
            }
        },
        containerColor = colors.paper,
    )
}

@Composable
fun ThreadMenu(id: Int, thread: ThreadDetail?, onlyAsker: Boolean, onOnlyAsker: (Boolean) -> Unit, onShare: () -> Unit, onJump: (Int) -> Unit, last: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val copy = rememberCopy()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf<String?>(null) }
    val link = thread?.url ?: "${BuildConfig.FORUM}/t/$id"
    when (page) {
        null -> Sheet(onClose, full = true) {
            SheetItem(if (thread?.bookmarked == true) "取消收藏" else "收藏", { signIn.then { pocket.scope.launch { pocket.threads.bookmark(id, thread?.bookmarked != true) } }; onClose() }, if (thread?.bookmarked == true) Icons.StarFilled else Icons.Star)
            SheetItem("提醒", { signIn.then { page = "notify" } }, Icons.Bell, note = LEVELS[thread?.notify_level]?.first)
            SheetItem("只看楼主", { onOnlyAsker(!onlyAsker); onClose() }, Icons.Person, on = onlyAsker)
            SheetItem("按楼层显示", { pocket.choices.change { copy(byFloor = !byFloor) }; onClose() }, Icons.Filter, note = "与网页版相同，逐层排列并显示楼层号", on = choices.byFloor)
            SheetItem("跳转到指定楼层", { page = "jump" }, Icons.Down, note = "共 $last 楼")
            SheetItem("生成图片", onShare, Icons.Image, note = "选择楼层生成一张图片，便于分享到群聊")
            SheetItem("分享", {
                onClose()
                context.share("${thread?.title.orEmpty()}\n$link")
            }, Icons.Share)
            SheetItem("复制链接", { onClose(); copy(link) }, Icons.Link)
            SheetItem("在网页版中查看", { onClose(); navigator.open(Screen.Web(link)) }, Icons.Open)
        }
        "notify" -> Sheet(onClose, "帖子提醒") {
            for ((level, about) in LEVELS) {
                SheetItem(about.first, {
                    onClose()
                    pocket.scope.launch { pocket.threads.notifyLevel(id, level) }
                    if (level == "watching") pocket.asking.value = Kind.THREAD
                }, note = about.second, on = thread?.notify_level == level)
            }
        }
        "jump" -> {
            val state = rememberTextFieldState()
            val floor = state.text.toString().toIntOrNull()?.takeIf { it in 1..last }
            AlertDialog(
                onClose, { TextButton({ floor?.let(onJump) }, enabled = floor != null) { Words("跳转", style = Type.button, color = if (floor != null) colors.teal else colors.soft) } },
                title = { Words("跳转到指定楼层", style = Type.title) }, text = { Field(state, "1 至 $last", keys = KeyboardOptions(keyboardType = KeyboardType.Number)) }, containerColor = colors.paper,
            )
        }
    }
}

private val LEVELS = mapOf(
    "watching" to ("关注" to "有新回复时提醒"),
    "normal" to ("普通" to "回复我、@我时提醒"),
    "muted" to ("静音" to "不接收任何提醒"),
)

/** Drags through a long thread, saying when it is passing. Shown while the list moves. */
@Composable
fun FloorSlider(list: LazyListState, floors: Int, postAt: (Int) -> Post?, now: Long, modifier: Modifier = Modifier) {
    if (floors < 30) return
    val scope = rememberCoroutineScope()
    var held by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val moving by remember { derivedStateOf { list.isScrollInProgress } }
    LaunchedEffect(moving, held) {
        if (moving || held) shown = true else {
            delay(1500)
            shown = false
        }
    }
    BoxWithConstraints(modifier.fillMaxHeight().width(150.dp)) {
        val height = with(LocalDensity.current) { (maxHeight - 56.dp).toPx() }
        var dragged by remember { mutableFloatStateOf(0f) }
        val total by remember { derivedStateOf { list.layoutInfo.totalItemsCount.coerceAtLeast(1) } }
        fun passed() = list.firstVisibleItemIndex / total.toFloat()
        Row(
            Modifier.align(Alignment.TopEnd).offset { IntOffset(0, ((if (held) dragged else passed()) * height).roundToInt()) }.alpha(if (shown) 1f else 0f)
                .draggable(
                    rememberDraggableState { by ->
                        dragged = (dragged + by / height).coerceIn(0f, 1f)
                        scope.launch { list.scrollToItem((dragged * (total - 1)).roundToInt()) }
                    },
                    Orientation.Vertical, enabled = shown,
                    onDragStarted = { dragged = passed(); held = true },
                    onDragStopped = { held = false },
                ).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (held) Passing(list, postAt, now)
            Box(Modifier.size(40.dp, 48.dp), Alignment.CenterEnd) {
                Box(Modifier.padding(end = 4.dp).size(5.dp, 40.dp).background(if (held) colors.teal else colors.soft.copy(alpha = 0.5f), CircleShape))
            }
        }
    }
}

/** The floor under the finger, with a tick when a new day begins. */
@Composable
private fun Passing(list: LazyListState, postAt: (Int) -> Post?, now: Long) {
    val haptics = LocalHapticFeedback.current
    val passing by remember(postAt) { derivedStateOf { postAt(list.firstVisibleItemIndex) } }
    val post = passing ?: return
    LaunchedEffect(post.created_at.beijingDay()) { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    Words(
        "${post.floor} 楼，${moment(post.created_at, now)}",
        Modifier.background(colors.ink, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp), Type.tiny, colors.paper, lines = 1,
    )
}

/** A look at how a thread starts without opening it, with what can be done to it. */
@Composable
fun ThreadPreview(thread: Thread, onClose: () -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val posts by rememberKept(Keys.posts(thread.id))
    LaunchedEffect(thread.id) { pocket.threads.prefetch(listOf(thread)) }
    val floors = remember(posts) { posts?.value?.let { layOut(it.take(8)) } }
    Sheet(onClose, full = true) {
        Words(thread.title, Modifier.padding(horizontal = 22.dp), Type.title)
        Box(Modifier.fillMaxWidth().heightIn(max = 330.dp).padding(vertical = 8.dp).clickable(null, null) { onClose(); navigator.open(Screen.Thread(thread.id, title = thread.title)) }) {
            if (floors == null) Loading(rows = 3)
            else LazyColumn(userScrollEnabled = true) {
                items(floors, key = { it.post.floor }) { floor ->
                    val gone = floor.post.gone()
                    if (gone != null) GoneLine(gone)
                    else Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 3.dp), Arrangement.spacedBy(8.dp)) {
                        Words(floor.post.author.display_name + "：" + floor.blocks.plain(), style = Type.small, lines = 6)
                    }
                }
            }
        }
        Rule()
        SheetItem("打开", { onClose(); navigator.open(Screen.Thread(thread.id, title = thread.title)) }, Icons.Bubble)
        SheetItem("收藏", { onClose(); signIn.then { pocket.bookmark(thread) } }, Icons.Star)
        SheetItem("分享", {
            onClose()
            context.share("${thread.title}\n${BuildConfig.FORUM}/t/${thread.id}")
        }, Icons.Share)
        SheetItem("静音", { onClose(); signIn.then { pocket.scope.launch { pocket.threads.notifyLevel(thread.id, "muted"); pocket.say("已静音，不再接收本帖的提醒") } } }, Icons.EyeOff)
    }
}
