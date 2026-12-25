package cn.mousebaoyan.mousepocket.schools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.CollegePage
import cn.mousebaoyan.mousepocket.core.CollegeProgram
import cn.mousebaoyan.mousepocket.core.Expected
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.School
import cn.mousebaoyan.mousepocket.core.Status
import cn.mousebaoyan.mousepocket.core.TIERS
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.deadline
import cn.mousebaoyan.mousepocket.core.experiences
import cn.mousebaoyan.mousepocket.core.firstDay
import cn.mousebaoyan.mousepocket.core.heat
import cn.mousebaoyan.mousepocket.core.partOf
import cn.mousebaoyan.mousepocket.core.status
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.forum.TopicRow
import cn.mousebaoyan.mousepocket.plan.WantButton
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Foot
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TickRow
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Unfold
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.screen
import cn.mousebaoyan.mousepocket.ui.upTo
import kotlinx.coroutines.launch

/** How many of a kind a school's page lists before the rest is asked for. */
private const val FEW = 3
private const val COLLEGES = 5

private fun past(cohort: Int, now: Long) = cohort < currentCohort(now)

/** Everything about one school, wherever it comes from (docs/experience.md §6.3). */
@Composable
fun SchoolPage(screen: Screen.School) {
    val name = screen.name
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val now = rememberNow()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val cohort = screen.cohort ?: choices.cohort ?: currentCohort(now)
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val place = remember(places, name) { places.find { it.name == name } } ?: Place(name, null, emptyList())
    val school = place.school
    val content by pocket.library.content.collectAsStateWithLifecycle()
    val table = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val expected by rememberKept(Keys.expectedAt(cohort, school?.id ?: 0))
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    var tag by rememberSaveable { mutableStateOf(name) }
    val threads by rememberKept(Keys.threads(ThreadQuery(tag = tag)))
    val seen by rememberKept(Keys.seen)
    val mine = remember(plan) { plan.associateBy { it.program.id } }
    val following = rememberFollowing()
    val here = remember(table, name) { table.filter { it.school.name == name } }
    val going = here.filter { it.status(now) != Status.CLOSED }.sortedBy { it.closes_at }
    val over = here.filter { it.status(now) == Status.CLOSED }.sortedByDescending { it.closes_at }
    val reads = remember(place, content) { place.experiences(content.experiences) }
    // What a cohort that is over hasn't put out isn't to come any more.
    val next = if (past(cohort, now)) emptyList() else expected?.value.orEmpty()
    var choosing by remember { mutableStateOf(false) }
    val refresh = rememberRefresh(listOf(school?.id, tag, cohort)) {
        together(
            { if (school != null) pocket.schools.refreshPrograms(cohort) },
            { if (school != null && !past(cohort, now)) pocket.schools.refreshExpectedAt(cohort, school.id) },
            { if (place.tags.isNotEmpty()) pocket.threads.refresh(ThreadQuery(tag = tag)) },
        )
    }
    val list = rememberLazyListState()
    val gone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(name, titleShown = gone)
        Stale(refresh, threads?.at ?: expected?.at)
        LazyColumn(state = list, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 14.dp)) {
            item("head") {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = EDGE, top = 2.dp, bottom = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    SchoolLogo(name, school?.logo, 60.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Words(name, Modifier.semantics { heading() }, Type.page)
                        val about = listOfNotNull(TIERS[school?.tier], school?.colleges?.groupingBy { it.region }?.eachCount()?.maxByOrNull { it.value }?.key, screen.cohort?.let { "$it 届" })
                        if (about.isNotEmpty()) Words(about.joinToString("，"), style = Type.small, color = colors.soft)
                    }
                    if (school != null) {
                        val count = follows.count { it.school.name == name }
                        Pill(if (count > 0) "已关注 $count 个" else "关注", { signIn.then { choosing = true } }, look = if (count > 0) Look.QUIET else Look.TONAL, icon = Icons.Check.takeIf { count > 0 })
                    }
                }
            }
            if (school == null) item("unknown") {
                Card {
                    Item("暂未收录学院通知", about = "收录后有新通知时会提醒你", lead = { Lead(Icons.Bell, Tone.SUN) }) { Pill("求收录", { navigator.open(Screen.Requests(name)) }, look = Look.TONAL) }
                }
            } else {
                item("now") {
                    Card(title = "报名中") {
                        for (program in going) key(program.id) { ProgramRow(program, now, mine[program.id], withSchool = false) { navigator.open(Screen.Program(program.id, program)) } }
                        if (going.isEmpty()) Nothing("暂无报名中的项目")
                    }
                }
                if (next.isNotEmpty()) item("next") { Next(next, screen.cohort, now, following) }
            }
            if (place.tags.isNotEmpty()) item("said") {
                Card(title = "相关讨论", action = "全部", onAction = { navigator.open(Screen.Threads(tag, tag = tag)) }) {
                    if (place.tags.size > 1) Cell { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (part in place.tags) Chip(if (part.name == name) "全校" else place.partOf(part), part.name == tag, { tag = part.name }) } }
                    val topics = threads?.value?.items.orEmpty().filter { it.pinned == 0 }.sortedByDescending { it.heat }.take(FEW)
                    for (thread in topics) key(thread.id) { TopicRow(thread, now, seen?.value.orEmpty(), { navigator.open(thread.screen()) }) }
                    if (threads != null && topics.isEmpty()) Nothing("暂无讨论")
                }
            }
            if (reads.isNotEmpty()) item("reads") {
                Card(title = "往届经验") {
                    for (read in reads) Go(read.title, { navigator.open(Screen.Read(read.url)) }, Icons.Book, Tone.SUN, about = "${read.author}，去向 ${read.target}")
                }
            }
            if (school != null) {
                item("colleges") {
                    // Those someone follows or would apply to, then the rest for the asking.
                    var all by rememberSaveable { mutableStateOf(false) }
                    val colleges = remember(school, following, choices.directions) {
                        school.colleges.sortedWith(compareBy({ it.id !in following.colleges }, { college -> choices.directions.isNotEmpty() && college.directions.none(choices.directions::contains) }, { it.kind == "graduate_school" }))
                    }
                    Card(title = "学院", note = "${colleges.size} 个") {
                        val some = colleges.upTo(COLLEGES)
                        for (college in if (all) colleges else some) key(college.id) {
                            Row(Modifier.fillMaxWidth().cell().clickable { navigator.open(Screen.College(college.id, screen.cohort)) }.heightIn(min = 68.dp).padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                                    Words(college.name, style = Type.item, lines = 2)
                                    if (college.directions.isNotEmpty()) Words(college.directions.joinToString("、"), style = Type.small, color = colors.soft, lines = 1)
                                    // What three say of it holds.
                                    val said = college.tags.filter { it.count >= 3 }
                                    if (said.isNotEmpty()) Words(said.joinToString("，") { "${it.name} ${it.count}" }, style = Type.tiny, color = colors.teal, lines = 2)
                                }
                                FollowCollege(following, name, college.id)
                            }
                        }
                        if (some.size < colleges.size) Unfold(if (all) "收起" else "展开其余 ${colleges.size - some.size} 个", all, { all = !all })
                    }
                }
                if (over.isNotEmpty()) item("past") { Past(over, now, mine) }
            }
        }
        AskThem(place)
    }
    if (choosing && school != null) FollowSheet(school, choices.directions) { choosing = false }
}

