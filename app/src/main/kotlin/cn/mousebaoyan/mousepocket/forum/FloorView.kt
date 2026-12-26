package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.REACTIONS
import cn.mousebaoyan.mousepocket.core.Style
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.plain
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Waiting
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Slidable
import cn.mousebaoyan.mousepocket.ui.Slide
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.combinedClickable
import cn.mousebaoyan.mousepocket.ui.said
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/** What can be done to a floor, by the page it is on. */
@Stable
interface FloorActions {
    fun react(post: Post, emoji: String)
    fun menu(floor: Floor)
    fun reply(post: Post)
    fun jump(floor: Int)
    fun conversation(post: Post)
    fun card(writer: Writer)
    fun accept(post: Post)
}

/** Who wrote a floor, towards the thread and whoever reads it, who may have asked. */
data class Standing(val asker: Boolean, val mine: Boolean, val iAsked: Boolean = false)

/** Where someone left off. What follows may have been there then, so it isn't called new. */
@Composable
fun NewLine() {
    Row(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(colors.sun.copy(alpha = 0.55f)))
        Words("上次读到这里", style = Type.tiny, color = colors.clay)
        Box(Modifier.weight(1f).height(1.dp).background(colors.sun.copy(alpha = 0.55f)))
    }
}

/** What a floor that can't be read is, on a line of its own so the numbers still add up. */
fun Post.gone(): String? = when {
    deleted -> "第 $floor 楼已删除"
    members_only -> "第 $floor 楼仅成员可见"
    html == null -> "第 $floor 楼无法查看"
    else -> null
}

@Composable
fun GoneLine(text: String) {
    Words(text, Modifier.fillMaxWidth().padding(vertical = 7.dp), Type.tiny, colors.soft, align = TextAlign.Center)
}

@Composable
private fun Stamp(text: String, strong: Boolean = false) {
    Words(
        text, Modifier.background(if (strong) colors.teal else colors.tealWash, RoundedCornerShape(5.dp)).padding(horizontal = 5.dp),
        Type.tiny.copy(fontSize = 10.sp), if (strong) colors.onTeal else colors.teal, weight = FontWeight.SemiBold,
    )
}

fun roleName(writer: Writer): String? = when (writer.role) {
    "moderator" -> "版主"
    "admin" -> "管理员"
    "owner" -> "站长"
    "bot" -> "bot"
    else -> null
}

/** What someone answered, in a bubble as in a chat, one's own on the right. Tapped, it says to the minute when. */
@Composable
fun ChatFloor(floor: Floor, standing: Standing, lit: Boolean, actions: FloorActions, modifier: Modifier = Modifier) {
    val post = floor.post
    var exact by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val like = {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        actions.react(post, "heart")
    }
    Slidable(Slide("回复", Icons.Reply) { actions.reply(post) }, modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = if (standing.mine) EDGE + FACE else EDGE, end = EDGE, top = if (floor.follows) 4.dp else 12.dp),
            Arrangement.spacedBy(9.dp, if (standing.mine) Alignment.End else Alignment.Start),
        ) {
            if (!standing.mine) {
                if (floor.follows) Spacer(Modifier.width(FACE))
                else Avatar(post.author, FACE, Modifier.clip(CircleShape).clickable(onClickLabel = "资料卡") { actions.card(post.author) }, seed = post.thread_id)
            }
            Column(Modifier.widthIn(max = if (floor.wide) 620.dp else 300.dp).weight(1f, fill = false), horizontalAlignment = if (standing.mine) Alignment.End else Alignment.Start) {
                if (!floor.follows || exact) Row(Modifier.padding(bottom = 3.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    if (!standing.mine && !floor.follows) {
                        Words(post.author.display_name, Modifier.weight(1f, fill = false), Type.tiny, colors.soft, lines = 1)
                        if (standing.asker) Stamp("楼主", strong = true)
                        roleName(post.author)?.let { Stamp(it) }
                    }
                    val at = if (exact) moment(post.created_at, now()) else if (floor.timed) ago(post.created_at, now()) else null
                    Words(listOfNotNull("${post.floor} 楼", at).joinToString("  "), style = Type.tiny.copy(fontSize = 11.sp), color = colors.soft.copy(alpha = 0.75f), lines = 1)
                }
                val first = if (floor.follows) 16.dp else 5.dp
                val shape = if (standing.mine) RoundedCornerShape(16.dp, first, 16.dp, 16.dp) else RoundedCornerShape(first, 16.dp, 16.dp, 16.dp)
                // Pictures alone need nothing around them.
                val bare = !floor.quotes && floor.blocks.all { it is Block.Image }
                val back by animateColorAsState(if (lit) colors.clayWash else if (bare) colors.paper else if (standing.mine) colors.tealWash else colors.bubble, label = "lit")
                CompositionLocalProvider(LocalInset provides colors.paper, LocalHold provides { actions.menu(floor) }) {
                    Column(
                        Modifier.clip(shape).background(back)
                            .combinedClickable(onDoubleClick = like, onLongClick = { actions.menu(floor) }, onLongClickLabel = "更多") { exact = !exact }
                            .spokenAs(floor, standing, actions, like)
                            .then(if (bare) Modifier else Modifier.padding(horizontal = 13.dp, vertical = if (floor.wide) 11.dp else 8.dp)),
                    ) {
                        if (floor.quotes) QuoteLine(floor, actions, Modifier.padding(bottom = 4.dp))
                        BodyView(floor.blocks, spacing = if (floor.wide) 9 else 6)
                    }
                }
                Under(floor, actions, Modifier.offset(y = (-5).dp).padding(horizontal = 8.dp))
                Said(post, standing, actions)
            }
        }
    }
}

