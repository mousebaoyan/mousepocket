package cn.mousebaoyan.mousepocket.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Experience
import cn.mousebaoyan.mousepocket.core.HomeContent
import cn.mousebaoyan.mousepocket.core.Phase
import cn.mousebaoyan.mousepocket.core.Question
import cn.mousebaoyan.mousepocket.core.Resource
import cn.mousebaoyan.mousepocket.core.Talk
import cn.mousebaoyan.mousepocket.core.TimeValue
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.experiences
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Shelf
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Turning
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.openLink
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.screenFor
import cn.mousebaoyan.mousepocket.ui.siteUrl
import java.time.LocalDate

/** 保研资料: what the main site has, for the app to show (docs/experience.md §10.1). */
@Composable
fun LibraryPage(screen: Screen.Library) {
    val pocket = LocalContext.current.pocket
    val content by pocket.library.content.collectAsStateWithLifecycle()
    val pager = rememberPagerState(screen.shelf.ordinal) { Shelf.entries.size }
    val refresh = rememberRefresh(Unit) {
        pocket.library.refresh()
        pocket.library.fetchAhead()
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("保研资料")
        Tabs(remember { Shelf.entries.map { it.label } }, pager)
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1) { at ->
            Pullable(refresh) {
                when (Shelf.entries[at]) {
                    Shelf.STORIES -> Stories(content.experiences)
                    Shelf.TALKS -> Talks(content.talks)
                    Shelf.TOOLS -> Tools(content.resources)
                    Shelf.CALENDAR -> YearCalendar(content)
                    Shelf.QUESTIONS -> Questions(content.faq, screen.question)
                }
            }
        }
    }
}

@Composable
private fun Shelved(state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = listPadding(top = 6.dp), content = content)

@Composable
private fun Stories(all: List<Experience>) {
    val navigator = LocalNavigator.current
    val year = rememberNow().beijingDay().year
    Shelved {
        items(all, { it.url }) { story ->
            Card {
                Cell(onClick = { navigator.open(Screen.Read(story.url)) }, space = 10.dp) {
                    Words(story.title, style = Type.item, lines = 2)
                    WentTo(story.school, story.target)
                    Words("${story.author}，${dayOf(story.date).text(year)}", style = Type.tiny, color = colors.soft, lines = 1)
                }
            }
        }
        item("more") {
            Card { Go("更多经验帖", { navigator.open(Screen.Threads("经验分享", board = "experience")) }, Icons.Bubble, about = "讨论的「经验分享」版块") }
        }
    }
}

/** Where someone started and where they went, which is what an experience is picked by. */
@Composable
fun WentTo(school: String, target: String, modifier: Modifier = Modifier, lines: Int = 1) {
    Column(modifier, Arrangement.spacedBy(5.dp)) {
        for ((label, place) in listOf("本科" to school, "去向" to target)) if (place.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            val went = label == "去向"
            Words(label, Modifier.background(if (went) Tone.TEAL.ground else colors.bubble, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp), Type.tiny, if (went) Tone.TEAL.ink else colors.soft, weight = FontWeight.Medium)
            Words(place, style = Type.small, lines = lines, weight = if (went) FontWeight.Medium else null)
        }
    }
}

@Composable
private fun Talks(all: List<Talk>) {
    val navigator = LocalNavigator.current
    val year = rememberNow().beijingDay().year
    Shelved {
        items(all, { it.url }) { talk ->
            Card {
                Item(talk.title, onClick = { navigator.open(Screen.Read(talk.url)) }, about = "${talk.speakers.joinToString("、")}，${dayOf(talk.date).text(year)}", lead = { Lead(Icons.Play, Tone.ROSE) }) { Mark(Icons.Next, 17.dp, colors.soft.copy(alpha = 0.65f)) }
                Cell { Words(talk.summary, style = Type.small, color = colors.soft) }
            }
        }
    }
}