/** In a card that would be empty. */
@Composable
private fun Nothing(text: String) = Cell { Words(text, style = Type.small, color = colors.soft) }
/** What a school's colleges are likely to put out, going by the cohort before. */
@Composable
private fun Next(next: List<Expected>, cohort: Int?, now: Long, following: Following) {
    var all by rememberSaveable { mutableStateOf(false) }
    val year = now.beijingDay().year
    val navigator = LocalNavigator.current
    val some = next.upTo(FEW)
    Card(title = "预计发布", note = "根据上一届推算") {
        for (item in if (all) next else some) key(item.college.id, item.kind) {
            Item(
                "${item.college.name} ${KINDS[item.kind].orEmpty()}", onClick = { navigator.open(Screen.College(item.college.id, cohort)) }, about = "预计 ${item.published.text(year)}", lead = { Lead(Icons.Calendar, Tone.SUN) },
            ) { FollowCollege(following, item.college.school.name, item.college.id) }
        }
        if (some.size < next.size) Unfold(if (all) "收起" else "展开其余 ${next.size - some.size} 个", all, { all = !all })
    }
}

@Composable
private fun Past(over: List<Program>, now: Long, mine: Map<Int, Planned>) {
    val navigator = LocalNavigator.current
    var open by rememberSaveable { mutableStateOf(false) }
    Card {
        Unfold("本届已截止的 ${over.size} 个", open, { open = !open }, color = colors.soft)
        Folds(open) { for (program in over) key(program.id) { ProgramRow(program, now, mine[program.id], withSchool = false) { navigator.open(Screen.Program(program.id, program)) } } }
    }
}

