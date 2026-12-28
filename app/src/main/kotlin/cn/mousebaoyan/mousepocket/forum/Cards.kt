package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Lottery
import cn.mousebaoyan.mousepocket.core.LotteryEntry
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.Poll
import cn.mousebaoyan.mousepocket.core.PollOption
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Ends
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Still
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import kotlin.math.roundToInt

private fun ends(at: Long?, closed: Boolean, now: Long) = when {
    closed -> "已结束"
    at == null -> "不限时间"
    else -> "${timeLeft(at, now)}后截止"
}

/** A vote: bars that can be tapped, and grow to what everyone chose once that may be seen. */
@Composable
fun PollCard(poll: Poll, now: Long, places: List<Place>, canVote: Boolean, canClose: Boolean, voting: Boolean, onVote: (List<Int>) -> Unit, onClose: () -> Unit, onVoters: ((PollOption) -> Unit)? = null) {
    val mine = poll.my_votes.orEmpty()
    var picked by remember(mine) { mutableStateOf(mine) }
    val closed = poll.closed || poll.closes_at?.let { it <= now } == true
    val open = canVote && !closed
    var ending by remember { mutableStateOf(false) }
    if (ending) Ask("提前结束投票？", "结束投票", { ending = false; onClose() }, { ending = false }, "结束后无法再投票", danger = true)
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp).background(colors.bubble, RoundedCornerShape(18.dp)).padding(16.dp), Arrangement.spacedBy(9.dp)) {
        Ends {
            Words(
                (if (poll.preset == "positioning") "保研定位" else if (poll.multiple) "多选" + (poll.max_choices?.let { "，最多 $it 项" } ?: "") else "单选") + if (poll.anonymous) "，匿名投票" else "，实名投票",
                style = Type.section,
            )
            Words("${poll.voter_count} 人已投票，${ends(poll.closes_at, closed, now)}", style = Type.tiny, color = colors.soft)
        }
        // One at a time, as each says all that was picked.
        Still(voting) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = poll.rows
                if (rows == null) {
                    val total = poll.options.sumOf { it.votes ?: 0 }.coerceAtLeast(1)
                    for (option in poll.options) {
                        val on = option.id in picked
                        Choice(option, if (option.votes == null) null else option.votes!! / total.toFloat(), on, open, onVoters.takeIf { !poll.anonymous && (option.votes ?: 0) > 0 }) {
                            if (poll.multiple) picked = if (on) picked - option.id else (picked + option.id).takeLast(poll.max_choices ?: Int.MAX_VALUE)
                            else onVote(if (on) emptyList() else listOf(option.id))
                        }
                    }
                    if (poll.multiple && picked.toSet() != mine.toSet()) Pill(if (picked.isEmpty()) "撤回投票" else "投票（${picked.size} 项）", { onVote(picked) }, wide = true, modifier = Modifier.fillMaxWidth())
                } else {
                    rows.forEachIndexed { index, name ->
                        PositionRow(name, places, poll.options.filter { it.row == index }, mine, open) { option ->
                            val others = mine.filter { id -> poll.options.none { it.id == id && it.row == index } }
                            onVote(if (option.id in mine) others else others + option.id)
                        }
                    }
                }
            }
        }
        if (poll.options.any { it.votes == null } && !closed) Words("投票后可查看结果", style = Type.tiny, color = colors.soft)
        if (canClose && !closed) TextAction("提前结束投票", { ending = true }, color = colors.soft)
    }
}