private val FACE = 34.dp

/** Whom it answers and what they said; the arrow shows the whole of what those two said. */
@Composable
private fun QuoteLine(floor: Floor, actions: FloorActions, modifier: Modifier = Modifier) {
    val to = floor.post.reply_to ?: return
    val line = colors.teal
    Row(
        // Held, it is as any other place on the bubble.
        modifier.combinedClickable(shows = false, onClickLabel = "跳转到第 ${to.floor} 楼", onLongClickLabel = "更多", onLongClick = { actions.menu(floor) }) { actions.jump(to.floor) }.drawBehind { drawRect(line, size = Size(2.dp.toPx(), size.height)) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Words("回复 ${to.author.display_name}", Modifier.weight(1f, fill = false).padding(start = 9.dp, end = 4.dp), Type.tiny, colors.soft, lines = 1)
        Words(
            "对话", Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "查看对话") { actions.conversation(floor.post) }.padding(horizontal = 8.dp, vertical = 5.dp),
            Type.tiny, colors.teal, weight = FontWeight.Medium,
        )
    }
}

/** Reactions, answers further down and short remarks, on the edge of the bubble. */
@Composable
private fun Under(floor: Floor, actions: FloorActions, modifier: Modifier = Modifier) {
    val post = floor.post
    val counts = REACTIONS.keys.mapNotNull { key -> post.reactions[key]?.takeIf { it > 0 }?.let { key to it } }
    if (counts.isEmpty() && floor.answers == 0 && post.boosts.isEmpty() && post.my_boost == null) return
    FlowRow(modifier, Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
        @Composable
        fun Small(text: String, color: Color, edge: Color, role: Role, label: String? = null, onClick: () -> Unit) = Words(
            text, Modifier.clip(CircleShape).background(colors.paper).border(1.dp, edge, CircleShape).clickable(role = role, onClickLabel = label, onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp),
            Type.tiny, color,
        )
        for ((key, count) in counts) {
            val mine = post.my_reaction == key
            Small("${REACTIONS[key]} $count", if (mine) colors.clay else colors.soft, if (mine) colors.sun else colors.line, Role.Checkbox) { actions.react(post, key) }
        }
        if (floor.answers > 0) Small("${floor.answers} 条回复", colors.teal, colors.line, Role.Button, "查看对话") { actions.conversation(post) }
        val mine = post.my_boost
        val others = post.boosts.filter { mine == null || it.body != mine }
        for (boost in others) Remark(boost.user, boost.body)
        if (mine != null) Remark(null, mine)
        val more = post.boost_count - post.boosts.size
        if (more > 0) Words("还有 $more 条短评", Modifier.padding(2.dp), Type.tiny, colors.soft)
    }
}

/** Names here are often longer than what was said, so a face stands for them; null is oneself. */
@Composable
private fun Remark(who: Writer?, text: String) {
    Row(
        Modifier.clip(CircleShape).background(colors.paper).border(1.dp, if (who == null) colors.sun else colors.line, CircleShape)
            .padding(start = if (who == null) 9.dp else 3.dp, end = 9.dp, top = 2.dp, bottom = 2.dp).said("${who?.display_name ?: "我"}：$text"),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        who?.let { Avatar(it, 17.dp) }
        Words(text, style = Type.tiny, color = if (who == null) colors.clay else colors.soft, lines = 1)
    }
}

