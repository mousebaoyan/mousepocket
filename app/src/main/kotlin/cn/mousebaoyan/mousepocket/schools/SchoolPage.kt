package cn.mousebaoyan.mousepocket.schools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import cn.mousebaoyan.mousepocket.core.CollegePage
import cn.mousebaoyan.mousepocket.core.CollegeProgram
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.School
import cn.mousebaoyan.mousepocket.core.Status
import cn.mousebaoyan.mousepocket.core.TIERS
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.deadline
import cn.mousebaoyan.mousepocket.core.experiences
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
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.flies
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import kotlinx.coroutines.launch

/** How many of a kind a school's page lists before the rest is asked for. */
private const val FEW = 3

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
    val content by pocket.schools.content.collectAsStateWithLifecycle()
    val table = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val expected by rememberKept(Keys.expectedAt(cohort, school?.id ?: 0))
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    var tag by rememberSaveable { mutableStateOf(name) }
    val threads by rememberKept(Keys.threads(ThreadQuery(tag = tag)))
    val seen by rememberKept(Keys.seen)
    val mine = plan.mapTo(HashSet()) { it.program.id }
    val here = remember(table, name) { table.filter { it.school.name == name } }
    val going = here.filter { it.status(now) != Status.CLOSED }.sortedBy { it.closes_at }
    val over = here.filter { it.status(now) == Status.CLOSED }.sortedByDescending { it.closes_at }
    val reads = remember(place, content) { place.experiences(content.experiences) }
    var following by remember { mutableStateOf(false) }
    // What a cohort that is over hasn't put out isn't to come any more.
    val next = if (past(cohort, now)) emptyList() else expected?.value.orEmpty()
    var past by rememberSaveable { mutableStateOf(false) }
    var further by rememberSaveable { mutableStateOf(false) }
    val refresh = rememberRefresh(listOf(school?.id, tag, cohort)) {
        together(
            { if (school != null) pocket.schools.refreshPrograms(cohort) },
            { if (school != null && !past(cohort, now)) pocket.schools.refreshExpectedAt(cohort, school.id) },
            { if (place.tags.isNotEmpty()) pocket.threads.refresh(ThreadQuery(tag = tag)) },
        )
    }
    val list = rememberLazyListState()
    val gone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    Column(Modifier.fillMaxSize()) {
        TopBar(name, titleShown = gone)
        Stale(refresh, threads?.at ?: expected?.at)
        LazyColumn(state = list, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item("head") {
                Row(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    SchoolLogo(name, school?.logo, 58.dp, Modifier.flies("school $name"))
                    Column(Modifier.weight(1f)) {
                        Words(name, style = Type.page)
                        val about = listOfNotNull(TIERS[school?.tier], school?.colleges?.groupingBy { it.region }?.eachCount()?.maxByOrNull { it.value }?.key, screen.cohort?.let { "$it 届" })
                        if (about.isNotEmpty()) Words(about.joinToString("，"), style = Type.small, color = colors.soft)
                    }
                    if (school != null) {
                        val count = follows.count { it.school.name == name }
                        Pill(if (count > 0) "已关注 $count 个" else "关注", { signIn.then { following = true } }, look = if (count > 0) Look.PICKED else Look.FILLED)
                    }
                }
            }
            if (school == null) item("unknown") { Unknown(name) }
            else {
                if (going.isNotEmpty() || next.isNotEmpty()) item("now") { Heading("报名中", Modifier.padding(horizontal = EDGE)) }
                items(going, key = { it.id }) { ProgramRow(it, now, it.id in mine, withSchool = false) { navigator.open(Screen.Program(it.id, it)) } }
                if (going.isEmpty() && next.isNotEmpty()) item("none") { Words("暂无报名中的项目，根据上一届推算：", Modifier.padding(horizontal = EDGE), Type.small, colors.soft) }
                for ((time, items) in (if (further) next else next.take(FEW)).groupBy { it.published }) {
                    item("time $time") { Words("预计 ${time.text(now.beijingDay().year)}发布通知", Modifier.padding(horizontal = EDGE).padding(top = 10.dp), Type.section) }
                    items(items, key = { "expected ${it.college.id} ${it.kind}" }) { ExpectedRow(it, screen.cohort, withSchool = false) }
                }
                if (next.size > FEW) item("further") { TextAction(if (further) "收起" else "后续预计发布的 ${next.size - FEW} 个", { further = !further }, Modifier.fillMaxWidth().padding(horizontal = EDGE)) }
                val tags = school.colleges.flatMap { college -> college.tags.filter { it.count >= 3 }.map { college.name to it } }
                if (tags.isNotEmpty()) item("tags") {
                    Heading("学院标签", Modifier.padding(horizontal = EDGE))
                    FlowRow(Modifier.padding(horizontal = EDGE), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                        for ((college, tag) in tags) Words("$college：${tag.name} ${tag.count}", Modifier.background(colors.bubble, CircleShape).padding(horizontal = 11.dp, vertical = 5.dp), Type.tiny)
                    }
                }
            }
            val topics = threads?.value?.items.orEmpty().filter { it.pinned == 0 }.sortedByDescending { it.heat }
            if (place.tags.isNotEmpty()) {
                item("said") { Heading("相关讨论", Modifier.padding(horizontal = EDGE), "全部讨论", { navigator.open(Screen.Threads(tag, tag = tag)) }) }
                if (place.tags.size > 1) item("parts") {
                    FlowRow(Modifier.padding(horizontal = EDGE), Arrangement.spacedBy(8.dp)) {
                        for (part in place.tags) Chip(if (part.name == name) "全校" else place.partOf(part), part.name == tag, { tag = part.name })
                    }
                }
                items(topics.take(FEW), key = { "thread ${it.id}" }) { thread ->
                    TopicRow(thread, now, seen?.value.orEmpty(), { navigator.open(Screen.Thread(thread.id, title = thread.title)) })
                    Rule(Modifier.padding(horizontal = EDGE))
                }
                if (threads != null && topics.isEmpty()) item("silent") { Words("暂无讨论", Modifier.padding(EDGE), Type.small, colors.soft) }
            }
            if (reads.isNotEmpty()) {
                item("reads") { Heading("往届经验", Modifier.padding(horizontal = EDGE)) }
                items(reads, key = { it.url }) { read ->
                    Column(Modifier.fillMaxWidth().clickable { navigator.open(Screen.Web(BuildConfig.HOME + read.url)) }.padding(horizontal = EDGE, vertical = 10.dp)) {
                        Words(read.title, style = Type.item, lines = 2)
                        Words("${read.author}，${read.school}，去向 ${read.target}", style = Type.small, color = colors.soft, lines = 1)
                    }
                }
            }
            if (school != null) {
                item("colleges") { Heading("学院", Modifier.padding(horizontal = EDGE)) }
                items(school.colleges.sortedBy { it.kind == "graduate_school" }, key = { "college ${it.id}" }) { college ->
                    Row(Modifier.fillMaxWidth().clickable { navigator.open(Screen.College(college.id, screen.cohort)) }.padding(horizontal = EDGE, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Words(college.name, lines = 1)
                            if (college.directions.isNotEmpty()) Words(college.directions.joinToString("、"), style = Type.small, color = colors.soft, lines = 1)
                        }
                        FollowCollege(name, college.id)
                    }
                }
                if (over.isNotEmpty()) {
                    item("past") { TextAction(if (past) "本届已截止的 ${over.size} 个，收起" else "本届已截止的 ${over.size} 个", { past = !past }, Modifier.fillMaxWidth().padding(horizontal = EDGE), colors.soft) }
                    if (past) items(over, key = { it.id }) { ProgramRow(it, now, it.id in mine, withSchool = false) { navigator.open(Screen.Program(it.id, it)) } }
                }
            }
        }
        AskThem(place)
    }
    if (following && school != null) FollowSheet(school, choices.directions) { following = false }
}

