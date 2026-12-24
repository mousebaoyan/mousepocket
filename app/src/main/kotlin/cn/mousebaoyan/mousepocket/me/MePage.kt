package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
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
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.paged
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberPages
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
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
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item("top") {
            Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp, top = 4.dp), Arrangement.End, Alignment.CenterVertically) {
                Words("我的", Modifier.weight(1f), Type.page)
                Tap(Icons.Gear, "设置", { navigator.open(Screen.Settings()) })
            }
        }
        val mine = me
        if (mine == null) item("guest") {
            Column(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp).background(colors.bubble, RoundedCornerShape(22.dp)).padding(20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Mouse(size = 66.dp)
                Words("登录后可以回复、收藏、记录报名进度并接收提醒", style = Type.small, color = colors.soft)
                Pill("登录", { signIn.then {} }, wide = true)
            }
        } else {
            item("card") { ProfileCard(user?.value, mine.display_name, mine.avatar_url, mine.id, mine.level, mine.role, { navigator.open(Screen.User(mine.id)) }) }
            item("level") { LevelBar(level?.value, mine.coins) }
            item("things") {
                Column(Modifier.padding(top = 10.dp)) {
                    Go(Icons.Bubble, "我的帖子和回复", "${mine.counts.posted}") { navigator.open(Screen.Threads("我的帖子和回复", view = "posted")) }
                    Go(Icons.Star, "收藏", "${mine.counts.bookmarked}") { navigator.open(Screen.Threads("收藏", view = "bookmarked")) }
                    Go(Icons.Eye, "已读", "${mine.counts.read}") { navigator.open(Screen.Threads("已读", view = "read")) }
                    Go(Icons.Draft, "草稿", null) { navigator.open(Screen.Drafts) }
                    Go(Icons.Calendar, "关注的学院", null) { navigator.open(Screen.Follows) }
                    Go(Icons.Person, "关注的人", user?.value?.stats?.following?.takeIf { it > 0 }?.toString()) { navigator.open(Screen.Friends) }
                    Go(Icons.Trophy, "徽章", "${mine.counts.badges}") { navigator.open(Screen.Web("${BuildConfig.FORUM}/badges")) }
                }
            }
        }
        item("services") {
            Heading("鼠群服务", Modifier.padding(horizontal = EDGE))
            Go(Icons.Open, "鼠群官网", "经验、资源、直播回放") { navigator.open(Screen.Web(BuildConfig.HOME + "/")) }
            Go(Icons.Open, "鼠洞网页版", null) { navigator.open(Screen.Web(BuildConfig.FORUM + "/")) }
            Go(Icons.Open, "鼠钟网页版", null) { navigator.open(Screen.Web(BuildConfig.CLOCK + "/")) }
        }
        item("feedback") {
            Heading("鼠兜", Modifier.padding(horizontal = EDGE))
            Go(Icons.Edit, "反馈建议", null) { signIn.then { navigator.open(Screen.Write(board = "feedback", kind = "discussion", body = "\n\n—\n鼠兜 ${BuildConfig.VERSION_NAME}，${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}，Android ${android.os.Build.VERSION.RELEASE}")) } }
            Go(Icons.Gear, "设置", null) { navigator.open(Screen.Settings()) }
        }
    }
}

@Composable
fun Go(icon: ImageVector, title: String, note: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = EDGE), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Mark(icon, 21.dp, colors.soft)
        Words(title, Modifier.weight(1f))
        note?.let { Words(it, style = Type.small, color = colors.soft, lines = 1) }
        Mark(Icons.Next, 16.dp, colors.soft)
    }
}

@Composable
private fun ProfileCard(user: User?, name: String, avatar: String?, id: Int, level: Int, role: String, onOpen: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp).clip(RoundedCornerShape(22.dp)).background(colors.bubble).then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)) {
        Portrait(user, name, avatar, id, standingOf(level, role, user?.title.orEmpty()), Modifier.padding(18.dp))
    }
}

/** How far to the next level, each thing it takes a bar of its own. */
@Composable
private fun LevelBar(progress: LevelProgress?, coins: Int) {
    var open by rememberSaveable { mutableStateOf(false) }
    val next = progress?.next
    Column(Modifier.fillMaxWidth().clickable(enabled = next != null) { open = !open }.padding(horizontal = EDGE, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val done = next?.items.orEmpty().count { it.have >= it.need }
            Words(if (next == null) "鼠币 $coins" else "升到 L${next.level} 还需完成 ${next.items.size - done} 项，鼠币 $coins", style = Type.small, color = colors.soft)
            if (next != null) Mark(if (open) Icons.Down else Icons.Next, 16.dp, colors.soft)
        }
        if (open) for (item in next?.items.orEmpty()) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Words(item.label, style = Type.small)
                Words(item.amount(), style = Type.small, color = if (item.have >= item.need) colors.teal else colors.soft)
            }
            Box(Modifier.fillMaxWidth().height(5.dp).background(colors.line, CircleShape)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((item.have / item.need.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)).background(colors.teal, CircleShape))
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
    Column(Modifier.fillMaxSize()) {
        TopBar(user?.display_name.orEmpty(), titleShown = headGone) { Tap(Icons.Open, "网页版", { navigator.open(Screen.Web("${BuildConfig.FORUM}/u/$id")) }) }
        if (user == null) return@Column Unfetched(refresh)
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item("card") { ProfileCard(user, user.display_name, user.avatar_url, user.id, user.level, user.role, null) }
            if (me?.id != id) item("acts") {
                Row(Modifier.padding(horizontal = EDGE), Arrangement.spacedBy(10.dp)) {
                    FollowButton(user)
                    val on = user.endorsed == true
                    Pill(if (on) "已认可" else "认可", { signIn.then { pocket.scope.launch { pocket.people.endorse(user, !on) } } }, look = if (on) Look.PICKED else Look.QUIET)
                }
            }
            item("which") {
                Row(Modifier.padding(horizontal = EDGE, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
                    Chip("帖子 ${user.stats.threads}", !posts, { posts = false })
                    Chip("回复 ${user.stats.posts}", posts, { posts = true })
                }
            }
            if (!posts) {
                paged(threads, "暂无帖子") { thread ->
                    TopicRow(thread, now, emptyMap(), { navigator.open(Screen.Thread(thread.id, title = thread.title)) }, created = true)
                    Rule(Modifier.padding(horizontal = EDGE))
                }
            } else {
                paged(replies, "暂无回复") { post ->
                    Column(Modifier.fillMaxWidth().clickable { navigator.open(Screen.Thread(post.thread.id, post.floor, title = post.thread.title)) }.padding(horizontal = EDGE, vertical = 10.dp)) {
                        Words(post.excerpt, lines = 3)
                        Words("${post.thread.title}，${ago(post.created_at, now)}", style = Type.tiny, color = colors.soft, lines = 1, weight = FontWeight.Normal)
                    }
                    Rule(Modifier.padding(horizontal = EDGE))
                }
            }
        }
    }
}
