package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Line
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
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
    Column(Modifier.fillMaxSize()) {
        TopBar("草稿")
        Stale(refresh, drafts?.at)
        val all = drafts?.value ?: return@Column Unfetched(refresh)
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            top()
            if (all.isEmpty()) item { Blank("暂无草稿。未发布的内容会保存在这里，在其他设备上也可以继续编辑") }
            items(all, key = { it.thread?.id ?: 0 }) { draft ->
                val thread = draft.thread
                Row(
                    Modifier.fillMaxWidth().clickable { navigator.open(if (thread == null) Screen.Write() else Screen.Thread(thread.id, reply = true, title = thread.title)) }.padding(start = EDGE, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Words(if (thread == null) draft.title.ifEmpty { "无标题的帖子" } else "回复「${thread.title}」", lines = 1)
                        Words(draft.excerpt, style = Type.small, color = colors.soft, lines = 2)
                        Words(ago(draft.updated_at, now), style = Type.tiny, color = colors.soft)
                    }
                    Tap(Icons.Trash, "删除", {
                        // Its page may have been left just now, and would keep it once more.
                        pocket.papers.draft(thread?.id)?.discard()
                        pocket.scope.launch { pocket.drafts.drop(thread?.id) }
                    }, color = colors.soft, size = 19.dp)
                }
                Rule(Modifier.padding(horizontal = EDGE))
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
    val refresh = rememberRefresh(Unit) { pocket.schools.refreshFollows() }
    Column(Modifier.fillMaxSize()) {
        TopBar("关注的学院")
        val all = follows?.value ?: return@Column Unfetched(refresh)
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            top()
            if (all.isEmpty()) item { Blank("暂未关注学院。关注后，学院发布通知时会提醒你", action = "查看院校", onAction = { navigator.pick(Tab.SCHOOLS) }) }
            items(all, key = { it.college.id }) { follow ->
                Row(
                    Modifier.fillMaxWidth().clickable { navigator.open(Screen.College(follow.college.id)) }.padding(horizontal = EDGE, vertical = 5.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    SchoolLogo(follow.school.name, follow.school.logo, 36.dp)
                    Column(Modifier.weight(1f)) {
                        Words(follow.school.name, lines = 1)
                        val last = follow.latest_notice?.let { "，最近一次通知 ${LocalDate.parse(it).text(now.beijingDay().year)}" }.orEmpty()
                        Words(follow.college.name + if (follow.crawled) last else "，暂未收录", style = Type.small, color = colors.soft, lines = 1)
                    }
                    FollowCollege(follow.school.name, follow.college.id)
                }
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
    Column(Modifier.fillMaxSize()) {
        TopBar("关注的人")
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            top()
            paged(people, "暂未关注他人。点击头像可打开资料卡，关注后，TA 发布新帖时会提醒你") { (user) ->
                Line({ navigator.open(Screen.User(user.id)) }, lead = { Avatar(user, 38.dp) }) {
                    Words(user.display_name, lines = 1)
                    Words(standingOf(user.level, user.role, user.title), style = Type.small, color = colors.soft, lines = 1)
                }
            }
        }
    }
}