@Composable
private fun Tools(all: List<Resource>) {
    val navigator = LocalNavigator.current
    Shelved { item { Card { for (tool in all) Go(tool.title, { navigator.open(Screen.Read(tool.url)) }, if (tool.category == "工具") Icons.Pack else Icons.Clock, if (tool.category == "工具") Tone.PLUM else Tone.TEAL, about = tool.description) } } }
}

/** What each part of the year is for; the one it is now is open. */
@Composable
private fun YearCalendar(content: HomeContent) {
    val today = rememberNow().beijingDay()
    val now = content.phaseOn(today)
    Shelved {
        val dates = content.milestones.sortedBy { it.date }
        if (dates.any { LocalDate.parse(it.date) >= today }) item("dates") {
            Card(title = "官方时间") {
                for (date in dates) {
                    val day = LocalDate.parse(date.date)
                    val past = day < today
                    Item(date.label, about = day.text(today.year), lead = { Lead(Icons.Flag, if (past) Tone.SKY else Tone.SUN) }, color = if (past) colors.soft else colors.ink, aboutColor = if (past) colors.soft else colors.clay)
                }
            }
        }
        item("phases") { Card(title = "全年安排") { for (phase in content.phases) key(phase.id) { PhaseCells(phase, phase.id == now?.id) } } }
    }
}

@Composable
private fun PhaseCells(phase: Phase, now: Boolean) {
    var open by rememberSaveable { mutableStateOf(now) }
    Column(Modifier.cell()) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "收起" else "展开") { open = !open }.heightIn(min = 68.dp).padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Words(phase.name, style = Type.item)
                    if (now) Words("当前阶段", Modifier.background(Tone.SUN.ground, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 1.dp), Type.tiny, Tone.SUN.ink, weight = FontWeight.Medium)
                }
                Words("${phase.range}，${phase.goal}", style = Type.small, color = colors.soft)
            }
            Turning(open)
        }
        Folds(open) { PhaseDetails(phase, Modifier.padding(start = EDGE, end = EDGE, bottom = 10.dp)) }
    }
}

/** What to do in a part of the year, and what helps with it. */
@Composable
fun PhaseDetails(phase: Phase, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    Column(modifier, Arrangement.spacedBy(9.dp)) {
        for (item in phase.todo) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.padding(top = 7.dp).size(6.dp).background(colors.sun, CircleShape))
            Words(item, Modifier.weight(1f), Type.small)
        }
        Column { for (link in phase.links) TextAction(link.label, { navigator.openLink(context, link.url) }, to = if (screenFor(siteUrl(BuildConfig.HOME, link.url)) == null) To.OUT else To.ON) }
    }
}

@Composable
private fun Questions(all: List<Question>, first: String?) {
    val groups = remember(all) { all.groupBy { it.group }.toList() }
    val list = rememberLazyListState(groups.indexOfFirst { (_, questions) -> questions.any { it.url == first } }.coerceAtLeast(0))
    Shelved(list) { items(groups, { it.first }) { (group, questions) -> Card(title = group) { for (question in questions) key(question.url) { Answered(question, question.url == first) } } } }
}

@Composable
private fun Answered(question: Question, first: Boolean) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    var open by rememberSaveable { mutableStateOf(first) }
    Column(Modifier.cell()) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "收起" else "展开") { open = !open }.heightIn(min = 56.dp).padding(horizontal = EDGE, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Words(question.title, Modifier.weight(1f), Type.item)
        Turning(open)
    }
    Folds(open) {
        Column(Modifier.padding(start = EDGE, end = EDGE, bottom = 12.dp)) {
            Words(question.answer, style = Type.body.copy(fontSize = 15.sp), color = colors.soft)
            question.link?.let { link -> TextAction(link.label, { navigator.openLink(context, link.url) }, to = if (screenFor(siteUrl(BuildConfig.HOME, link.url)) == null) To.OUT else To.ON) }
        }
    }
    }
}

/** The site knows of some only the month. */
fun dayOf(date: String) = if (date.length == 7) TimeValue(month = date) else TimeValue(date = date)
