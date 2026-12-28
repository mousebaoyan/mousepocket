package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.LevelItem
import cn.mousebaoyan.mousepocket.core.LevelProgress
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.isStaff
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.RootBar
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tick
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Turning
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.update.Update

/** 我的 (docs/experience.md §10). */
@Composable
fun MePage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val user by rememberKept(Keys.user(me?.id ?: 0))
    val level by rememberKept(Keys.level)
    val update by pocket.updates.state.collectAsStateWithLifecycle()
    rememberRefresh(me?.id) {
        val id = me?.id ?: return@rememberRefresh
        pocket.account.refresh()
        pocket.people.open(id)
        pocket.store.take(ask = { pocket.forum.get<LevelProgress>("/users/$id/level") }) { put(Keys.level, it) }
        pocket.moderation.refresh()
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        RootBar("我的") { Tap(Icons.Gear, if (update is Update.None) "设置" else "设置，有新版本", { navigator.open(Screen.Settings()) }, size = 24.dp, dot = update !is Update.None) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            val mine = me
            if (mine == null) Card {
                Cell(space = 12.dp) {
                    Mouse(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), 72.dp)
                    Words("登录后可以查看全部讨论、回复和记录报名进度", Modifier.fillMaxWidth(), Type.small, colors.soft, align = TextAlign.Center)
                    Pill("登录", { signIn.then {} }, Modifier.fillMaxWidth(), wide = true)
                }
            } else {
                Card {
                    Portrait(user?.value, mine.display_name, mine.avatar_url, mine.id, standingOf(mine.level, mine.role, user?.value?.title.orEmpty()), Modifier.cell(), onFigure = { navigator.openFigure(mine.id, it) }) { navigator.open(Screen.User(mine.id)) }
                    LevelBar(level?.value)
                }
                Card(title = "我的内容") {
                    Go("帖子和回复", { navigator.open(Screen.Threads("帖子和回复", view = "posted")) }, Icons.Bubble, note = "${mine.counts.posted}")
                    Go("收藏", { navigator.open(Screen.Threads("收藏", view = "bookmarked")) }, Icons.Star, Tone.SUN, "${mine.counts.bookmarked}")
                    Go("已读", { navigator.open(Screen.Threads("已读", view = "read")) }, Icons.Eye, Tone.SKY, "${mine.counts.read}")
                    Go("草稿", { navigator.open(Screen.Drafts) }, Icons.Draft, Tone.PLUM)
                }
                Card(title = "关注和收获") {
                    Go("关注的学院", { navigator.open(Screen.Follows) }, Icons.Cap)
                    Go("关注的人", { navigator.open(Screen.Relations(mine.id)) }, Icons.Person, Tone.SKY, user?.value?.stats?.following?.takeIf { it > 0 }?.toString())
                    Go("徽章", { navigator.open(Screen.Badges()) }, Icons.Medal, Tone.SUN, "${mine.counts.badges}")
                    Go("鼠币", { navigator.open(Screen.Coins) }, Icons.Coin, Tone.ROSE, "${mine.coins}")
                }
            }
            Card(title = "更多") {
                val clock by rememberKept(Keys.clockMe)
                val left by pocket.moderation.left.collectAsStateWithLifecycle()
                if (mine?.isStaff == true || mine != null && clock?.value?.can?.edit == true) Go("管理", { navigator.open(Screen.Duties) }, Icons.Shield, note = if (left.count > 0) "${left.count} 项待处理" else null, noteColor = colors.clay)
                Go("保研资料", { navigator.open(Screen.Library()) }, Icons.Book, about = "经验、直播、资源和问答")
                Go("反馈建议", { signIn.then { navigator.open(Screen.Write(board = "feedback", kind = "discussion", body = "\n\n—\n鼠兜 ${BuildConfig.VERSION_NAME}，${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}，Android ${android.os.Build.VERSION.RELEASE}")) } }, Icons.Edit, Tone.PLUM)
            }
        }
    }
}

/** How far to the next level, each thing it takes a bar of its own. */
@Composable
private fun LevelBar(progress: LevelProgress?) {
    val next = progress?.next ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    val done = next.items.count { it.have >= it.need }
    Column(Modifier.cell()) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "收起" else "查看升级条件") { open = !open }.padding(horizontal = EDGE, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Words(if (next.level == progress.level) "保持 L${next.level}" else "升到 L${next.level}", style = Type.small, weight = FontWeight.Medium)
                    Words(next.days?.let { "按最近 $it 天计算" }.orEmpty(), Modifier.weight(1f), Type.small, colors.soft, lines = 1)
                    Words("$done / ${next.items.size} 项", style = Type.small, color = colors.soft)
                }
                Bar(done / next.items.size.coerceAtLeast(1).toFloat())
            }
            Turning(open)
        }
        Folds(open) {
            Column(Modifier.padding(horizontal = EDGE).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
                for (item in next.items) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tick(item.have >= item.need, size = 18.dp)
                    Words(item.label, Modifier.weight(1f), Type.small)
                    Words(item.amount(), style = Type.small.copy(fontFeatureSettings = "tnum"), color = if (item.have >= item.need) colors.teal else colors.soft)
                }
            }
        }
    }
}

/** Reading time comes in seconds, which nobody counts in. */
private fun LevelItem.amount(): String {
    fun text(n: Double) = if (key.contains("second") || label.contains("时间")) "${(n / 60).toInt()} 分钟" else if (n == n.toLong().toDouble()) "${n.toLong()}" else "$n"
    return "${text(have)} / ${text(need)}"
}