@Composable
private fun Choice(option: PollOption, share: Float?, on: Boolean, enabled: Boolean, onVoters: ((PollOption) -> Unit)?, onTap: () -> Unit) {
    val grown by animateFloatAsState(share ?: 0f, label = "share")
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(colors.card).then(if (on) Modifier.border(1.5.dp, colors.teal, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onTap),
    ) {
        if (share != null) Box(Modifier.matchParentSize()) { Box(Modifier.fillMaxHeight().fillMaxWidth(grown).background(colors.tealWash)) }
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Words(option.label, Modifier.weight(1f), weight = if (on) FontWeight.SemiBold else null)
            if (on) Mark(Icons.Check, 18.dp, colors.teal, "我的选择")
            if (share != null) Words("${(share * 100).roundToInt()}%", style = Type.small, color = colors.soft)
            if (onVoters != null) TextAction("${option.votes} 人", { onVoters(option) }, to = To.ON)
        }
    }
}

/** How likely one school is: a row of answers, and once given, a bar split by what everyone said. */
@Composable
private fun PositionRow(name: String, places: List<Place>, options: List<PollOption>, mine: List<Int>, open: Boolean, onPick: (PollOption) -> Unit) {
    val school = remember(name, places) { places.find { place -> place.name == name || name.startsWith(place.name) } }
    val counted = options.filter { !it.abstain }
    val total = counted.sumOf { it.votes ?: 0 }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            SchoolLogo(name, school?.school?.logo, 24.dp)
            Words(name, Modifier.weight(1f), weight = FontWeight.Medium, lines = 1)
            if (total > 0) Words("$total 票", style = Type.tiny, color = colors.soft)
        }
        if (total > 0) {
            Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), Arrangement.spacedBy(2.dp)) {
                counted.forEachIndexed { i, option ->
                    val votes by animateFloatAsState((option.votes ?: 0).toFloat(), label = "votes")
                    if (votes > 0f) Box(Modifier.weight(votes).fillMaxHeight().background(scale(i, counted.size)))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (option in options) Answer(option, counted.indexOf(option).takeIf { it >= 0 && total > 0 }?.let { scale(it, counted.size) }, option.id in mine, open) { onPick(option) }
        }
    }
}

/** One answer, with its colour in the bar once there is one; over, only what it got. */
@Composable
private fun Answer(option: PollOption, color: Color?, mine: Boolean, open: Boolean, onPick: () -> Unit) {
    if (!open && !mine && (option.votes ?: 0) == 0) return
    Box(Modifier.heightIn(min = if (open) 48.dp else 28.dp).clickable(shows = false, enabled = open, role = Role.RadioButton, onClick = onPick).semantics { selected = mine }, Alignment.Center) {
        Row(
            Modifier.clip(CircleShape).background(if (mine) colors.tealWash else Color.Transparent).then(if (open && !mine) Modifier.background(colors.card, CircleShape) else Modifier)
                .padding(horizontal = if (open || mine) 12.dp else 0.dp, vertical = if (open) 6.dp else 2.dp),
            Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
        ) {
            color?.let { Box(Modifier.size(8.dp).background(it, CircleShape)) }
            Words(option.label + option.votes?.takeIf { it > 0 }?.let { " $it" }.orEmpty(), style = Type.small, color = if (mine) colors.teal else if (open) colors.ink else colors.soft, weight = if (mine) FontWeight.SemiBold else null, lines = 1)
        }
    }
}

/** From teal, sure, through apricot to clay, unlikely. */
@Composable
private fun scale(index: Int, of: Int): Color {
    val all = listOf(colors.teal, colors.teal.copy(alpha = 0.55f), colors.apricot, colors.sun, colors.clay)
    return all[if (of <= 1) 0 else (index * (all.size - 1f) / (of - 1)).roundToInt()]
}

