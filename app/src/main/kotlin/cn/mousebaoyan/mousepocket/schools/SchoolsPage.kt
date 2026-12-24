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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.Expected
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.Status
import cn.mousebaoyan.mousepocket.core.TIERS
import cn.mousebaoyan.mousepocket.core.TimeValue
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.daysAway
import cn.mousebaoyan.mousepocket.core.deadlineDay
import cn.mousebaoyan.mousepocket.core.status
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.core.weekday
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.BoardTab
import cn.mousebaoyan.mousepocket.plan.PlanBody
import cn.mousebaoyan.mousepocket.plan.WantButton
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.SearchDoor
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.flies
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberListOf
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.top
import java.io.Serializable
import java.time.LocalDate
import kotlinx.coroutines.launch

private enum class Part(val label: String) { TIME("时间"), SCHOOLS("学校"), PLAN("计划") }

/** What a list of programs is narrowed to. */
data class Narrow(
    val directions: Set<String> = emptySet(),
    val kinds: Set<String> = emptySet(),
    val tiers: Set<String> = emptySet(),
    val regions: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
) : Serializable {
    val count get() = listOf(directions, kinds, tiers, regions, tags).count { it.isNotEmpty() }

    fun fits(program: Program) = fits(program.kind, program.school.tier, program.college.region, program.college.directions, program.college.tags)

    /** A college whose directions nobody has written down isn't kept from anyone. */
    fun fits(kind: String, tier: String?, region: String, directions: List<String>, tags: List<String>) =
        (this.directions.isEmpty() || directions.isEmpty() || directions.any { it in this.directions }) &&
            (kinds.isEmpty() || kind in kinds) && (tiers.isEmpty() || tier in tiers) && (regions.isEmpty() || region in regions) &&
            (this.tags.isEmpty() || tags.any { it in this.tags })
}

val DIRECTIONS = listOf("计算机", "人工智能", "软件", "网络安全", "电子信息", "自动化")

/** 院校 (docs/experience.md §6). */
@Composable
fun SchoolsPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val now = rememberNow()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    // With something in the plan that is what it opens at. Whoever puts the first there from here stays where they are.
    var shown by rememberSaveable { mutableStateOf(if (pocket.plans.plan.value.isEmpty()) Part.TIME else Part.PLAN) }
    val current = currentCohort(now)
    var other by rememberSaveable { mutableStateOf<Int?>(null) }
    val cohort = other ?: choices.cohort ?: current
    var narrow by rememberSaveable { mutableStateOf(Narrow(directions = choices.directions)) }
    var filtering by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchDoor("搜索学校、学院和项目", { navigator.open(Screen.Search()) }, Modifier.weight(1f).flies("search", words = true))
            Pill("$cohort 届", { choosing = true }, Modifier.padding(start = 8.dp), Look.QUIET)
        }
        Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            for (item in Part.entries) BoardTab(item.label, item == shown) { shown = item }
            Box(Modifier.weight(1f), Alignment.CenterEnd) {
                if (shown == Part.TIME) Tap(Icons.Filter, if (narrow.count > 0) "筛选，已选 ${narrow.count} 项" else "筛选", { filtering = true }, dot = narrow.count > 0)
            }
        }
        Rule()
        when (shown) {
            Part.TIME -> TimeBody(cohort, other, narrow, now)
            Part.SCHOOLS -> SchoolGrid(cohort, other, now)
            Part.PLAN -> PlanBody(now)
        }
    }
    if (choosing) Sheet({ choosing = false }, "选择届别") {
        for (year in listOf(current + 1, current, current - 1, current - 2)) {
            SheetItem("$year 届", { other = year; choosing = false }, note = "${year - 1} 年保研" + if (year == current) "，正在报名" else "", on = year == cohort)
        }
    }
    if (filtering) NarrowSheet(narrow, cohort, { filtering = false }) { narrow = it }
}