/** Which colleges to hear of; those in one's own direction are picked already the first time. */
@Composable
private fun FollowSheet(school: School, directions: Set<String>, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val before = follows.filter { it.school.name == school.name }.mapTo(HashSet()) { it.college.id }
    var picked by remember {
        mutableStateOf(before.ifEmpty { school.suiting(directions).mapTo(HashSet()) { it.id } }.toSet())
    }
    Sheet(onClose, "选择关注的学院", full = true) {
        Words("学院发布报名、延期或名单通知时会提醒你", Modifier.padding(horizontal = 22.dp).padding(bottom = 4.dp), Type.small, colors.soft)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(school.colleges, key = { it.id }) { college ->
                val on = college.id in picked
                val about = if (college.kind == "graduate_school") "全校通知" else college.directions.joinToString("、")
                TickRow(college.name, on, { picked = if (on) picked - college.id else picked + college.id }, note = about.ifEmpty { null })
            }
        }
        Pill(if (picked.isNotEmpty()) "关注所选的 ${picked.size} 个" else if (before.isEmpty()) "暂不关注" else "取消全部关注", {
            onClose()
            pocket.scope.launch { for (college in school.colleges) if ((college.id in picked) != (college.id in before)) pocket.schools.follow(school, college.id, college.id in picked) }
            if (picked.isNotEmpty()) pocket.asking.value = Kind.COLLEGE
        }, Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), wide = true)
    }
}

