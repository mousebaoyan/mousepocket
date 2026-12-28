package cn.mousebaoyan.mousepocket.schools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.ProgramDetail
import cn.mousebaoyan.mousepocket.core.ProgramField
import cn.mousebaoyan.mousepocket.core.ProgramVersion
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.Status
import cn.mousebaoyan.mousepocket.core.Window
import cn.mousebaoyan.mousepocket.core.asProgram
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.daysAway
import cn.mousebaoyan.mousepocket.core.deadline
import cn.mousebaoyan.mousepocket.core.deadlineDay
import cn.mousebaoyan.mousepocket.core.firstDay
import cn.mousebaoyan.mousepocket.core.heat
import cn.mousebaoyan.mousepocket.core.lastDay
import cn.mousebaoyan.mousepocket.core.status
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.data.AlarmChoices
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.forum.TopicRow
import cn.mousebaoyan.mousepocket.manage.ProgramSheet
import cn.mousebaoyan.mousepocket.plan.StageSheet
import cn.mousebaoyan.mousepocket.plan.goApply
import cn.mousebaoyan.mousepocket.plan.want
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.AlarmSheet
import cn.mousebaoyan.mousepocket.remind.MomentSheet
import cn.mousebaoyan.mousepocket.remind.rung
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Foot
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Press
import cn.mousebaoyan.mousepocket.ui.Reachable
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tick
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Turning
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.leaveFor
import cn.mousebaoyan.mousepocket.ui.openLink
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberLook
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.screen
import cn.mousebaoyan.mousepocket.ui.share
import cn.mousebaoyan.mousepocket.ui.toggleable
import java.time.LocalDate
import kotlinx.coroutines.launch

