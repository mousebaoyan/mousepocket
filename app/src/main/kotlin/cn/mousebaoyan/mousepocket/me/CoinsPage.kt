package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.mousebaoyan.mousepocket.core.CoinLine
import cn.mousebaoyan.mousepocket.core.CoinPage
import cn.mousebaoyan.mousepocket.core.CoinTotal
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.ThreadRef
import cn.mousebaoyan.mousepocket.core.coinLines
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.PeriodChip
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.rememberPages
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.rememberToday
import cn.mousebaoyan.mousepocket.ui.slice
import cn.mousebaoyan.mousepocket.ui.tail
import java.time.LocalDate

private val REASONS = mapOf("check_in" to "签到", "liked" to "获赞", "accepted" to "回复被采纳", "bounty" to "回答悬赏", "question" to "发布问答帖", "look" to "兑换装扮")

private fun signed(amount: Int) = if (amount > 0) "+$amount" else "−${-amount}"

/** What each reason came to over the period shown, still there on coming back as the entries are. */
private class Totals : ViewModel() {
    var all by mutableStateOf(emptyList<CoinTotal>())
}

/** 鼠币: what is left, and where it came from and went, a line a day (docs/experience.md §10.3). */
@Composable
fun CoinsPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val today = rememberToday()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    val within = period.on(today)
    val only = reason
    val totals = viewModel(key = "coin totals $within ${rememberSignIn().who}") { Totals() }
    val entries = rememberPages("coins $within $only", { "${it.day} ${it.reason} ${it.created_at} ${it.thread?.id}" }) { cursor ->
        val page = pocket.forum.get<CoinPage>("/me/coins", "since" to within.since, "until" to within.until, "reason" to only, "cursor" to cursor)
        totals.all = page.totals
        Page(page.items, page.next_cursor)
    }
    val lines = remember(entries.items) { coinLines(entries.items.orEmpty(), together = only == null) }
    val (came, went) = totals.all.partition { it.amount > 0 }.toList().map { some -> some.sumOf { it.amount } }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("鼠币")
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item("head") {
                Card {
                    Cell {
                        Words("当前余额", style = Type.small, color = colors.soft)
                        Words("${me?.coins ?: 0}", style = Type.hero.copy(fontSize = 34.sp, fontFeatureSettings = "tnum"))
                        Words("签到、获赞、回复被采纳可获得鼠币，发布问答帖消耗 1 鼠币", style = Type.small, color = colors.soft)
                    }
                }
                Heading("明细", Modifier.padding(horizontal = 24.dp), note = listOfNotNull("获得 $came".takeIf { came > 0 }, "支出 ${-went}".takeIf { went < 0 }).joinToString("，").ifEmpty { null })
                // Each says what it came to, and narrows the lines to itself.
                FlowRow(Modifier.padding(horizontal = SIDE + 4.dp).padding(bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
                    PeriodChip(period) { period = it; reason = null }
                    for (total in totals.all) Chip("${REASONS[total.reason] ?: "其他"} ${signed(total.amount)}", total.reason == reason, { reason = if (reason == total.reason) null else total.reason })
                }
            }
            itemsIndexed(lines, key = { _, it -> it.key }) { i, line ->
                if (i >= lines.size - 8) LaunchedEffect(entries.items?.size) { entries.more() }
                Box(Modifier.slice(i == 0, i == lines.lastIndex, whole = lines.getOrNull(i + 1)?.first != false)) { CoinRow(line, today.year) { navigator.open(Screen.Thread(it.id, title = it.title)) } }
            }
            tail(entries, if (period.isAll) "暂无记录" else "所选时间内暂无记录")
        }
    }
}

/** A day's routine in a few words, or one thing by itself. The day is said once. */
@Composable
private fun CoinRow(line: CoinLine, year: Int, onOpen: (ThreadRef) -> Unit) {
    val thread = line.entries.first().thread
    val what = line.since?.let { "签到 ${line.entries.size} 天，${LocalDate.parse(it).text(year)} 起" } ?: line.entries.joinToString("，") { if (it.reason == "liked") "${it.amount} 人点赞" else REASONS[it.reason] ?: "其他" }
    Row(
        Modifier.fillMaxWidth().then(if (thread != null) Modifier.clickable(role = Role.Button) { onOpen(thread) } else Modifier).heightIn(min = 44.dp).padding(horizontal = EDGE, vertical = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Words(if (line.first) LocalDate.parse(line.day).text(year) else "", Modifier.widthIn(min = 68.dp), Type.small.copy(fontFeatureSettings = "tnum"), colors.soft, lines = 1)
        Words(listOfNotNull(what, thread?.title).joinToString("："), Modifier.weight(1f), Type.small, lines = 1)
        Words(signed(line.amount), style = Type.small.copy(fontFeatureSettings = "tnum"), color = if (line.amount > 0) colors.teal else colors.soft, weight = FontWeight.SemiBold)
    }
}
