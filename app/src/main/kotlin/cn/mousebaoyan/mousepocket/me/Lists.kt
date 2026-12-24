package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Relation
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.schools.FollowCollege
import cn.mousebaoyan.mousepocket.schools.rememberFollowing
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.paged
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberPages
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.sliced
import cn.mousebaoyan.mousepocket.ui.top
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlinx.coroutines.launch

@Composable
fun DraftsPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val now = rememberNow()
    val drafts by rememberKept(Keys.drafts)
    val refresh = rememberRefresh(Unit) { pocket.drafts.refresh() }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("草稿")
        Stale(refresh, drafts?.at)
        val all = drafts?.value ?: return@Column Unfetched(refresh)
        LazyColumn(contentPadding = listPadding()) {
            top()
            if (all.isEmpty()) item { Blank("暂无草稿。未发布的内容会保存在这里，在其他设备上也可以继续编辑") }
            sliced(all, { it.thread?.id ?: 0 }) { draft ->
                val thread = draft.thread
                Item(
                    if (thread == null) draft.title.ifEmpty { "无标题的帖子" } else thread.title, onClick = { navigator.open(if (thread == null) Screen.Write() else Screen.Thread(thread.id, reply = true, title = thread.title)) },
                    about = (if (thread == null) "" else "回复：") + draft.excerpt.ifBlank { "尚未填写正文" } + "\n" + ago(draft.updated_at, now), lead = { Lead(if (thread == null) Icons.Draft else Icons.Reply, if (thread == null) Tone.PLUM else Tone.TEAL) }, lines = 1, aboutLines = 3,
                ) {
                    Tap(Icons.Trash, "删除", {
                        // Its page may have been left just now, and would keep it once more.
                        pocket.papers.draft(thread?.id)?.discard()
                        pocket.scope.launch { pocket.drafts.drop(thread?.id) }
                    }, color = colors.soft, size = 20.dp)
                }
            }
        }
    }
}

@Composable
fun FollowsPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val now = rememberNow()
    val follows by rememberKept(Keys.follows)
    val following = rememberFollowing()
    val refresh = rememberRefresh(Unit) { pocket.schools.refreshFollows() }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("关注的学院")
        val all = follows?.value ?: return@Column Unfetched(refresh)
        LazyColumn(contentPadding = listPadding()) {
            top()
            if (all.isEmpty()) item { Blank("暂未关注学院。关注后，学院发布通知时会提醒你", action = "查看院校", onAction = { navigator.pick(Tab.SCHOOLS) }) }
            sliced(all, { it.college.id }) { follow ->
                val last = if (!follow.crawled) "暂未收录" else follow.latest_notice?.let { "最近通知 ${LocalDate.parse(it).text(now.beijingDay().year)}" }
                Item(
                    follow.school.name, onClick = { navigator.open(Screen.College(follow.college.id)) }, about = listOfNotNull(follow.college.name, last).joinToString("\n"),
                    lead = { SchoolLogo(follow.school.name, follow.school.logo, 40.dp) }, lines = 1, aboutLines = 3,
                ) { FollowCollege(following, follow.school.name, follow.college.id) }
            }
        }
    }
}

/** Whom one follows, whose new threads are told of. */
@Composable
fun FriendsPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val id = me?.id ?: return
    val people = rememberPages("friends $id", { it.user.id }) { pocket.forum.get<Page<Relation>>("/users/$id/relations", "list" to "following", "cursor" to it) }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("关注的人")
        LazyColumn(contentPadding = listPadding()) {
            top()
            paged(people, "暂未关注他人。点击头像可打开资料卡，关注后，TA 发布新帖时会提醒你") { (user) ->
                Item(user.display_name, onClick = { navigator.open(Screen.User(user.id)) }, about = standingOf(user.level, user.role, user.title), lead = { Avatar(user, 40.dp) }, lines = 1, aboutLines = 1)
            }
        }
    }
}