/** [barred] is why this person can't take part. Before it is one, there are no [onDetails] to see; [onCancel] is for whoever may. */
@Composable
fun LotteryCard(lottery: Lottery, now: Long, barred: String?, onEnter: (Boolean) -> Unit, onUser: (Int) -> Unit, onDetails: (() -> Unit)?, onCancel: (() -> Unit)? = null) {
    var cancelling by remember { mutableStateOf(false) }
    if (cancelling) Ask("取消抽奖？", "取消抽奖", { cancelling = false; onCancel?.invoke() }, { cancelling = false }, "取消后不再开奖，并通知参与的人", danger = true, no = "继续抽奖")
    Column(
        Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp).background(colors.bubble, RoundedCornerShape(18.dp)).padding(16.dp),
        Arrangement.spacedBy(9.dp),
    ) {
        Ends {
            Words(
                when {
                    lottery.cancelled -> "抽奖已取消"
                    lottery.drawn_at != null -> "${moment(lottery.drawn_at!!, now)} 已开奖"
                    else -> "${timeLeft(lottery.draws_at, now)}后开奖"
                },
                style = Type.section, color = if (lottery.drawn_at == null && !lottery.cancelled) colors.clay else colors.soft,
            )
            Words("${lottery.entry_count} 人参与", style = Type.tiny, color = colors.soft)
        }
        for (prize in lottery.prizes) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mark(Icons.Trophy, 19.dp, colors.sun)
                Column(Modifier.weight(1f)) {
                    Words(prize.name + if (prize.winners > 1) "，抽 ${prize.winners} 人" else "")
                    val won = prize.won_by
                    if (won != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (won.isEmpty()) Words("无人中奖", style = Type.small, color = colors.soft)
                            for (winner in won) TextAction(winner.display_name, { onUser(winner.id) })
                        }
                    }
                }
            }
        }
        onDetails?.let { TextAction("参与名单", it, color = colors.soft, to = To.ON) }
        if (lottery.drawn_at == null && !lottery.cancelled) {
            if (lottery.entry == "reply") Words("开奖前回复本帖即可参与" + if (lottery.min_level > 0) "，需要 L${lottery.min_level}" else "", style = Type.small, color = colors.soft)
            else if (barred != null) Words(barred, style = Type.small, color = colors.soft)
            else if (lottery.entered == true) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Mark(Icons.Check, 18.dp, colors.teal)
                Words("已参与", Modifier.weight(1f), color = colors.teal, weight = FontWeight.Medium)
                TextAction("退出抽奖", { onEnter(false) }, color = colors.soft)
            } else Pill("参与抽奖", { onEnter(true) }, Modifier.fillMaxWidth(), wide = true)
            if (onCancel != null) TextAction("取消抽奖", { cancelling = true }, color = colors.soft)
        }
    }
}

/** Who takes part, in the order the draw put them in. */
@Composable
fun DrawSheet(threadId: Int, lottery: Lottery, onUser: (Int) -> Unit, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    var entries by remember { mutableStateOf<List<LotteryEntry>?>(null) }
    val refresh = rememberRefresh(threadId) { if (pocket.account.signedIn()) entries = pocket.forum.get<Items<LotteryEntry>>("/threads/$threadId/lottery/entries").items }
    Sheet(onClose, "参与名单", lazy = true) {
        LazyColumn(contentPadding = PaddingValues(horizontal = 22.dp, vertical = 4.dp)) {
            item("how") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Words("到时间后自动开奖，发起人和管理员均无法干预", style = Type.small, color = colors.soft)
                    Heading("${lottery.entry_count} 人参与", top = 8.dp)
                }
            }
            val all = entries
            if (all == null) item("loading") { if (pocket.signIn.signedIn) Unfetched(refresh) else Words("登录后可查看参与名单", style = Type.small, color = colors.soft) }
            items(all.orEmpty(), { it.user.id }) { (user, prize) ->
                PersonRow(user, prize?.let { lottery.prizes.getOrNull(it) }?.name) { onUser(user.id) }
            }
        }
    }
}

/** Someone, and what is [said] of them. */
@Composable
fun PersonRow(user: Writer, said: String?, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Avatar(user, 32.dp)
        Words(user.display_name, Modifier.weight(1f), lines = 1)
        said?.let { Words(it, style = Type.small, color = colors.clay, weight = FontWeight.Medium, lines = 1) }
    }
