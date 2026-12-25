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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.mousebaoyan.mousepocket.core.Badge
import cn.mousebaoyan.mousepocket.core.BadgeProgress
import cn.mousebaoyan.mousepocket.core.BadgeRef
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberRefresh

private val GROUPS = mapOf(
    "start" to "入门", "likes" to "人气", "answers" to "回答", "activity" to "勤快", "persistence" to "坚持",
    "social" to "交际", "community" to "共建", "coins" to "鼠币", "fun" to "趣味", "limited" to "绝版",
)

/** What badges are made of: how it looks, and what it is called. */
private val METALS = mapOf("gold" to (Tone.GOLD to "金徽章"), "silver" to (Tone.SILVER to "银徽章"), "bronze" to (Tone.BRONZE to "铜徽章"))
private fun metal(tier: String) = METALS[tier] ?: METALS.getValue("bronze")
fun metalOf(tier: String) = metal(tier).second

/** A badge as the forum draws it: a medal in the colour of its metal, or in grey while it isn't won; of a [secret] one only that it is there. */
@Composable
fun Medal(tier: String, size: Dp, modifier: Modifier = Modifier, won: Boolean = true, secret: Boolean = false) {
    val tone = metal(tier).first
    Box(modifier.size(size).background(if (won) tone.ground else colors.card, CircleShape), Alignment.Center) {
        Mark(if (secret) Icons.Lock else Icons.Medal, size * 0.56f, if (won) tone.ink else colors.soft.copy(alpha = 0.5f))
    }
}

/** One with its name, small enough to go with others beside someone. */
@Composable
fun BadgeTag(badge: BadgeRef, ground: Color) = Row(
    Modifier.background(ground, CircleShape).padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Mark(Icons.Medal, 14.dp, metal(badge.tier).first.ink)
    Words(badge.name, style = Type.tiny, lines = 1)
}

/** One in a grid of them, with a word on it under its name. */
@Composable
fun BadgeCell(name: String, tier: String, note: String?, won: Boolean, secret: Boolean, onOpen: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 2.dp, vertical = 8.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
) {
    Medal(tier, 48.dp, won = won, secret = secret)
    Words(name, Modifier.fillMaxWidth(), Type.tiny, if (won) colors.ink else colors.soft, lines = 2, align = TextAlign.Center, weight = FontWeight.Medium)
    note?.let { Words(it, style = Type.tiny.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"), color = colors.soft, lines = 1) }
}

private enum class Which(val label: String) { ALL("全部"), WON("已获得"), OPEN("未获得") }

/** Every badge there is, one's own in colour (docs/experience.md §10.4); [first] is the one that was asked for. */
@Composable
fun BadgesPage(first: Int?) {
    val pocket = LocalContext.current.pocket
    val kept by rememberKept(Keys.badges)
    val refresh = rememberRefresh(Unit) { pocket.store.put(Keys.badges, pocket.forum.get<Items<Badge>>("/badges").items) }
    var which by rememberSaveable { mutableStateOf(Which.ALL) }
    var opened by rememberSaveable { mutableStateOf(first) }
    val all = kept?.value
    val groups = remember(all, which) {
        val some = all.orEmpty().filter { which == Which.ALL || (it.granted > 0) == (which == Which.WON) }
        GROUPS.mapNotNull { (key, label) -> some.filter { it.grouping == key }.takeIf { it.isNotEmpty() }?.let { label to it } }
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("徽章")
        Stale(refresh, kept?.at)
        if (all == null) return@Column Unfetched(refresh)
        val have = all.count { it.granted > 0 }
        LazyVerticalGrid(GridCells.Adaptive(82.dp), Modifier.weight(1f), contentPadding = listPadding(SIDE), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item("head", { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp), Arrangement.spacedBy(10.dp)) {
                    Words("已获得 $have / ${all.size}", style = Type.title)
                    Bar(have / all.size.toFloat())
                    Words("参与讨论、帮助他人即可获得徽章，群里被收录的发言也计入", style = Type.small, color = colors.soft)
                }
            }
            item("which", { GridItemSpan(maxLineSpan) }) { Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp)) { for (one in Which.entries) Chip(one.label, one == which, { which = one }) } }
            if (groups.isEmpty()) item("none", { GridItemSpan(maxLineSpan) }) { Blank(if (which == Which.WON) "暂未获得徽章" else "已获得全部徽章") }
            for ((label, badges) in groups) {
                item(label, { GridItemSpan(maxLineSpan) }) { Heading(label, Modifier.padding(horizontal = 12.dp), top = 10.dp, note = "${badges.count { it.granted > 0 }} / ${badges.size}".takeIf { which == Which.ALL }) }
                items(badges, { it.id }) { badge ->
                    val won = badge.granted > 0
                    val note = if (badge.granted > 1) "×${badge.granted}" else badge.progress?.takeIf { !won && it.have > 0 }?.let { "${it.have.toLong()} / ${it.need.toLong()}" }
                    BadgeCell(badge.name, badge.tier, note, won, badge.hidden && !won) { opened = badge.id }
                }
            }
        }
    }
    all?.find { it.id == opened }?.let { badge ->
        BadgeSheet(badge.name, badge.tier, badge.description, badge.granted, "${badge.granted_count} 人已获得", badge.hidden, badge.progress) { opened = null }
    }
}

/** What a badge is for, and how far one is with it. */
@Composable
fun BadgeSheet(name: String, tier: String, description: String, won: Int, note: String, hidden: Boolean = false, progress: BadgeProgress? = null, onClose: () -> Unit) = Sheet(onClose, full = true) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Medal(tier, 76.dp, won = won > 0, secret = hidden && won == 0)
        Words(name, Modifier.padding(top = 6.dp), Type.title)
        Words(listOfNotNull(metal(tier).second, "隐藏徽章".takeIf { hidden }, if (won > 1) "已获得 $won 次" else if (won == 1) "已获得" else "未获得").joinToString("，"), style = Type.small, color = colors.soft)
        Words(description, Modifier.padding(top = 4.dp), align = TextAlign.Center)
        if (won == 0) progress?.let {
            Bar((it.have / it.need.coerceAtLeast(1.0)).toFloat(), Modifier.padding(top = 8.dp))
            Words("${it.have.toLong()} / ${it.need.toLong()}", style = Type.small.copy(fontFeatureSettings = "tnum"), color = colors.soft)
        }
        Words(note, style = Type.small, color = colors.soft)
    }
}

/** How far something has come. */
@Composable
fun Bar(share: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(5.dp).background(colors.line, CircleShape)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0f, 1f)).background(colors.teal, CircleShape))
    }
}