/** One program (docs/experience.md §6.4). */
@Composable
fun ProgramPage(screen: Screen.Program) {
    val id = screen.id
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val now = rememberNow()
    val year = now.beijingDay().year
    val kept by rememberKept(Keys.program(id))
    val versions by rememberKept(Keys.versions(id))
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val planned = plan.find { it.program.id == id }
    val refresh = rememberRefresh(id) { pocket.schools.openProgram(id) }
    LaunchedEffect(id) { pocket.alarms.seen(id) }
    var staging by remember { mutableStateOf(false) }
    var ringing by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(emptyList<Moment>()) }
    var more by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    val can = rememberKept(Keys.clockMe).value?.value?.can
    val program = kept?.value
    // What a list had of it is there at once; the rest comes with the details.
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val table = rememberKept(Keys.programs(choices.cohort ?: currentCohort(now))).value?.value.orEmpty()
    val brief = remember(program, planned, table.size) { program?.asProgram() ?: planned?.program ?: table.find { it.id == id } ?: screen.brief }
    val place = places.find { it.name == brief?.school?.name }
    val query = place?.tag?.let { ThreadQuery(tags = listOf(it.name)) }
    val threads = if (query == null) null else rememberKept(Keys.threads(query)).value
    val seen by rememberKept(Keys.seen)
    val alarms by rememberKept(Keys.alarms)
    val look = rememberLook()
    LaunchedEffect(query) { if (query != null) pocket.scope.launch { pocket.threads.refresh(query) } }
    val list = rememberLazyListState()
    val headGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    var reporting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(brief?.let { "${it.school.name} ${it.college.name}" }.orEmpty(), titleShown = headGone) {
            if (planned != null) Tap(Icons.Bell, "项目提醒", { ringing = true })
            if (program != null) Tap(Icons.More, "更多", { more = true })
        }
        Stale(refresh, kept?.at)
        if (brief == null) return@Column Unfetched(refresh)
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(bottom = 16.dp)) {
            item("head") {
                Row(Modifier.fillMaxWidth().padding(horizontal = SIDE).clip(CARD).clickable { navigator.open(Screen.School(brief.school.name)) }.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    SchoolLogo(brief.school.name, brief.school.logo, 56.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                        Words(brief.school.name, Modifier.semantics { heading() }, Type.page.copy(fontSize = 20.sp))
                        Words("${brief.college.name} ${KINDS[brief.kind].orEmpty()}", style = Type.small, color = colors.soft)
                    }
                    Mark(Icons.Next, 17.dp, colors.soft)
                }
                Countdown(brief, now)
                if (brief.disputed) Words("该信息存在争议，请以原文为准", Modifier.padding(horizontal = 28.dp), Type.small, colors.red)
            }
            if (program == null) {
                item("details") { Unfetched(refresh) }
                return@LazyColumn
            }
            item("times") {
                val here = planned ?: Planned(program.asProgram(), Stage.WANT.key, detail = program)
                val rung = remember(planned, alarms, choices, look) { planned?.rung(alarms?.value ?: AlarmChoices(), choices.rings, pocket.notices).orEmpty() }
                Times(here, program, now, year, rung) { moments ->
                    signIn.then {
                        // Only what is in the plan is reminded of.
                        if (planned == null) pocket.want(here.program)
                        about = moments
                    }
                }
            }
            val materials = program.field("materials")
            if (materials != null) item("materials") { Materials(id, materials, versions?.value.orEmpty()) }
            val facts = listOf("degrees", "quota", "event:mode", "event:place").mapNotNull(program::field)
            if (facts.isNotEmpty()) item("facts") { Facts(facts) }
            for (key in listOf("requirements", "assessment", "majors", "benefits", "contacts")) {
                val field = program.field(key) ?: continue
                item(key) { FieldCard(field) }
            }
            val changed = versions?.value.orEmpty().filter { it.number > 1 && it.replaced.isNotEmpty() }
            if (changed.isNotEmpty()) item("changes") { Changes(changed, year) }
            item("notice") {
                Card(title = "通知原文") {
                    Go(
                        program.notice.title.ifEmpty { program.name }, { navigator.openLink(context, program.notice.url) }, Icons.Draft, Tone.SKY, to = To.OUT,
                        about = listOfNotNull(program.notice.published_on?.let { "${LocalDate.parse(it).text(year)} 发布" }, "原文已删除，可查看快照".takeIf { program.notice.removed }).joinToString("，").ifEmpty { null },
                    )
                    val snapshot = program.fields.firstNotNullOfOrNull { it.version?.snapshot_id }
                    if (snapshot != null) Go("快照", { signIn.then { navigator.open(Screen.Snapshot(snapshot)) } }, Icons.Copy, Tone.PLUM, about = "学院删除原文后仍可查看")
                }
            }
            val topics = threads?.value?.items.orEmpty().filter { it.pinned == 0 }.sortedByDescending { it.heat }.take(3)
            if (query != null && topics.isNotEmpty()) item("talk") {
                Card(title = "${program.school.name}相关讨论", action = "全部", onAction = { navigator.open(Screen.Threads(query.tags.single(), tag = query.tags.single())) }) {
                    for (topic in topics) key(topic.id) { TopicRow(topic, now, seen?.value.orEmpty(), { navigator.open(topic.screen()) }) }
                }
            }
            item("ask") {
                Card { Go("向往届同学提问", { signIn.then { navigator.open(Screen.Write(tags = listOfNotNull(place?.tag?.name), title = "${program.school.name}${program.college.name}${KINDS[program.kind].orEmpty()}")) } }, Icons.Bubble) }
            }
        }
        val open = brief.status(now) != Status.CLOSED
        Foot {
            if (planned != null) Pill(planned.stage.label, { staging = true }, Modifier.weight(1f), Look.DONE, wide = true)
            else if (open) Pill("想报", { signIn.then { pocket.want(brief) } }, Modifier.weight(1f), Look.TONAL, wide = true)
            val url = program?.applyUrl
            if (open && program == null) Pill("前往报名", {}, Modifier.weight(1.4f), enabled = false, wide = true)
            else if (open && url != null) Pill(if (planned == null || planned.stage == Stage.WANT) "前往报名" else "报名入口", { context.goApply(planned ?: Planned(brief, Stage.WANT.key, detail = program), url) }, Modifier.weight(1.4f), if (planned == null || planned.stage == Stage.WANT) Look.FILLED else Look.QUIET, wide = true)
            else Pill("查看原文", { navigator.openLink(context, brief.notice.url) }, Modifier.weight(1.4f), if (open) Look.FILLED else Look.QUIET, wide = true)
        }
    }
    if (staging && planned != null) StageSheet(planned) { staging = false }
    if (ringing && planned != null) AlarmSheet(planned) { ringing = false }
    if (about.isNotEmpty() && planned != null) MomentSheet(planned, about) { about = emptyList() }
    if (managing && can != null) ProgramSheet(id, can) { managing = false }
    if (more && program != null) Sheet({ more = false }) {
        SheetItem("在浏览器中查看原文", { more = false; context.leaveFor(program.notice.url) }, Icons.Out)
        SheetItem("反馈信息有误", { more = false; signIn.then { reporting = true } }, Icons.Flag)
        if (can?.edit == true) SheetItem("管理", { more = false; managing = true }, Icons.Shield)
        SheetItem("分享", {
            more = false
            context.share("${program.school.name} ${program.college.name} ${KINDS[program.kind].orEmpty()}\n${BuildConfig.CLOCK}/programs/$id")
        }, Icons.Share)
    }
    if (reporting && program != null) ReportSheet(program) { reporting = false }
}