/** 鼠钟 doesn't watch this school yet. */
@Composable
private fun Unknown(name: String) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxWidth().padding(EDGE).background(colors.bubble, RoundedCornerShape(16.dp)).padding(16.dp), Arrangement.spacedBy(4.dp)) {
        Words("暂未收录${name}的学院通知", weight = FontWeight.Medium)
        Words("可以申请收录，收录后有新通知时会提醒你", style = Type.small, color = colors.soft)
        Pill("求收录", { navigator.open(Screen.Web("${BuildConfig.CLOCK}/requests")) }, look = Look.QUIET)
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
        Words("学院发布报名、延期或名单通知时会提醒你", Modifier.padding(horizontal = 22.dp), Type.small, colors.soft)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(school.colleges, key = { it.id }) { college ->
                val on = college.id in picked
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { picked = if (on) picked - college.id else picked + college.id }.padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(on, null, Modifier.padding(10.dp), colors = CheckboxDefaults.colors(checkedColor = colors.teal, checkmarkColor = colors.onTeal))
                    Column(Modifier.weight(1f)) {
                        Words(college.name, lines = 1)
                        val about = if (college.kind == "graduate_school") "全校通知" else college.directions.joinToString("、")
                        if (about.isNotEmpty()) Words(about, style = Type.tiny, color = colors.soft, lines = 1)
                    }
                }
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
    val page: CollegePage? = kept?.value
    Column(Modifier.fillMaxSize()) {
        TopBar(college?.name ?: page?.name.orEmpty())
        Stale(refresh, kept?.at)
        if (page == null) return@Column Unfetched(refresh)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item("head") {
                Row(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    SchoolLogo(place?.name.orEmpty(), place?.school?.logo, 46.dp)
                    Column(Modifier.weight(1f)) {
                        TextAction(place?.name.orEmpty(), { place?.let { navigator.open(Screen.School(it.name, screen.cohort)) } })
                        val about = listOfNotNull(screen.cohort?.let { "$it 届" }, college?.region, college?.directions?.joinToString("、"), "${page.followers} 人关注".takeIf { page.followers > 0 })
                        Words(about.filter { it.isNotEmpty() }.joinToString("，"), style = Type.small, color = colors.soft, lines = 1)
                    }
                    place?.let { FollowCollege(it.name, id) }
                }
            }
            item("tags") {
                FlowRow(Modifier.padding(horizontal = EDGE), Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    for (tag in college?.tags.orEmpty()) Words("${tag.name} ${tag.count}", Modifier.background(colors.bubble, CircleShape).padding(horizontal = 11.dp, vertical = 5.dp), Type.tiny)
                    TextAction("贴标签", { signIn.then { navigator.open(Screen.Web("${BuildConfig.CLOCK}/colleges/$id")) } }, Modifier.padding(horizontal = 4.dp))
                }
            }
            if (going.isNotEmpty()) {
                item("now") { Heading("报名中", Modifier.padding(horizontal = EDGE)) }
                items(going, key = { "now ${it.id}" }) { program ->
                    Row(Modifier.fillMaxWidth().clickable { navigator.open(Screen.Program(program.id)) }.padding(horizontal = EDGE, vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Words(KINDS[program.kind].orEmpty())
                            Words(program.closing(now, now.beijingDay().year), style = Type.small, color = colors.clay)
                        }
                        WantButton(program, plan.any { it.program.id == program.id })
                    }
                }
            }
            val next = if (past(cohort, now)) emptyList() else expected?.value.orEmpty().filter { it.college.id == id }
            if (next.isNotEmpty()) {
                item("expected") { Heading("预计通知", Modifier.padding(horizontal = EDGE)) }
                items(next, key = { "expected ${it.kind}" }) { item ->
                    val year = now.beijingDay().year
                    Column(Modifier.padding(horizontal = EDGE, vertical = 6.dp)) {
                        Words(KINDS[item.kind].orEmpty())
                        Words("预计 ${item.published.text(year)}发布通知" + (item.deadline?.let { "，${it.text(year)}截止" } ?: ""), style = Type.small, color = colors.soft)
                    }
                }
            }
            for (year in page.programs.sortedByDescending { it.cohort }) {
                val past = year.programs.filter { program -> going.none { it.id == program.id } }
                if (past.isEmpty()) continue
                item("year ${year.cohort}") { Heading("${year.cohort} 届", Modifier.padding(horizontal = EDGE)) }
                items(past, key = { it.id }) { program -> Taken(program, now, plan.any { it.program.id == program.id }) { navigator.open(Screen.Program(program.id)) } }
            }
            if (page.programs.isEmpty()) item("none") { Blank("暂无收录的项目") }
        }
        AskThem(place, "${place?.name.orEmpty()}${page.name}")
    }
}

/** At the foot of a school's and a college's page. */
@Composable
private fun AskThem(place: Place?, title: String = "") {
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    Rule()
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = EDGE, vertical = 6.dp)) {
        Pill("向往届同学提问", { signIn.then { navigator.open(Screen.Write(tags = listOfNotNull(place?.tag?.name), title = title)) } }, Modifier.fillMaxWidth(), wide = true)
    }
}

@Composable
private fun Taken(program: CollegeProgram, now: Long, planned: Boolean, onOpen: () -> Unit) {
    val year = now.beijingDay().year
    val end = program.apply?.end
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 9.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Words(KINDS[program.kind].orEmpty(), Modifier.weight(1f))
            if (planned) Words("已加入计划", style = Type.small, color = colors.teal)
        }
        Words(
            listOfNotNull(program.apply?.start?.let { "${it.text(year)} 开始" }, end?.let { "${it.text(year)} 截止" }).joinToString("，").ifEmpty { "时间未注明" },
            style = Type.small.copy(fontSize = 13.sp), color = if (program.closes_at > now) colors.clay else colors.soft,
        )
    }
}
