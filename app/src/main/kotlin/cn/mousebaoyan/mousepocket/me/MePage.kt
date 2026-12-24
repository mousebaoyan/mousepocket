package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.UserPost
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.TopicRow
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.RootBar
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tick
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Turning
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
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.screen
import kotlinx.coroutines.launch

/** 我的 (docs/experience.md §10). */
@Composable
fun MePage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val user by rememberKept(Keys.user(me?.id ?: 0))
    val level by rememberKept(Keys.level)
    rememberRefresh(me?.id) {
        val id = me?.id ?: return@rememberRefresh
        pocket.account.refresh()
        pocket.people.open(id)
        pocket.store.take(ask = { pocket.forum.get<LevelProgress>("/users/$id/level") }) { put(Keys.level, it) }
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        RootBar("我的") { Tap(Icons.Gear, "设置", { navigator.open(Screen.Settings()) }, size = 24.dp) }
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
                    Portrait(user?.value, mine.display_name, mine.avatar_url, mine.id, standingOf(mine.level, mine.role, user?.value?.title.orEmpty()), Modifier.cell()) { navigator.open(Screen.User(mine.id)) }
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
                    Go("关注的人", { navigator.open(Screen.Friends) }, Icons.Person, Tone.SKY, user?.value?.stats?.following?.takeIf { it > 0 }?.toString())
                    Go("徽章", { navigator.open(Screen.Badges()) }, Icons.Trophy, Tone.SUN, "${mine.counts.badges}")
                    Go("鼠币", { navigator.open(Screen.Coins) }, Icons.Coin, Tone.ROSE, "${mine.coins}")
                }
            }
            Card(title = "更多") {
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
                    Words("升到 L${next.level}", Modifier.weight(1f), Type.small, weight = FontWeight.Medium)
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

/** Someone else's page, or one's own as others see it. */
@Composable
fun UserPage(id: Int) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val now = rememberNow()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val kept by rememberKept(Keys.user(id))
    var posts by rememberSaveable { mutableStateOf(false) }
    val refresh = rememberRefresh(id) { pocket.people.open(id) }
    val threads = rememberPages("threads $id", { it.id }) { pocket.forum.get<Page<Thread>>("/users/$id/threads", "cursor" to it) }
    val replies = rememberPages("posts $id", { "post ${it.id}" }) { pocket.forum.get<Page<UserPost>>("/users/$id/posts", "cursor" to it) }
    val user = kept?.value
    val list = rememberLazyListState()
    val headGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(user?.display_name.orEmpty(), titleShown = headGone)
        if (user == null) return@Column Unfetched(refresh)
        LazyColumn(Modifier.weight(1f), list, contentPadding = listPadding()) {
            item("card") { Portrait(user, user.display_name, user.avatar_url, user.id, standingOf(user.level, user.role, user.title), Modifier.padding(horizontal = SIDE).clip(CARD).background(colors.card)) }
            item("acts") {
                Row(Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                    if (me?.id == id) Pill("编辑资料", { navigator.open(Screen.Settings("profile")) }, Modifier.weight(1f), Look.QUIET, Icons.Edit, wide = true)
                    else {
                        FollowButton(user, Modifier.weight(1f), wide = true)
                        val on = user.endorsed == true
                        Pill(if (on) "已认可" else "认可", { signIn.then { pocket.scope.launch { pocket.people.endorse(user, !on) } } }, Modifier.weight(1f), if (on) Look.DONE else Look.QUIET, wide = true)
                    }
                }
            }
            item("which") {
                Row(Modifier.padding(horizontal = SIDE + 4.dp).padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                    Chip("帖子 ${user.stats.threads}", !posts, { posts = false })
                    Chip("回复 ${user.stats.posts}", posts, { posts = true })
                }
            }
            if (!posts) {
                paged(threads, "暂无帖子") { thread -> TopicRow(thread, now, emptyMap(), { navigator.open(thread.screen()) }, created = true) }
            } else {
                paged(replies, "暂无回复") { post ->
                    Column(Modifier.fillMaxWidth().clickable { navigator.open(Screen.Thread(post.thread.id, post.floor, title = post.thread.title)) }.padding(horizontal = EDGE, vertical = 13.dp), Arrangement.spacedBy(4.dp)) {
                        Words(post.excerpt, lines = 3)
                        Words("${post.thread.title}，${ago(post.created_at, now)}", style = Type.tiny, color = colors.soft, lines = 1)
                    }
                }
            }
        }
    }
}