/** How long is left, large, as it is what one came to see. */
@Composable
private fun Countdown(program: Program, now: Long) {
    val end = program.apply?.end
    val start = program.apply?.start
    val year = now.beijingDay().year
    val status = program.status(now)
    Column(Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 8.dp).clip(CARD).background(if (status == Status.OPEN && end != null) colors.clayWash else colors.card).padding(horizontal = 20.dp, vertical = 18.dp), Arrangement.spacedBy(2.dp)) {
        when {
            status == Status.CLOSED -> {
                Words("报名已截止", style = Type.title)
                end?.let { Words(it.text(year), style = Type.small, color = colors.soft) }
            }
            status == Status.UPCOMING && start != null -> {
                Words("${timeLeft(program.apply_start!!, now)}后开始报名", style = Type.page)
                Words(Window(start, end).text(year), style = Type.small, color = colors.soft)
            }
            end != null -> {
                Words(timeLeft(end.deadline(), now), style = Type.hero.copy(fontSize = 32.sp, fontFeatureSettings = "tnum"), color = colors.clay)
                Words("${end.text(year)} 截止" + if (program.apply?.rolling == true) "，额满即止，请尽早报名" else "", style = Type.small, color = colors.clay)
            }
            else -> Words(if (program.apply?.rolling == true) "额满即止，请尽早报名" else "通知未注明截止时间", style = Type.title)
        }
    }
}