/** One college: what it takes this year, and when it did before. */
@Composable
fun CollegeScreen(screen: Screen.College) {
    val id = screen.id
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val now = rememberNow()
    val today = now.beijingDay()
    val kept by rememberKept(Keys.college(id))
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val place = remember(places, id) { places.find { p -> p.school?.colleges?.any { it.id == id } == true } }
    val college = place?.school?.colleges?.find { it.id == id }
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val cohort = screen.cohort ?: choices.cohort ?: currentCohort(now)
    val table = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val going = table.filter { it.college.id == id && it.status(now) != Status.CLOSED }.sortedBy { it.closes_at }
    val expected by rememberKept(Keys.expectedAt(cohort, place?.school?.id ?: 0))
    val refresh = rememberRefresh(listOf(id, place?.school?.id, cohort)) {
        together(
            { pocket.schools.openCollege(id) },
            { pocket.schools.refreshPrograms(cohort) },
            { if (!past(cohort, now)) place?.school?.let { pocket.schools.refreshExpectedAt(cohort, it.id) } },
        )
    }
    var tagging by remember { mutableStateOf(false) }
    val page: CollegePage? = kept?.value
    val name = college?.name ?: page?.name.orEmpty()
    val list = rememberLazyListState()
    val gone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(name, titleShown = gone)
        Stale(refresh, kept?.at)
        if (page == null) return@Column Unfetched(refresh)
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(bottom = 14.dp)) {
            item("head") {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = EDGE, top = 2.dp, bottom = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    SchoolLogo(place?.name.orEmpty(), place?.school?.logo, 56.dp)
                    Column(Modifier.weight(1f)) {
                        Words(name, Modifier.semantics { heading() }, Type.page.copy(fontSize = 20.sp))
                        place?.let { TextAction(it.name, { navigator.open(Screen.School(it.name, screen.cohort)) }, to = To.ON) }
                        val about = listOfNotNull(screen.cohort?.let { "$it 届" }, college?.region, college?.directions?.joinToString("、"), "${page.followers} 人关注".takeIf { page.followers > 0 })
                        Words(about.filter { it.isNotEmpty() }.joinToString("，"), style = Type.small, color = colors.soft)
                    }
                    place?.let { FollowCollege(rememberFollowing(), it.name, id, onCard = false) }
                }
            }
            // Without any to choose from there is nothing to say either.
            if (page.tag_counts.isNotEmpty()) item("tags") {
                val said = page.tag_counts.filter { it.count > 0 }
                Card(title = "学院标签", action = "贴标签", onAction = { signIn.then { tagging = true } }) {
                    if (said.isEmpty()) Nothing("暂无标签")
                    else Cell { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (tag in said) Words("${tag.name} ${tag.count}", Modifier.background(if (tag.mine) colors.tealWash else colors.bubble, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 5.dp), Type.small, if (tag.mine) colors.teal else colors.ink)
                    } }
                }
            }
            if (going.isNotEmpty()) item("now") {
                Card(title = "报名中") {
                    for (program in going) key(program.id) {
                        Item(KINDS[program.kind].orEmpty(), onClick = { navigator.open(Screen.Program(program.id, program)) }, about = program.closing(now, today.year), aboutColor = colors.clay) { WantButton(program, plan.find { it.program.id == program.id }) }
                    }
                }
            }
            val next = if (past(cohort, now)) emptyList() else expected?.value.orEmpty().filter { it.college.id == id }
            if (next.isNotEmpty()) item("expected") {
                Card(title = "预计发布") {
                    for (item in next) Item(KINDS[item.kind].orEmpty(), about = "预计 ${item.published.text(today.year)}发布通知" + (item.deadline?.let { "，${it.text(item.published.firstDay.year)}截止" } ?: ""), lead = { Lead(Icons.Calendar, Tone.SUN) })
                }
            }
            for (year in page.programs.sortedByDescending { it.cohort }) {
                val taken = year.programs.filter { program -> going.none { it.id == program.id } }
                if (taken.isNotEmpty()) item("year ${year.cohort}") {
                    Card(title = "${year.cohort} 届") { for (program in taken) key(program.id) { Taken(program, now, plan.any { it.program.id == program.id }) { navigator.open(Screen.Program(program.id)) } } }
                }
            }
            if (page.programs.isEmpty()) item("none") { Blank("暂无收录的项目") }
        }
        AskThem(place, "${place?.name.orEmpty()}${page.name}")
    }
    if (tagging && page != null) Sheet({ tagging = false }, "贴标签", full = true) {
        Words("选择符合你印象的标签，3 人以上贴过的可用于筛选", Modifier.padding(horizontal = 22.dp).padding(bottom = 4.dp), Type.small, colors.soft)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(page.tag_counts, key = { it.id }) { tag -> TickRow(tag.name, tag.mine, { pocket.scope.launch { pocket.schools.tag(id, tag, !tag.mine) } }, note = tag.description.ifEmpty { null }, about = tag.count.takeIf { it > 0 }?.let { "$it 人" }) }
        }
    }
}

/** At the foot of a school's and a college's page. */
@Composable
private fun AskThem(place: Place?, title: String = "") {
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    Foot { Pill("向往届同学提问", { signIn.then { navigator.open(Screen.Write(tags = listOfNotNull(place?.tag?.name), title = title)) } }, Modifier.weight(1f), wide = true) }
}

@Composable
private fun Taken(program: CollegeProgram, now: Long, planned: Boolean, onOpen: () -> Unit) {
    val year = now.beijingDay().year
    val end = program.apply?.end
    Item(
        KINDS[program.kind].orEmpty(), onClick = onOpen, about = listOfNotNull(program.apply?.start?.let { "${it.text(year)} 开始" }, end?.let { "${it.text(year)} 截止" }).joinToString("，").ifEmpty { "时间未注明" },
        aboutColor = if (program.closes_at > now) colors.clay else colors.soft,
    ) {
        if (planned) Words("已加入计划", style = Type.small, color = colors.teal)
        Mark(Icons.Next, 17.dp, colors.soft.copy(alpha = 0.65f))
    }
}
