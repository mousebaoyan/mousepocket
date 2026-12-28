package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.REACTIONS
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.plain
import cn.mousebaoyan.mousepocket.core.ref
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Edit
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.AskBox
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Loading
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Say
import cn.mousebaoyan.mousepocket.ui.Sending
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.Still
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Whole
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberCopy
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberSending
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.screen
import cn.mousebaoyan.mousepocket.ui.share
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Which floor it is and when it was said, and what can be done to it: reactions to tap at once, the rest under them. */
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
    if (asking == null) Sheet(onClose) {
        Words("${post.floor} 楼，${moment(post.created_at, now())}", Modifier.padding(horizontal = 22.dp).padding(bottom = 8.dp), Type.small, colors.soft)
        if (!mine) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.SpaceBetween) {
                for ((key, face) in REACTIONS) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(if (post.my_reaction == key) colors.tealWash else colors.paper)
                            .clickable(role = Role.Button, onClickLabel = key) { onClose(); actions.react(post, key) },
                        Alignment.Center,
                    ) { Emoji(face, 21.dp) }
                }
            }
            Rule(Modifier.padding(vertical = 6.dp))
        }
        SheetItem("回复", { onClose(); actions.reply(post) }, Icons.Reply)
        if (!mine) SheetItem(if (post.my_boost == null) "发表短评" else "修改短评", { signIn.then { asking = "boost" } }, Icons.Bubble, note = "不超过 16 个字")
        SheetItem("复制", { onClose(); copy(floor.blocks.plain()) }, Icons.Copy)
        SheetItem("选择文字", { asking = "select" }, Icons.Quote)
        if (post.reactions.values.any { it > 0 }) SheetItem("表情回应", { asking = "reactions" }, Icons.Smile, note = "${post.reactions.values.sum()} 个")
        SheetItem("复制本层链接", { onClose(); copy("${BuildConfig.FORUM}/t/${post.thread_id}?floor=${post.floor}") }, Icons.Link)
        if ("accept" in post.can) SheetItem(if (post.accepted) "取消采纳" else "采纳为答案", { onClose(); actions.accept(post) }, Icons.Check)
        if ("edit" in post.can) SheetItem("编辑", { asking = "edit" }, Icons.Edit)
        if ("history" in post.can && post.edited_at != null) SheetItem("编辑记录", { asking = "history" }, Icons.Clock)
        if ("review" in post.can) ReviewItems(post.status) { shown -> if (shown) leave { pocket.threads.show(post.thread_id, post.ref, true) } else asking = "hide" }
        if ("delete" in post.can || post.floor == 1 && "delete" in thread?.can.orEmpty()) SheetItem(if (post.floor == 1) "删除帖子" else "删除", { asking = "delete" }, Icons.Trash, danger = true)
        // Whoever may put it away themselves has nobody to ask.
        if (!mine && "review" !in post.can) SheetItem("举报", { signIn.then { asking = "report" } }, Icons.Flag)
        if (post.via == "qq") {
            SheetItem(if (post.my_archive_flag == true) "撤回收录反馈" else "反馈收录有误", { signIn.then { leave { pocket.threads.flagArchive(post, post.my_archive_flag != true); pocket.say(if (post.my_archive_flag == true) "已撤回反馈" else "已反馈收录有误") } } }, Icons.Flag, note = "内容或作者有误时反馈")
        }
    }
    when (asking) {
        "delete" -> Ask(if (post.floor == 1) "删除这个帖子？" else "删除这条回复？", "删除", { leave { pocket.threads.delete(post); onRefresh() } }, onClose, danger = true)
        "boost" -> Typing("短评", "不超过 16 个字", post.my_boost.orEmpty(), 16, onClose, emoji = true, extra = if (post.my_boost != null) "删除短评" to { leave { pocket.threads.boost(post, null) } } else null) { leave { pocket.threads.boost(post, it) } }
        "report" -> ReportBox(onClose) { pocket.threads.report(post, it) }
        "hide" -> HideBox(post.status, onClose) { reason -> leave { pocket.threads.show(post.thread_id, post.ref, false, reason) } }
        "history" -> RevisionsSheet(post, onClose)
        "reactions" -> PeopleSheet("表情回应", onClose) { pocket.threads.reactions(post).map { it.user to REACTIONS[it.emoji] } }
        "select" -> AskBox(onClose, { Say("关闭", onClose) }) { SelectionContainer { Words(floor.blocks.plain()) } }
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
        FullEditor(paper.composer, if (paper.going) "正在保存" else "保存", ::leave, about = "编辑第 ${post.floor} 楼", error = paper.said, busy = paper.going || paper.from == null, onSend = paper::send)
        if (leaving) Ask("修改尚未保存", "放弃修改", { paper.discard(); onClose() }, { leaving = false }, danger = true, no = "继续编辑")
    }
}

