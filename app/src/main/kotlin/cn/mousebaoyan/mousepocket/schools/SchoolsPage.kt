package cn.mousebaoyan.mousepocket.schools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.School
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
import cn.mousebaoyan.mousepocket.plan.PlanBody
import cn.mousebaoyan.mousepocket.plan.WantButton
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.PickedAgain
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Press
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.SearchBar
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Unfold
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberListOf
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.slice
import cn.mousebaoyan.mousepocket.ui.sliced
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
    val pager = rememberPagerState(remember { if (pocket.plans.plan.value.isEmpty()) Part.TIME.ordinal else Part.PLAN.ordinal }) { Part.entries.size }
    val current = currentCohort(now)
    var other by rememberSaveable { mutableStateOf<Int?>(null) }
    val cohort = other ?: choices.cohort ?: current
    var narrow by rememberSaveable { mutableStateOf(Narrow(directions = choices.directions)) }
    var filtering by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        SearchBar("搜索学校、学院和项目", { navigator.open(Screen.Search()) }) {
            Row(
                Modifier.height(50.dp).clip(CircleShape).background(colors.card).clickable(role = Role.DropdownList, onClickLabel = "选择届别") { choosing = true }.padding(start = 18.dp, end = 13.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
            ) {
                Words("$cohort 届", style = Type.button)
                Mark(Icons.Down, 17.dp, colors.soft)
            }
        }
        Row(Modifier.fillMaxWidth().padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Tabs(remember { Part.entries.map { it.label } }, pager, Modifier.weight(1f), 28.dp)
            AnimatedVisibility(pager.currentPage == Part.TIME.ordinal, enter = fadeIn(), exit = fadeOut()) {
                Press({ filtering = true }, CircleShape, inside = Modifier.background(if (narrow.count > 0) colors.tealWash else Color.Transparent).padding(horizontal = 11.dp, vertical = 6.dp)) {
                    Mark(Icons.Filter, 19.dp, if (narrow.count > 0) colors.teal else colors.soft)
                    Words(if (narrow.count > 0) "筛选 ${narrow.count}" else "筛选", style = Type.small, color = if (narrow.count > 0) colors.teal else colors.soft, weight = FontWeight.Medium)
                }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(Modifier.fillMaxSize()) {
                when (Part.entries[page]) {
                    Part.TIME -> TimeBody(cohort, other, narrow, now, page == pager.currentPage)
                    Part.SCHOOLS -> SchoolGrid(cohort, other, now)
                    Part.PLAN -> PlanBody(now, page == pager.currentPage)
                }
            }
        }
    }
    if (choosing) Sheet({ choosing = false }, "选择届别") {
        for (year in listOf(current + 1, current, current - 1, current - 2)) {
            SheetPick("$year 届", year == cohort, { other = year; choosing = false }, "${year - 1} 年保研" + if (year == current) "，正在报名" else "")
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
private fun TimeBody(cohort: Int, other: Int?, narrow: Narrow, now: Long, again: Boolean) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val table by rememberKept(Keys.programs(cohort))
    val expected by rememberKept(Keys.expected(cohort))
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val refresh = rememberRefresh(cohort) {
        together({ pocket.schools.refreshPrograms(cohort) }, { pocket.schools.refreshExpected(cohort) }, { pocket.schools.refreshSchools() })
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
    val mine = remember(plan) { plan.associateBy { it.program.id } }
    val following = rememberFollowing()
    var opened by rememberSaveable(cohort) { mutableStateOf(emptyList<String>()) }
    var past by rememberSaveable(cohort) { mutableStateOf(false) }
    val list = rememberListOf(cohort, narrow)
    PickedAgain(Tab.SCHOOLS, list, refresh, again)
    Stale(refresh, table?.at)
    Pullable(refresh) {
        if (table == null) {
            Unfetched(refresh)
            return@Pullable
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            top()
            if (quiet && going.isNotEmpty()) item { Heading("报名中", Modifier.padding(horizontal = 24.dp), top = 10.dp) }
            for ((day, programs) in dated) {
                if (!quiet) item("day $day") { DayHeading(day, today, programs.size) }
                val key = day.toString()
                val all = quiet || programs.size <= A_DAY || key in opened
                val some = if (all) programs else programs.take(A_DAY - 1)
                itemsIndexed(some, key = { _, it -> it.id }) { i, it ->
                    // Off season they are few, and one card whatever their days.
                    val first = i == 0 && (!quiet || day == dated.firstKey())
                    val last = all && i == some.lastIndex && (!quiet || day == dated.lastKey())
                    Box(Modifier.slice(first, last)) { ProgramRow(it, now, mine[it.id], underDay = !quiet) { navigator.open(Screen.Program(it.id, it)) } }
                }
                if (!all) item("more $day") { Box(Modifier.slice(last = true)) { Unfold("还有 ${programs.size - A_DAY + 1} 个", false, { opened = opened + key }) } }
            }
            if (undated.isNotEmpty()) {
                item("undated") { Heading("截止时间未注明", Modifier.padding(horizontal = 24.dp)) }
                sliced(undated, { it.id }) { ProgramRow(it, now, mine[it.id]) { navigator.open(Screen.Program(it.id, it)) } }
            }
            expected(next, other, today, following)
            if (going.isEmpty() && next.isEmpty()) item("none") {
                Blank(if (narrow.count > 0) "暂无符合条件的项目" else "$cohort 届暂无项目，学院发布通知后会显示在这里")
            }
            if (closed.isNotEmpty()) {
                item("closed") { Box(Modifier.padding(top = 14.dp).slice(first = true, last = !past)) { Unfold("已截止的 ${closed.size} 个", past, { past = !past }, color = colors.soft) } }
                if (past) itemsIndexed(closed, key = { _, it -> it.id }) { i, it -> Box(Modifier.slice(last = i == closed.lastIndex)) { ProgramRow(it, now, mine[it.id]) { navigator.open(Screen.Program(it.id, it)) } } }
            }
        }
    }
}

@Composable
private fun DayHeading(day: LocalDate, today: LocalDate, count: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 20.dp, bottom = 9.dp).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(9.dp)) {
        Words(if (day == today) "今天截止" else day.text(today.year), Modifier.alignByBaseline(), Type.section, if (day == today) colors.clay else colors.ink)
        Words(if (day == today) day.text(today.year) else "${day.weekday}，${daysAway(day, today)}", Modifier.weight(1f).alignByBaseline(), Type.small, colors.soft)
        Words("$count 个", Modifier.alignByBaseline(), Type.small, colors.soft)
    }
}

/** Who usually puts out notices next, going by the cohort before, a third of a month at a time. */
private fun LazyListScope.expected(expected: List<Expected>, other: Int?, today: LocalDate, following: Following) {
    if (expected.isEmpty()) return
    item("expected") {
        Card { Item("根据上一届推算的发布时间", about = "关注后，学院发布通知时会提醒你", lead = { Lead(Icons.Bell, Tone.SUN) }) }
    }
    for ((time, items) in expected.groupBy { it.published }) {
        item("expected $time") { Heading("预计 ${time.text(today.year)}发布", Modifier.padding(horizontal = 24.dp)) }
        sliced(items, { "expected ${it.college.id} ${it.kind}" }) { ExpectedRow(it, other, following) }
    }
}

@Composable
private fun ExpectedRow(item: Expected, cohort: Int?, following: Following) {
    val navigator = LocalNavigator.current
    val school = item.college.school
    Item(
        school.name, onClick = { navigator.open(Screen.College(item.college.id, cohort)) }, about = "${item.college.name} ${KINDS[item.kind].orEmpty()}",
        lead = { SchoolLogo(school.name, school.logo, 40.dp) }, lines = 1, aboutLines = 1,
    ) { FollowCollege(following, school.name, item.college.id) }
}

/** What one follows, for the rows of a page: known once for all of them. */
class Following(val colleges: Set<Int>, private val schools: Map<String, School>) {
    fun school(name: String) = schools[name]
}

@Composable
fun rememberFollowing(): Following {
    val pocket = LocalContext.current.pocket
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    return remember(follows, places) { Following(follows.mapTo(HashSet()) { it.college.id }, places.mapNotNull { it.school }.associateBy { it.name }) }
}

@Composable
fun FollowCollege(following: Following, schoolName: String, collegeId: Int, onCard: Boolean = true) {
    val pocket = LocalContext.current.pocket
    val on = collegeId in following.colleges
    val school = following.school(schoolName)
    Pill(if (on) "已关注" else "关注", {
        pocket.signIn.then {
            school?.let { pocket.scope.launch { pocket.schools.follow(it, collegeId, !on) } }
            if (!on) pocket.asking.value = Kind.COLLEGE
        }
    }, look = if (!on) Look.TONAL else if (onCard) Look.DONE else Look.QUIET, icon = Icons.Check.takeIf { on }, enabled = school != null)
}

/** A program: its school alone on the first line, as colleges' names are long, and the time never cut. */
@Composable
fun ProgramRow(program: Program, now: Long, mine: Planned?, modifier: Modifier = Modifier, withSchool: Boolean = true, underDay: Boolean = false, onOpen: () -> Unit) {
    val year = now.beijingDay().year
    Row(modifier.fillMaxWidth().cell().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (withSchool) SchoolLogo(program.school.name, program.school.logo, 40.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Words(if (withSchool) program.school.name else "${program.college.name} ${KINDS[program.kind].orEmpty()}", style = Type.item, lines = 1)
            if (withSchool) Words("${program.college.name} ${KINDS[program.kind].orEmpty()}", style = Type.small, color = colors.soft, lines = 1)
            Words(program.closing(now, year, underDay), style = Type.small, color = if (program.status(now) == Status.CLOSED) colors.soft else colors.clay, lines = 1)
            val notes = listOfNotNull("额满即止".takeIf { program.apply?.rolling == true }, "有争议，请以原文为准".takeIf { program.disputed })
            if (notes.isNotEmpty()) Words(notes.joinToString("，"), style = Type.tiny, color = colors.soft)
        }
        if (program.status(now) != Status.CLOSED || mine != null) WantButton(program, mine)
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

/**
 * Every school 鼠钟 has, by its emblem: those followed first, then the most talked about. The forum's tags
 * for others hold much that is no school, such as 港校, and are found by searching.
 */
@Composable
private fun SchoolGrid(cohort: Int, other: Int?, now: Long) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val all by pocket.schools.places.collectAsStateWithLifecycle()
    val places = remember(all) { all.filter { it.school != null } }
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val programs = rememberKept(Keys.programs(cohort)).value?.value.orEmpty()
    val talked by rememberKept(Keys.newThreads)
    val mine = follows.mapTo(HashSet()) { it.school.name }
    val refresh = rememberRefresh(Unit) { together({ pocket.schools.refreshSchools() }, { pocket.threads.refreshTags() }) }
    if (places.isEmpty()) return Unfetched(refresh)
    // A notice of these three days, or a thread 今天 has as new.
    val news = remember(places, programs, talked, now.beijingDay()) {
        val since = now.beijingDay().minusDays(3).toString()
        val noticed = programs.filter { (it.notice.published_on ?: "") >= since }.mapTo(HashSet()) { it.school.name }
        val tags = talked?.value?.items.orEmpty().flatMapTo(HashSet()) { it.tags }
        places.filter { place -> place.name in noticed || place.tags.any { it.name in tags } }.mapTo(HashSet()) { it.name }
    }
    val sorted = remember(places, mine) { places.sortedWith(compareBy<Place> { it.name !in mine }.thenByDescending { it.threads }) }
    LazyVerticalGrid(GridCells.Adaptive(82.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 7.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        top()
        items(sorted, key = { it.name }) { place ->
            Column(
                Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { navigator.open(Screen.School(place.name, other)) }.semantics { if (place.name in news) stateDescription = "有更新" }.padding(horizontal = 4.dp, vertical = 8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Box {
                    SchoolLogo(place.name, place.school?.logo, 50.dp)
                    if (place.name in news) Box(Modifier.align(Alignment.TopEnd).size(11.dp).background(colors.paper, CircleShape).padding(2.dp).background(colors.sun, CircleShape))
                }
                Words(place.name, Modifier.heightIn(min = 34.dp), Type.tiny, if (place.name in mine) colors.teal else colors.ink, lines = 2, align = TextAlign.Center, weight = if (place.name in mine) FontWeight.SemiBold else null)
            }
        }
        item("more", { GridItemSpan(maxLineSpan) }) {
            Card(Modifier.padding(top = 10.dp)) { Go("求收录", { navigator.open(Screen.Requests()) }, Icons.Plus, Tone.SUN, about = "可以提交未列出的学校和学院") }
        }
    }
}