@Composable
private fun NarrowSheet(narrow: Narrow, cohort: Int, onClose: () -> Unit, onChange: (Narrow) -> Unit) {
    val pocket = LocalContext.current.pocket
    val programs = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    // Those with the most programs first.
    fun List<String>.byCount() = filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val regions = remember(programs) { programs.map { it.college.region }.byCount() }
    val tags = remember(programs) { programs.flatMap { it.college.tags }.byCount() }
    fun Set<String>.flip(item: String) = if (item in this) this - item else this + item
    Sheet(onClose, "筛选", full = true) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Heading("方向")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (d in DIRECTIONS) Chip(d, d in narrow.directions, { onChange(narrow.copy(directions = narrow.directions.flip(d))) }) }
            Heading("类型")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((key, label) in KINDS) Chip(label, key in narrow.kinds, { onChange(narrow.copy(kinds = narrow.kinds.flip(key))) }) }
            Heading("层次")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((key, label) in TIERS) Chip(label, key in narrow.tiers, { onChange(narrow.copy(tiers = narrow.tiers.flip(key))) }) }
            if (regions.isNotEmpty()) {
                Heading("地区")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (r in regions) Chip(r, r in narrow.regions, { onChange(narrow.copy(regions = narrow.regions.flip(r))) }) }
            }
            if (tags.isNotEmpty()) {
                Heading("学院标签")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (t in tags) Chip(t, t in narrow.tags, { onChange(narrow.copy(tags = narrow.tags.flip(t))) }) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
                Pill("清空", { onChange(Narrow()) }, Modifier.weight(1f), Look.QUIET, wide = true)
                Pill("查看结果", onClose, Modifier.weight(1f), wide = true)
            }
        }
    }
}

/** A day's programs past this many wait to be asked for: some days have twenty. */
private const val A_DAY = 6

/** Programs by when they close, or off season, who is likely to be next. */
@Composable
private fun TimeBody(cohort: Int, other: Int?, narrow: Narrow, now: Long) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val table by rememberKept(Keys.programs(cohort))
    val expected by rememberKept(Keys.expected(cohort))
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val refresh = rememberRefresh(cohort) {
        together({ pocket.schools.refreshPrograms(cohort) }, { pocket.schools.refreshExpected(cohort) }, { pocket.schools.refreshDaily() })
    }
    val today = now.beijingDay()
    val fits = remember(table, narrow) { table?.value.orEmpty().filter(narrow::fits) }
    val going = remember(fits, now / 60) { fits.filter { it.status(now) != Status.CLOSED } }
    val dated = remember(going) { going.filter { it.apply?.end != null }.groupBy { it.apply!!.end!!.deadlineDay }.toSortedMap() }
    val undated = remember(going) { going.filter { it.apply?.end == null } }
    val closed = remember(fits, now / 60) { fits.filter { it.status(now) == Status.CLOSED }.sortedByDescending { it.closes_at } }
    val next = remember(expected, places, narrow) {
        val colleges = places.mapNotNull { it.school }.flatMap { school -> school.colleges.map { it.id to (school to it) } }.toMap()
        expected?.value.orEmpty().filter { item ->
            val (school, college) = colleges[item.college.id] ?: return@filter narrow.count == 0
            narrow.fits(item.kind, school.tier, college.region, college.directions, college.tags.map { it.name })
        }
    }
    val quiet = going.size < 5
    val mine = remember(plan) { plan.mapTo(HashSet()) { it.program.id } }
    var opened by rememberSaveable(cohort) { mutableStateOf(emptyList<String>()) }
    var past by rememberSaveable(cohort) { mutableStateOf(false) }
    val list = rememberListOf(cohort, narrow)
    LaunchedEffect(navigator.again) {
        if (navigator.again > 0) if (list.canScrollBackward) list.animateScrollToItem(0) else refresh.go()
    }
    Stale(refresh, table?.at)
    Pullable(refresh) {
        if (table == null) {
            Unfetched(refresh)
            return@Pullable
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            top()
            if (quiet && going.isNotEmpty()) item { Heading("报名中", Modifier.padding(horizontal = EDGE)) }
            for ((day, programs) in dated) {
                if (!quiet) item("day $day") { DayHeading(day, today, programs.size) }
                val key = day.toString()
                val all = quiet || programs.size <= A_DAY || key in opened
                items(if (all) programs else programs.take(A_DAY - 1), key = { it.id }) { ProgramRow(it, now, it.id in mine, Modifier.animateItem(), underDay = !quiet) { navigator.open(Screen.Program(it.id, it)) } }
                if (!all) item("more $day") { TextAction("还有 ${programs.size - A_DAY + 1} 个", { opened = opened + key }, Modifier.fillMaxWidth().padding(horizontal = EDGE)) }
            }
            if (undated.isNotEmpty()) {
                item("undated") { Heading("截止时间未注明", Modifier.padding(horizontal = EDGE)) }
                items(undated, key = { it.id }) { ProgramRow(it, now, it.id in mine) { navigator.open(Screen.Program(it.id, it)) } }
            }
            expected(next, other, today)
            if (going.isEmpty() && next.isEmpty()) item("none") {
                Blank(if (narrow.count > 0) "暂无符合条件的项目" else "$cohort 届暂无项目，学院发布通知后会显示在这里")
            }
            if (closed.isNotEmpty()) {
                item("closed") { TextAction(if (past) "已截止的 ${closed.size} 个，收起" else "已截止的 ${closed.size} 个", { past = !past }, Modifier.fillMaxWidth().padding(horizontal = EDGE).padding(top = 10.dp), colors.soft) }
                if (past) items(closed, key = { it.id }) { ProgramRow(it, now, it.id in mine) { navigator.open(Screen.Program(it.id, it)) } }
            }
        }
    }
}