/** A few words asked for in a box of their own. */
@Composable
fun Typing(
    title: String, hint: String, start: String, most: Int, onClose: () -> Unit, extra: Pair<String, () -> Unit>? = null, sending: Sending? = null,
    optional: Boolean = false, emoji: Boolean = false, onDone: (String) -> Unit,
) {
    val state = rememberTextFieldState(start)
    val text = state.text.toString()
    // An emoji is one, however many pieces it is written with.
    val length = text.codePointCount(0, text.length)
    val ready = (optional || text.isNotBlank()) && length <= most && sending?.busy != true
    AskBox(onClose, {
        extra?.let { (label, act) -> Say(label, act, colors.clay) }
        Say("取消", onClose, colors.soft)
        Say(if (sending?.busy == true) "正在提交" else "确定", { onDone(text.trim()) }, enabled = ready)
    }, title) {
        Still(sending?.busy == true) { Field(state, hint, lines = if (most <= 40) 1 else 4, shape = RoundedCornerShape(16.dp)) }
        if (emoji) SomeFaces(state)
        Words("$length / $most", Modifier.padding(top = 4.dp), Type.tiny, if (length > most) colors.clay else colors.soft)
        sending?.error?.let { Words(it, Modifier.padding(top = 4.dp), Type.small, colors.red) }
    }
}

@Composable
fun ThreadMenu(id: Int, thread: ThreadDetail?, onlyAsker: Boolean, onOnlyAsker: (Boolean) -> Unit, onShare: () -> Unit, onJump: (Int) -> Unit, onManage: () -> Unit, last: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val signIn = rememberSignIn()
    val copy = rememberCopy()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf<String?>(null) }
    val link = thread?.url ?: "${BuildConfig.FORUM}/t/$id"
    val can = thread?.can.orEmpty()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    when (page) {
        null -> Sheet(onClose) {
            SheetItem(if (thread?.bookmarked == true) "取消收藏" else "收藏", { signIn.then { pocket.scope.launch { pocket.threads.bookmark(id, thread?.bookmarked != true) } }; onClose() }, if (thread?.bookmarked == true) Icons.StarFilled else Icons.Star)
            SheetItem("提醒", { signIn.then { page = "notify" } }, Icons.Bell, note = LEVELS[thread?.notify_level]?.first)
            SheetItem("只看楼主", { onOnlyAsker(!onlyAsker); onClose() }, Icons.Person, on = onlyAsker)
            SheetItem("按楼层显示", { pocket.choices.change { copy(byFloor = !byFloor) }; onClose() }, Icons.Filter, note = "逐层排列，不使用气泡", on = choices.byFloor)
            SheetItem("跳转到指定楼层", { page = "jump" }, Icons.Down, note = "共 $last 楼")
            if ("edit" in can) SheetItem("修改标题和标签", { page = "title" }, Icons.Edit)
            else if ("suggest" in can) SheetItem("建议修改", { page = "title" }, Icons.Edit, note = "标题、版块或标签，楼主或版主同意后生效")
            if (thread?.isManagedBy(me) == true) SheetItem("管理", onManage, Icons.Shield)
            SheetItem("生成图片", onShare, Icons.Image, note = "选择楼层，生成图片")
            SheetItem("分享", {
                onClose()
                context.share("${thread?.title.orEmpty()}\n$link")
            }, Icons.Share)
            SheetItem("复制链接", { onClose(); copy(link) }, Icons.Link)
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
        "title" -> thread?.let { TitleSheet(it, asks = "edit" !in can, onClose) }
        "jump" -> {
            val state = rememberTextFieldState()
            val floor = state.text.toString().toIntOrNull()?.takeIf { it in 1..last }
            AskBox(onClose, { Say("跳转", { floor?.let(onJump) }, enabled = floor != null) }, "跳转到指定楼层") { Field(state, "1 至 $last", keys = KeyboardOptions(keyboardType = KeyboardType.Number)) }
        }
    }
}

