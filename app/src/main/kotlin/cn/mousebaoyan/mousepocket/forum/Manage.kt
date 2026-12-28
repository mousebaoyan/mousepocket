package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.Board
import cn.mousebaoyan.mousepocket.core.BoardRef
import cn.mousebaoyan.mousepocket.core.Boost
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Revision
import cn.mousebaoyan.mousepocket.core.Suggestion
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.isAdmin
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.ref
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSending
import cn.mousebaoyan.mousepocket.ui.rememberSignIn

// What only some may do with a thread and what is in it (docs/experience.md §5.7): whoever the forum says may, for each thing there is.

private val MANAGED = setOf("move", "feature", "lock", "merge", "review")
private val PINS = listOf("不置顶", "在版块内置顶", "全站置顶")

private val ThreadDetail.hasNobodies get() = author_anonymous || anonymous_replies

fun ThreadDetail.isManagedBy(me: Me?) = can.any(MANAGED::contains) || me?.isAdmin == true && hasNobodies

/** The boards someone may write in. */
@Composable
fun BoardSheet(title: String, picked: String?, onClose: () -> Unit, onPick: (Board) -> Unit) {
    val pocket = LocalContext.current.pocket
    val boards by rememberKept(Keys.boards)
    val refresh = rememberRefresh(Unit) { if (!pocket.store.isFresh(Keys.boards, 3600)) pocket.threads.refreshBoards() }
    Sheet(onClose, title) {
        val all = boards?.value ?: return@Sheet Unfetched(refresh)
        for (board in all) if (board.can_post) SheetPick(board.name, board.slug == picked, { onClose(); onPick(board) }, board.description.ifEmpty { null })
    }
}

/** [revealed]: whoever is anonymous in it is shown as who they are; [onReveal] turns that on and off. */
@Composable
fun ManageSheet(thread: ThreadDetail, revealed: Boolean, onReveal: (Boolean) -> Unit, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val me by pocket.account.me.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf<String?>(null) }
    fun may(what: String) = what in thread.can
    /** Done at once, and taken back as easily. */
    fun change(field: String, from: Any, to: Any, said: String) {
        onClose()
        if (from != to) pocket.act {
            pocket.threads.change(thread.id, field to to)
            pocket.say(said, "撤销") { pocket.act { pocket.threads.change(thread.id, field to from) } }
        }
    }
    when (page) {
        null -> Sheet(onClose, "管理帖子") {
            if (may("move")) SheetItem("移动版块", { page = "board" }, Icons.Swap, note = thread.board.name)
            if (may("feature")) {
                SheetItem("置顶", { page = "pin" }, Icons.Pin, note = PINS[thread.pinned])
                SheetItem("精华", { change("featured", thread.featured, !thread.featured, if (thread.featured) "已取消精华" else "已设为精华") }, Icons.Star, on = thread.featured)
            }
            if (may("lock")) SheetItem("锁定", { change("locked", thread.locked, !thread.locked, if (thread.locked) "已解除锁定" else "已锁定") }, Icons.Lock, note = "锁定后仅版主可以回复", on = thread.locked)
            if (may("merge")) SheetItem("合并到其他帖子", { onClose(); navigator.open(Screen.Merge(thread.id, thread.title)) }, Icons.Merge)
            if (me?.isAdmin == true && thread.hasNobodies) SheetItem("显示匿名身份", { onClose(); onReveal(!revealed) }, Icons.Eye, note = "仅在本页对你显示，查看会记入操作日志", on = revealed)
            if (may("review")) ReviewItems(thread.status) { shown ->
                if (!shown) page = "hide" else {
                    onClose()
                    pocket.act { pocket.threads.change(thread.id, "status" to "visible"); pocket.say("已公开") }
                }
            }
        }
        "board" -> BoardSheet("移动到", thread.board.slug, onClose) { change("board", thread.board.slug, it.slug, "已移动到「${it.name}」") }
        "pin" -> Sheet(onClose, "置顶") { PINS.forEachIndexed { i, label -> SheetPick(label, i == thread.pinned, { change("pinned", thread.pinned, i, if (i == 0) "已取消置顶" else "已置顶") }) } }
        "hide" -> HideBox(thread.status, onClose) { reason ->
            onClose()
            pocket.act { pocket.threads.change(thread.id, *listOfNotNull("status" to "hidden", reason.ifEmpty { null }?.let { "reason" to it }).toTypedArray()) }
        }
    }
}

/** What a moderator can do about who sees something, by how that stands: [onShow] with whether others are to. */
@Composable
fun ReviewItems(status: String, onShow: (Boolean) -> Unit) {
    if (status != "visible") SheetItem(if (status == "pending") "通过审核" else "恢复显示", { onShow(true) }, Icons.Check)
    if (status != "hidden") SheetItem(if (status == "pending") "不通过" else "隐藏", { onShow(false) }, Icons.EyeOff, note = "仅作者和版主可见")
}

