package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.Badge
import cn.mousebaoyan.mousepocket.core.CoinEntry
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.paged
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberPages
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.first

private val GROUPS = mapOf(
    "start" to "入门", "likes" to "人气", "answers" to "回答", "activity" to "勤快", "persistence" to "坚持",
    "social" to "交际", "community" to "共建", "coins" to "鼠币", "fun" to "趣味", "limited" to "绝版",
)

/** Every badge there is, one's own in colour; [first] is the one that was asked for. */
@Composable
fun BadgesPage(first: Int?) {
    val pocket = LocalContext.current.pocket
    val kept by rememberKept(Keys.badges)
    val refresh = rememberRefresh(Unit) { pocket.store.put(Keys.badges, pocket.forum.get<Items<Badge>>("/badges").items) }
    val groups = remember(kept) { GROUPS.mapNotNull { (key, label) -> kept?.value?.filter { it.grouping == key }?.takeIf { it.isNotEmpty() }?.let { label to it } } }
    val list = rememberLazyListState()
    LaunchedEffect(groups.isEmpty()) { groups.indexOfFirst { (_, badges) -> badges.any { it.id == first } }.takeIf { it >= 0 }?.let { list.scrollToItem(it + 1) } }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("徽章")
        Stale(refresh, kept?.at)
        val all = kept?.value ?: return@Column Unfetched(refresh)
        LazyColumn(Modifier.weight(1f), list, contentPadding = listPadding()) {
            item("head") {
                val have = all.count { it.granted > 0 }
                Card {
                    Cell(space = 10.dp) {
                        Words("已获得 $have / ${all.size}", style = Type.title)
                        Bar(have / all.size.toFloat())
                        Words("参与讨论、帮助他人即可获得徽章，群里被收录的发言也计入。隐藏徽章获得后显示条件", style = Type.small, color = colors.soft)
                    }
                }
            }
            items(groups, { it.first }) { (label, badges) -> Card(title = label) { for (badge in badges) BadgeRow(badge, badge.id == first) } }
        }
    }
}

@Composable
private fun BadgeRow(badge: Badge, picked: Boolean) {
    val have = badge.granted > 0
    Row(Modifier.fillMaxWidth().cell().background(if (picked) colors.tealWash else Color.Transparent).padding(horizontal = EDGE, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(if (have) Tone.SUN.ground else colors.bubble, CircleShape), Alignment.Center) { Words(MEDALS[badge.tier].orEmpty(), Modifier.alpha(if (have) 1f else 0.35f), Type.title.copy(fontSize = 20.sp)) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Words(badge.name + if (badge.granted > 1) " ×${badge.granted}" else "", style = Type.item, color = if (have) colors.ink else colors.soft, lines = 1)
            Words(badge.description, style = Type.small, color = colors.soft)
            badge.progress?.let { Bar((it.have / it.need.coerceAtLeast(1.0)).toFloat(), Modifier.padding(top = 3.dp)) }
        }
        Words(if (have) "已获得" else "${badge.granted_count} 人获得", style = Type.tiny, color = if (have) colors.teal else colors.soft)
    }
}

/** How far something has come. */
@Composable
fun Bar(share: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(5.dp).background(colors.line, CircleShape)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0f, 1f)).background(colors.teal, CircleShape))
    }
}

private val REASONS = mapOf(
    "check_in" to Triple("签到", Icons.Calendar, Tone.TEAL), "liked" to Triple("获赞", Icons.Heart, Tone.ROSE), "accepted" to Triple("回复被采纳", Icons.Check, Tone.TEAL),
    "bounty" to Triple("回答悬赏", Icons.Trophy, Tone.SUN), "question" to Triple("发布问答帖", Icons.Help, Tone.PLUM), "look" to Triple("兑换装扮", Icons.Pack, Tone.SKY),
)
/** 鼠币: what is left, and where each came from or went. */
@Composable
fun CoinsPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val year = rememberNow().beijingDay().year
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val entries = rememberPages("coins", { "${it.reason} ${it.created_at} ${it.thread?.id}" }) { pocket.forum.get<Page<CoinEntry>>("/me/coins", "cursor" to it) }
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
                Heading("明细", Modifier.padding(horizontal = 24.dp))
            }
            paged(entries, "暂无记录") { entry ->
                val thread = entry.thread
                val (what, icon, tone) = REASONS[entry.reason] ?: Triple("其他", Icons.Coin, Tone.SKY)
                Item(
                    what, onClick = thread?.let { { navigator.open(Screen.Thread(it.id, title = it.title)) } }, about = listOfNotNull(LocalDate.parse(entry.day).text(year), thread?.title).joinToString("，"), aboutLines = 1,
                    lead = { Lead(icon, tone) },
                ) {
                    Words(if (entry.amount > 0) "+${entry.amount}" else "${entry.amount}", style = Type.item.copy(fontFeatureSettings = "tnum"), color = if (entry.amount > 0) colors.teal else colors.soft)
                }
            }
        }
    }
}