/** What happens when, down a line, what is past fading; each to come can be reminded of. [rung] are those that will be. */
@Composable
private fun Times(planned: Planned, program: ProgramDetail, now: Long, year: Int, rung: Set<String>, onRemind: (List<Moment>) -> Unit) {
    val today = now.beijingDay()
    val rows = buildList {
        val apply = Window(program.field("apply:start")?.window?.start, program.field("apply:end")?.window?.end)
        if (apply.start != null || apply.end != null) add(Triple("apply", "报名", apply))
        program.fields.filter { it.field.startsWith("dates:") }.forEach { field -> field.window?.let { add(Triple(field.field, field.label, it)) } }
        val event = Window(program.field("event:start")?.window?.start, program.field("event:end")?.window?.end)
        if (event.start != null || event.end != null) add(Triple("event", "活动", event))
    }.sortedBy { (_, _, window) -> (window.end ?: window.start)!!.lastDay }
    if (rows.isEmpty()) return
    val moments = listOfNotNull(planned.opening, planned.deadline) + planned.dates
    Card(title = "时间") { Column(Modifier.cell().padding(start = 20.dp, end = 4.dp, top = 16.dp, bottom = 3.dp)) {
        rows.forEachIndexed { index, (key, label, window) ->
            val last = (window.end ?: window.start)!!
            val past = last.lastDay < today
            val ahead = moments.filter { it.key.startsWith("$key:") && it.over > now }
            val set = ahead.any { it.key in rung }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(13.dp)) {
                Box(Modifier.width(11.dp).fillMaxHeight(), Alignment.TopCenter) {
                    if (index < rows.size - 1) Box(Modifier.padding(top = 12.dp).width(1.5.dp).fillMaxHeight().background(colors.line))
                    Box(Modifier.padding(top = 8.dp).size(9.dp).background(if (past) colors.line else if (key == "apply") colors.clay else colors.teal, CircleShape))
                }
                Column(Modifier.weight(1f).padding(bottom = 13.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Words(label, Modifier.alignByBaseline(), color = if (past) colors.soft else colors.ink, weight = FontWeight.Medium)
                        val away = when {
                            past -> null
                            key == "apply" -> daysAway((window.start?.takeIf { it.firstDay > today } ?: last).deadlineDay, today)
                            window.start?.let { it.firstDay < today } == true -> "进行中"
                            else -> daysAway((window.start ?: last).firstDay, today)
                        }
                        away?.let { Words(it, Modifier.alignByBaseline(), Type.tiny, if (key == "apply") colors.clay else colors.teal) }
                    }
                    Words(window.text(year), style = Type.small, color = colors.soft)
                }
                if (ahead.isNotEmpty()) Tap(if (set) Icons.BellFilled else Icons.Bell, if (set) "$label，提醒已设置" else "设置${label}提醒", { onRemind(ahead) }, color = if (set) colors.teal else colors.soft.copy(alpha = 0.6f), size = 19.dp)
            }
        }
    } }
}

/** What to hand in, ticked off as it is got ready; only this phone knows how far one is. */
@Composable
private fun Materials(id: Int, field: ProgramField, versions: List<ProgramVersion>) {
    val pocket = LocalContext.current.pocket
    val ready by rememberKept(Keys.materials(id))
    val done = ready?.value.orEmpty()
    val items = field.texts
    Card(title = "材料", note = if (items.size > 1) "已准备 ${items.count { it in done }} / ${items.size}" else null) {
        for (item in items) {
            val on = item in done
            Row(
                Modifier.fillMaxWidth().cell().toggleable(on, role = Role.Checkbox) { pocket.scope.launch { pocket.store.update(Keys.materials(id), emptySet()) { if (item in it) it - item else it + item } } }.heightIn(min = 52.dp).padding(horizontal = EDGE, vertical = 13.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                Tick(on, Modifier.padding(top = 1.dp))
                Words(item, Modifier.weight(1f), color = if (on) colors.soft else colors.ink)
            }
        }
        // Forms to fill in come with the notice; what comes with results is lists of names.
        val files = versions.filter { it.role != "result" }.flatMap { version -> version.attachments.filter { it.size != null && !it.content_type.startsWith("image/") && '.' in it.file }.map { version.snapshot.id to it } }.distinctBy { it.second.file }
        for ((snapshot, file) in files) AttachmentRow(snapshot, file)
    }
}

/** Its items as people say them. */
val ProgramField.said: List<String>
    get() = when (field) {
        "degrees" -> listOf(texts.joinToString("、") { DEGREES[it] ?: it })
        "event:mode" -> texts.map { MODES[it] ?: it }
        else -> texts
    }

/** What takes a few words each: how many, where, in what way. */
@Composable
private fun Facts(fields: List<ProgramField>) {
    Card(title = "基本信息") {
        for (field in fields) {
            var proof by rememberSaveable(field.field) { mutableStateOf(false) }
            Column(Modifier.cell()) {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = field.evidence.isNotEmpty(), role = Role.Button, onClickLabel = if (proof) "收起原文" else "查看原文") { proof = !proof }.heightIn(min = 52.dp).padding(horizontal = EDGE, vertical = 13.dp),
                    Arrangement.spacedBy(14.dp),
                ) {
                    Words(field.label, Modifier.width(66.dp).alignByBaseline(), Type.small, colors.soft)
                    Words(field.said.joinToString("；"), Modifier.weight(1f).alignByBaseline())
                }
                Folds(proof) { Proof(field, Modifier.padding(start = EDGE, end = EDGE, bottom = 14.dp)) }
            }
        }
    }
}