@Composable
private fun DayHeading(day: LocalDate, today: LocalDate, count: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = EDGE).padding(top = 20.dp, bottom = 2.dp).semantics { heading() }, Arrangement.spacedBy(8.dp)) {
        Words(if (day == today) "今天" else day.weekday, Modifier.alignByBaseline(), weight = FontWeight.SemiBold, color = if (day == today) colors.clay else colors.ink)
        Words("${day.text(today.year)}，${if (day == today) "截止" else daysAway(day, today)}，$count 个", Modifier.alignByBaseline(), Type.small, colors.soft)
    }
}

/** Who usually puts out notices next, going by the cohort before, a third of a month at a time. */
private fun LazyListScope.expected(expected: List<Expected>, other: Int?, today: LocalDate) {
    if (expected.isEmpty()) return
    item("expected") {
        Column(Modifier.padding(horizontal = EDGE)) {
            Heading("接下来可能发通知")
            Words("根据上一届的时间推算。关注后，学院发布通知时会提醒你", style = Type.tiny, color = colors.soft)
        }
    }
    for ((time, items) in expected.groupBy { it.published }) {
        item("expected $time") { Words(time.text(today.year), Modifier.padding(horizontal = EDGE).padding(top = 14.dp), weight = FontWeight.SemiBold) }
        items(items, key = { "expected ${it.college.id} ${it.kind}" }) { ExpectedRow(it, other) }
    }
}