/** What a thread goes by in lists, for whoever may change it, or [asks] to have it changed. */
@Composable
private fun TitleSheet(thread: ThreadDetail, asks: Boolean, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val all by rememberKept(Keys.tags)
    val boards by rememberKept(Keys.boards)
    var board by remember { mutableStateOf(thread.board.slug) }
    var boarding by remember { mutableStateOf(false) }
    val reason = rememberTextFieldState()
    val typed = rememberTextFieldState(thread.title)
    val title = typed.text.toString().trim()
    var tags by remember { mutableStateOf(thread.tags) }
    var tagging by remember { mutableStateOf(false) }
    val sending = rememberSending()
    val change = listOfNotNull(
        ("title" to title).takeIf { title != thread.title }, ("tags" to tags).takeIf { tags != thread.tags }, ("board" to board).takeIf { board != thread.board.slug },
    ).toTypedArray<Pair<String, Any?>>()
    Sheet(onClose, if (asks) "建议修改" else "修改标题和标签", foot = {
        sending.error?.let { Words(it, Modifier.padding(bottom = 10.dp), Type.small, colors.red) }
        Pill(if (sending.busy) "正在提交" else if (asks) "提交建议" else "保存", {
            sending.go {
                if (asks) pocket.threads.suggest(thread.id, *change, *listOfNotNull(reason.text.trim().ifEmpty { null }?.let { "reason" to it.toString() }).toTypedArray())
                else pocket.threads.change(thread.id, *change)
                pocket.say(if (asks) "建议已提交，楼主或版主同意后生效" else "标题和标签已保存")
                onClose()
            }
        }, Modifier.fillMaxWidth(), enabled = title.length >= 4 && change.isNotEmpty() && !sending.busy, wide = true)
    }) {
        Still(sending.busy) {
            Column(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(12.dp)) {
                Field(typed, "标题", Modifier.fillMaxWidth(), lines = 3, shape = RoundedCornerShape(16.dp), only = InputTransformation.maxLengthTrim(80))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (asks) Chip(boards?.value?.find { it.slug == board }?.name ?: thread.board.name, board != thread.board.slug, { boarding = true }, icon = Icons.Down)
                    TagChips(tags, { tags = tags - it }) { tagging = true }
                }
                if (asks) Field(reason, "理由（非必填）", Modifier.fillMaxWidth(), lines = 3, shape = RoundedCornerShape(16.dp), only = InputTransformation.maxLengthTrim(100))
            }
        }
    }
    if (boarding) BoardSheet("选择版块", board, { boarding = false }) { board = it.slug }
    if (tagging) TagSheet(all?.value.orEmpty(), tags, { tagging = false }) { tag -> tags = if (tag in tags) tags - tag else tags + tag }
}

private val LEVELS = mapOf(
    "watching" to ("关注" to "有新回复时提醒"),
    "normal" to ("普通" to "回复我、@我时提醒"),
    "muted" to ("静音" to "不接收任何提醒"),
)

/** A look at how a thread starts without opening it, with what can be done to it. */
@Composable
fun ThreadPreview(thread: Thread, onClose: () -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val posts by rememberKept(Keys.posts(thread.id))
    val seen by rememberKept(Keys.seen)
    LaunchedEffect(thread.id) { pocket.threads.look(thread) }
    val floors = remember(posts) { posts?.value?.let { layOut(it.take(8)) } }
    Sheet(onClose) {
        Words(thread.title, Modifier.padding(horizontal = 22.dp), Type.title)
        Box(Modifier.fillMaxWidth().heightIn(max = 330.dp).padding(vertical = 8.dp).clickable(shows = false) { onClose(); navigator.open(thread.screen()) }) {
            if (floors == null) Loading(rows = 3)
            else Column(Modifier.verticalScroll(rememberScrollState())) {
                for (floor in floors) {
                    val gone = floor.post.gone()
                    if (gone != null) GoneLine(gone)
                    else Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 3.dp), Arrangement.spacedBy(8.dp)) {
                        Words(floor.post.author.display_name + "：" + floor.blocks.plain(), style = Type.small, lines = 6)
                    }
                }
            }
        }
        Rule()
        SheetItem("打开", { onClose(); navigator.open(thread.screen()) }, Icons.Bubble)
        SheetItem("收藏", { onClose(); signIn.then { pocket.bookmark(thread) } }, Icons.Star)
        SheetItem("分享", {
            onClose()
            context.share("${thread.title}\n${BuildConfig.FORUM}/t/${thread.id}")
        }, Icons.Share)
        if (!thread.isRead(seen?.value.orEmpty())) SheetItem("标为已读", { onClose(); pocket.scope.launch { pocket.threads.markSeen(thread) } }, Icons.Eye)
        SheetItem("静音", { onClose(); signIn.then { pocket.scope.launch { pocket.threads.notifyLevel(thread.id, "muted"); pocket.say("已静音，不再接收本帖的提醒") } } }, Icons.EyeOff)
    }
}