/** Whether it answered the question, or could. */
@Composable
private fun Said(post: Post, standing: Standing, actions: FloorActions) {
    if (post.status == "pending") Words("待审核，通过后他人可见", style = Type.tiny, color = colors.clay)
    if (post.accepted) {
        Row(Modifier.padding(vertical = 2.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Mark(Icons.Check, 15.dp, colors.teal)
            Words("已采纳", style = Type.tiny, color = colors.teal, weight = FontWeight.SemiBold)
        }
    }
    if (standing.iAsked && "accept" in post.can) TextAction(if (post.accepted) "取消采纳" else "采纳", { actions.accept(post) }, color = if (post.accepted) colors.soft else colors.teal)
}

/** The post a thread is about, or any floor where they go one under another with their [numbered] floors: the whole width, under its author's name. */
@Composable
fun ArticleFloor(floor: Floor, standing: Standing, lit: Boolean, actions: FloorActions, modifier: Modifier = Modifier, numbered: Boolean = false) {
    val post = floor.post
    val back by animateColorAsState(if (lit) colors.clayWash else colors.paper, label = "lit")
    Column(
        modifier.fillMaxWidth().background(back)
            .combinedClickable(shows = false, onLongClick = { actions.menu(floor) }, onLongClickLabel = "更多", onDoubleClick = { actions.react(post, "heart") })
            .semantics { customActions = listOf(CustomAccessibilityAction("赞") { actions.react(post, "heart"); true }, CustomAccessibilityAction("回复") { actions.reply(post); true }) }
            .padding(top = 12.dp),
    ) {
        val at = moment(post.created_at, now()) + if (post.edited_at != null) "，已编辑" else ""
        Byline(post.author, at, Modifier.clickable(shows = false, onClickLabel = "资料卡") { actions.card(post.author) }, post.thread_id, standing.asker) {
            if (numbered) Words("${post.floor} 楼", style = Type.tiny, color = colors.soft)
        }
        Column(Modifier.padding(horizontal = EDGE).padding(top = 11.dp), Arrangement.spacedBy(10.dp)) {
            if (post.reply_to != null) QuoteLine(floor, actions)
            CompositionLocalProvider(LocalHold provides { actions.menu(floor) }) { BodyView(floor.blocks) }
            Said(post, standing, actions)
        }
        Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Under(floor, actions, Modifier.padding(vertical = 8.dp)) }
            Tap(Icons.Heart, "赞", { actions.react(post, "heart") }, color = if (post.my_reaction == "heart") colors.clay else colors.soft, size = 20.dp)
            Tap(Icons.Reply, "回复", { actions.reply(post) }, color = colors.soft, size = 20.dp)
            Tap(Icons.More, "更多", { actions.menu(floor) }, color = colors.soft, size = 20.dp)
        }
    }
}

/** Who wrote something, and [at] when. */
@Composable
fun Byline(writer: Writer, at: String, modifier: Modifier = Modifier, seed: Int = 0, asker: Boolean = false, trail: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(horizontal = EDGE).then(modifier), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Avatar(writer, 38.dp, seed = seed)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(writer.display_name, Modifier.weight(1f, fill = false), Type.small.copy(fontSize = 14.sp), weight = FontWeight.SemiBold, lines = 1)
                if (asker) Stamp("楼主", strong = true)
                roleName(writer)?.let { Stamp(it) }
                if (!writer.anonymous && writer.role != "bot") Stamp("L${writer.level}")
            }
            Words(at, style = Type.tiny, color = colors.soft)
        }
        trail()
    }

/** A reply not in the thread yet. */
@Composable
fun UnsentFloor(waiting: Waiting, signedIn: Boolean, onTap: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val (text, pictures) = remember(waiting.write) { splitPictures(waiting.write.markdown()) }
    val error = waiting.error
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 5.dp).clickable(shows = false, enabled = error != null, onClick = onTap), Arrangement.spacedBy(3.dp), Alignment.End) {
        if (text.isNotEmpty()) Words(
            text, Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp, 5.dp, 16.dp, 16.dp)).background(colors.tealWash).padding(horizontal = 13.dp, vertical = 8.dp),
            color = colors.soft,
        )
        for (picture in pictures) AsyncImage(
            pocket.pictures.source(picture), "图片", Modifier.size(120.dp).clip(RoundedCornerShape(12.dp)).background(colors.bubble), alpha = 0.6f, contentScale = ContentScale.Crop,
        )
        val waits by produceState(false) { delay(4000); value = true }
        Words(
            if (error != null) "发送失败：$error。点击处理" else if (!signedIn) "登录后自动发送" else if (waits) "联网后自动发送" else "正在发送",
            style = Type.tiny, color = if (error != null) colors.red else colors.soft,
        )
    }
}

/** To a screen reader a bubble says who and to whom as well; a tap opens what a long press does, which says when, too. */
private fun Modifier.spokenAs(floor: Floor, standing: Standing, actions: FloorActions, like: () -> Unit) = semantics {
    // Links inside are only offered while the words are the text's own.
    if (floor.blocks.none { it.hasLinks() }) contentDescription = floor.spoken(standing)
    onClick("更多") { actions.menu(floor); true }
    customActions = listOf(CustomAccessibilityAction("赞") { like(); true })
}

private fun Block.hasLinks() = this is Block.Image || this is Block.Paragraph && text.spans.any { it.style is Style.Link || it.style is Style.Mention }

private fun Floor.spoken(standing: Standing): String = buildString {
    append(if (standing.mine) "我" else post.author.display_name)
    if (standing.asker) append("，楼主")
    if (timed) append("，${ago(post.created_at, now())}")
    if (quotes) append("，回复 ${post.reply_to?.author?.display_name}")
    append("：").append(blocks.plain())
    if (post.like_count > 0) append("，${post.like_count} 个赞")
}
