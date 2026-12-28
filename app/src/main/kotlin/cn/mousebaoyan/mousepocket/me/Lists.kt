package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Held
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.schools.FollowCollege
import cn.mousebaoyan.mousepocket.schools.rememberFollowing
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Turning
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.sliced
import cn.mousebaoyan.mousepocket.ui.top
import java.time.LocalDate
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
            if (all.isEmpty()) item { Blank("暂无草稿") }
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

/** More schools than this can be searched. */
private const val MANY = 8

/** The colleges someone follows, under their schools. Many are folded away, for the schools to be seen at once. */
@Composable
fun FollowsPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val year = rememberNow().beijingDay().year
    val follows by rememberKept(Keys.follows)
    val following = rememberFollowing()
    val refresh = rememberRefresh(Unit) { pocket.schools.refreshFollows() }
    fun last(day: String) = "最近通知 ${LocalDate.parse(day).text(year)}"
    val typed = rememberTextFieldState()
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("关注的学院")
        val all = follows?.value ?: return@Column Unfetched(refresh)
        LazyColumn(contentPadding = listPadding()) {
            top()
            if (all.isNotEmpty()) item("held") { Held(setOf(Kind.COLLEGE), "学院发布通知时不会提醒") { Card { Cell { it() } } } }
            if (all.isEmpty()) item { Blank("暂未关注学院。关注后，学院发布通知时会提醒你", action = "查看院校", onAction = { navigator.pick(Tab.SCHOOLS) }) }
            val schools = all.groupBy { it.school }.toList().sortedByDescending { (_, some) -> some.mapNotNull { it.latest_notice }.maxOrNull().orEmpty() }
            if (schools.size > MANY || typed.text.isNotEmpty()) item("find") { Field(typed, "查找学校或学院", Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(bottom = 8.dp), back = colors.card) }
            val words = typed.text.toString().trim()
            val found = schools.filter { (school, colleges) -> words in school.name || colleges.any { words in it.college.name } }
            if (found.isEmpty() && all.isNotEmpty()) item("none") { Blank("未找到「$words」", mouse = false) }
            for ((school, colleges) in found) item(school.id) {
                var open by rememberSaveable { mutableStateOf(all.size <= 6) }
                Card {
                    Item(
                        school.name, onClick = { open = !open }, about = listOfNotNull("${colleges.size} 个学院", colleges.mapNotNull { it.latest_notice }.maxOrNull()?.let(::last)).joinToString("，"),
                        lead = { SchoolLogo(school.name, school.logo, 40.dp) }, lines = 1, aboutLines = 1, label = if (open) "收起" else "展开",
                    ) { Turning(open) }
                    Folds(open) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (follow in colleges) Item(
                                follow.college.name, onClick = { navigator.open(Screen.College(follow.college.id)) }, about = if (!follow.crawled) "暂未收录" else follow.latest_notice?.let(::last),
                            ) { FollowCollege(following, school.name, follow.college.id) }
                        }
                    }
                }
            }
        }
    }
}