/** A field, with the words of the notice it comes from one tap away. */
@Composable
private fun FieldCard(field: ProgramField) {
    var proof by rememberSaveable(field.field) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = SIDE + 6.dp, top = 18.dp, bottom = 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Words(field.label, Modifier.weight(1f).semantics { heading() }, Type.section)
        if (field.evidence.isNotEmpty()) Press({ proof = !proof }, CircleShape, height = 38.dp, inside = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
            Words("原文", style = Type.small, color = colors.soft)
            Turning(proof)
        } else Spacer(Modifier.height(38.dp))
    }
    Card { Column(Modifier.fillMaxWidth().cell().padding(top = 14.dp, bottom = 8.dp)) {
        val texts = field.said
        SelectionContainer {
            if (field.field == "majors" && texts.all { it.length <= 14 }) FlowRow(Modifier.padding(horizontal = EDGE).padding(top = 2.dp, bottom = 8.dp), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) {
                for (text in texts) Words(text, Modifier.background(colors.bubble, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp), Type.small)
            } else Column(Modifier.padding(horizontal = EDGE).padding(bottom = 6.dp), Arrangement.spacedBy(6.dp)) {
                for (text in texts) Row {
                    if (texts.size > 1) Box(Modifier.padding(top = 10.dp, end = 10.dp).size(6.dp).background(colors.sun, CircleShape))
                    Reachable(text)
                }
            }
        }
        Folds(proof) { Proof(field, Modifier.padding(start = EDGE, end = EDGE, top = 4.dp, bottom = 8.dp)) }
    } }
}
/** What the notice says, word for word. */
@Composable
private fun Proof(field: ProgramField, modifier: Modifier = Modifier) {
    SelectionContainer {
        Column(modifier.fillMaxWidth().background(colors.bubble, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(6.dp)) {
            for (evidence in field.evidence) Words(evidence.quote, style = Type.small, color = colors.soft)
        }
    }
}

private val DEGREES = mapOf("master" to "硕士", "direct_phd" to "直博")
private val MODES = mapOf("online" to "线上", "offline" to "线下", "hybrid" to "线上和线下")

/** What later notices changed: 截止 6月30日 → 7月5日. */
@Composable
private fun Changes(versions: List<ProgramVersion>, year: Int) {
    Card(title = "变更记录") { for (version in versions) {
        Cell(space = 3.dp) {
            for (change in version.replaced) {
                val before = ProgramField(change.field, "", change.before)
                val after = ProgramField(change.field, "", change.after)
                val label = LABELS[change.field] ?: change.field.removePrefix("dates:")
                val times = before.window != null && after.window != null
                Words(if (times) "$label：${plain(before.window!!, year)} → ${plain(after.window!!, year)}" else "${label}已变更")
            }
            Words("依据「${version.notice.title}」", style = Type.small, color = colors.soft, lines = 2)
        }
    } }
}

/** One moment by itself, without the 至 of a window. */
private fun plain(window: Window, year: Int) =
    if (window.start == null) window.end!!.text(year) else if (window.end == null) window.start!!.text(year) else window.text(year)

private val LABELS = mapOf(
    "apply:start" to "报名开始", "apply:end" to "报名截止", "event:start" to "活动开始", "event:end" to "活动结束", "event:place" to "活动地点", "event:mode" to "活动形式",
    "apply_url" to "报名入口", "degrees" to "招收类型", "majors" to "招收专业", "requirements" to "申请条件", "materials" to "申请材料", "assessment" to "考核方式",
    "quota" to "招收名额", "benefits" to "相关待遇", "contacts" to "联系方式",
)