@Composable
fun HideBox(status: String, onClose: () -> Unit, onHide: (String) -> Unit) =
    Typing(if (status == "pending") "不通过" else "隐藏", "理由，将通知作者（非必填）", "", 200, onClose, optional = true, onDone = onHide)

@Composable
fun ReportBox(onClose: () -> Unit, tell: suspend (String) -> Unit) {
    val pocket = LocalContext.current.pocket
    val sending = rememberSending()
    Typing("举报", "请说明原因", "", 200, onClose, sending = sending) { reason -> sending.go { tell(reason); pocket.say("举报已提交，版主会尽快处理"); onClose() } }
}

/** What can be done about someone else's short remark. */
@Composable
fun RemarkSheet(post: Post, boost: Boost, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    var asking by remember { mutableStateOf<String?>(null) }
    when (asking) {
        null -> Sheet(onClose) {
            PersonRow(boost.user, boost.body, Modifier.padding(horizontal = 14.dp)) { if (!boost.user.anonymous) { onClose(); navigator.open(Screen.User(boost.user.id)) } }
            if ("remove_boosts" in post.can) SheetItem("删除", { asking = "delete" }, Icons.Trash, danger = true)
            else SheetItem("举报", { signIn.then { asking = "report" } }, Icons.Flag)
        }
        "report" -> ReportBox(onClose) { pocket.threads.reportBoost(boost.id, it) }
        "delete" -> Ask("删除这条短评？", "删除", { onClose(); pocket.act { pocket.threads.removeBoost(post.thread_id, post.ref, boost.id) } }, onClose, danger = true)
    }
}

/** People the site names as this opens, each with what is said of them. */
@Composable
fun PeopleSheet(title: String, onClose: () -> Unit, load: suspend () -> List<Pair<Writer, String?>>) {
    val navigator = LocalNavigator.current
    var people by remember { mutableStateOf<List<Pair<Writer, String?>>?>(null) }
    val refresh = rememberRefresh(title) { people = load() }
    Sheet(onClose, title, lazy = true) {
        LazyColumn(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            val all = people
            if (all == null) item("loading") { Unfetched(refresh) } else if (all.isEmpty()) item("none") { Blank("暂无") }
            items(all.orEmpty()) { (user, said) -> PersonRow(user, said) { onClose(); navigator.open(Screen.User(user.id)) } }
        }
    }
}

/** How a floor was before each time it was changed. */
@Composable
fun RevisionsSheet(post: Post, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    var all by remember { mutableStateOf<List<Revision>?>(null) }
    val refresh = rememberRefresh(post.id) { all = pocket.threads.revisions(post) }
    Sheet(onClose, "编辑记录", lazy = true) {
        LazyColumn(contentPadding = PaddingValues(horizontal = 22.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (all == null) item("loading") { Unfetched(refresh) }
            items(all.orEmpty(), { it.rev }) { was ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Words("${was.editor.display_name}，${moment(was.created_at, now())} 修改，修改前为", style = Type.small, color = colors.soft)
                    SelectionContainer {
                        Column(Modifier.fillMaxWidth().background(colors.bubble, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(4.dp)) {
                            was.title?.let { Words(it, style = Type.item) }
                            Words(was.body, style = Type.small)
                        }
                    }
                }
            }
        }
    }
}

/** What someone would have changed of a thread that is under [title], in [board] and has [tags] now. */
@Composable
fun SuggestedChanges(suggestion: Suggestion, title: String, board: BoardRef, tags: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    @Composable
    fun Change(what: String, to: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Words(what, style = Type.small, color = colors.soft)
        Words(to, Modifier.weight(1f), Type.small)
    }
    suggestion.title?.takeIf { it != title }?.let { Change("标题", it) }
    suggestion.board?.takeIf { it.slug != board.slug }?.let { Change("版块", "${board.name} → ${it.name}") }
    suggestion.tags?.let { new -> Change("标签", (new.map { if (it in tags) it else "+$it" } + (tags - new.toSet()).map { "−$it" }).joinToString("  ")) }
    suggestion.reason?.let { Change("理由", it) }
}

/** Asked for by someone who may not do it themselves, for the thread's author or a moderator to decide. */
@Composable
fun SuggestionCard(suggestion: Suggestion, thread: ThreadDetail, now: Long) {
    val pocket = LocalContext.current.pocket
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 5.dp).background(colors.tealWash, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = if ("decide" in thread.can) 8.dp else 14.dp), Arrangement.spacedBy(9.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(suggestion.user, 22.dp)
            Words("${suggestion.user.display_name} 建议修改，${ago(suggestion.created_at, now)}", Modifier.weight(1f), Type.small, colors.soft, lines = 1)
        }
        SuggestedChanges(suggestion, thread.title, thread.board, thread.tags)
        if ("decide" in thread.can) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("同意", { pocket.act { pocket.threads.decide(thread.id, suggestion, true); pocket.say("已照建议修改") } })
            Pill("不同意", { pocket.act { pocket.threads.decide(thread.id, suggestion, false) } }, look = Look.QUIET)
        }
    }
}