@Composable
fun ExpectedRow(item: Expected, cohort: Int?, withSchool: Boolean = true) {
    val navigator = LocalNavigator.current
    Row(Modifier.fillMaxWidth().clickable { navigator.open(Screen.College(item.college.id, cohort)) }.padding(horizontal = EDGE, vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (withSchool) SchoolLogo(item.college.school.name, item.college.school.logo, 38.dp)
        Column(Modifier.weight(1f)) {
            Words(if (withSchool) item.college.school.name else "${item.college.name} ${KINDS[item.kind].orEmpty()}", lines = 1)
            val last = LocalDate.parse(item.previous.published_on)
            Words(
                if (withSchool) "${item.college.name} ${KINDS[item.kind].orEmpty()}" else "上一届 ${last.monthValue}月${last.dayOfMonth}日 发布",
                style = Type.small, color = colors.soft, lines = 1,
            )
        }
        FollowCollege(item.college.school.name, item.college.id)
    }
}

@Composable
fun FollowCollege(schoolName: String, collegeId: Int) {
    val pocket = LocalContext.current.pocket
    val signIn = rememberSignIn()
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val on = follows.any { it.college.id == collegeId }
    val school = places.find { it.name == schoolName }?.school
    Pill(if (on) "已关注" else "关注", {
        signIn.then {
            school?.let { pocket.scope.launch { pocket.schools.follow(it, collegeId, !on) } }
            if (!on) pocket.asking.value = Kind.COLLEGE
        }
    }, look = if (on) Look.PICKED else Look.QUIET, enabled = school != null)
}

/** A program: its school alone on the first line, as colleges' names are long, and the time never cut. */
@Composable
fun ProgramRow(program: Program, now: Long, planned: Boolean, modifier: Modifier = Modifier, withSchool: Boolean = true, underDay: Boolean = false, onOpen: () -> Unit) {
    val year = now.beijingDay().year
    Row(modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (withSchool) SchoolLogo(program.school.name, program.school.logo, 38.dp, Modifier.flies("program ${program.id}"))
        Column(Modifier.weight(1f)) {
            Words(if (withSchool) program.school.name else "${program.college.name} ${KINDS[program.kind].orEmpty()}", lines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (withSchool) Words("${program.college.name} ${KINDS[program.kind].orEmpty()}", Modifier.weight(1f, fill = false), Type.small, colors.soft, lines = 1)
                Words(program.closing(now, year, underDay), style = Type.small, color = if (program.status(now) == Status.CLOSED) colors.soft else colors.clay, lines = 1)
            }
            val notes = listOfNotNull("额满即止".takeIf { program.apply?.rolling == true }, "有争议，请以原文为准".takeIf { program.disputed })
            if (notes.isNotEmpty()) Words(notes.joinToString("，"), style = Type.tiny, color = colors.soft)
        }
        if (program.status(now) != Status.CLOSED || planned) WantButton(program, planned)
    }
}

/** When it closes, as the notice wrote it, only the hour [underDay]; or when it opens, if that is still to come. */
fun Program.closing(now: Long, year: Int, underDay: Boolean = false): String {
    val end: TimeValue? = apply?.end
    val start = apply?.start
    return when (status(now)) {
        Status.UPCOMING -> start?.text(year)?.let { "$it 开始" } ?: "未开始"
        Status.CLOSED -> end?.text(year)?.let { "$it 截止" } ?: "已截止"
        else -> when {
            end == null -> "截止未注明"
            underDay && end.mark == null -> end.time?.let { "$it 截止" } ?: "时刻未注明"
            else -> "${end.text(year)} 截止"
        }
    }
}

/** Every school by its emblem, those followed first, then the most talked about. */
@Composable
private fun SchoolGrid(cohort: Int, other: Int?, now: Long) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val programs = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val talked by rememberKept(Keys.newThreads)
    val mine = follows.mapTo(HashSet()) { it.school.name }
    val refresh = rememberRefresh(Unit) { together({ pocket.schools.refreshDaily() }, { pocket.threads.refreshTags() }) }
    if (places.isEmpty()) return Unfetched(refresh)
    // A notice of these three days, or a thread 今天 has as new.
    val news = remember(places, programs, talked, now.beijingDay()) {
        val since = now.beijingDay().minusDays(3).toString()
        val noticed = programs.filter { (it.notice.published_on ?: "") >= since }.mapTo(HashSet()) { it.school.name }
        val tags = talked?.value?.items.orEmpty().flatMapTo(HashSet()) { it.tags }
        places.filter { place -> place.name in noticed || place.tags.any { it.name in tags } }.mapTo(HashSet()) { it.name }
    }
    val sorted = remember(places, mine) { places.sortedWith(compareBy<Place>({ it.name !in mine }, { it.school == null }).thenByDescending { it.threads }) }
    LazyVerticalGrid(GridCells.Adaptive(82.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 7.dp, 12.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        top()
        items(sorted, key = { it.name }) { place ->
            Column(
                Modifier.clickable(role = Role.Button) { navigator.open(Screen.School(place.name, other)) }.semantics { if (place.name in news) stateDescription = "有更新" }.padding(horizontal = 4.dp, vertical = 8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Box {
                    SchoolLogo(place.name, place.school?.logo, 50.dp, Modifier.flies("school ${place.name}"))
                    if (place.name in news) Box(Modifier.align(Alignment.TopEnd).size(11.dp).background(colors.paper, CircleShape).padding(2.dp).background(colors.sun, CircleShape))
                }
                Words(place.name, Modifier.heightIn(min = 34.dp), Type.tiny, if (place.name in mine) colors.teal else colors.ink, lines = 2, align = TextAlign.Center, weight = if (place.name in mine) FontWeight.SemiBold else null)
            }
        }
    }
}
