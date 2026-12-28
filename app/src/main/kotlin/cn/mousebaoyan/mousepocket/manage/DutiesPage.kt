package cn.mousebaoyan.mousepocket.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Doubt
import cn.mousebaoyan.mousepocket.core.Duties
import cn.mousebaoyan.mousepocket.core.Flagged
import cn.mousebaoyan.mousepocket.core.FloorOf
import cn.mousebaoyan.mousepocket.core.Held
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.ProgramField
import cn.mousebaoyan.mousepocket.core.Report
import cn.mousebaoyan.mousepocket.core.Suggested
import cn.mousebaoyan.mousepocket.core.Waits
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.isAdmin
import cn.mousebaoyan.mousepocket.core.isStaff
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.HideBox
import cn.mousebaoyan.mousepocket.forum.SuggestedChanges
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.schools.said
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.top
import kotlinx.serialization.json.JsonElement

private enum class Duty(val label: String, val of: (Duties) -> List<Waits>) {
    REPORTS("举报", Duties::reports), HELD("待审核", Duties::held), SUGGESTIONS("修改建议", Duties::suggestions), FLAGS("收录有误", Duties::flags), DOUBTS("院校审核", Duties::doubts),
}

/** That something waits, among what else is to be done today. */
@Composable
fun DutiesCard(onOpen: () -> Unit) {
    val left by LocalContext.current.pocket.moderation.left.collectAsStateWithLifecycle()
    if (left.count > 0) Card { Go("${left.count} 项内容待处理", onOpen, Icons.Shield, about = Duty.entries.filter { it.of(left).isNotEmpty() }.joinToString("、") { it.label }) }
}

/** What waits for those who look after the two sites, a kind at a time (docs/experience.md §10.5). */
@Composable
fun DutiesPage() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val clock by rememberKept(Keys.clockMe)
    val kept by rememberKept(Keys.duties)
    val left by pocket.moderation.left.collectAsStateWithLifecycle()
    val decided by pocket.moderation.decided.collectAsStateWithLifecycle()
    val refresh = rememberRefresh(Unit) { pocket.moderation.refresh() }
    var more by remember { mutableStateOf(false) }
    val edits = clock?.value?.can?.edit == true
    val staff = me?.isStaff == true
    // Whoever runs one has more to do there than waits here.
    val runsForum = me?.isAdmin == true
    val runsClock = clock?.value?.can?.admin == true
    val kinds = remember(staff, edits) { Duty.entries.filter { if (it == Duty.DOUBTS) edits else staff } }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("管理") { if (runsForum || runsClock) Tap(Icons.More, "更多", { more = true }) }
        val duties = kept?.value ?: return@Column Unfetched(refresh)
        val pager = rememberPagerState { kinds.size }
        Tabs(kinds.map { kind -> kind.of(left).size.let { if (it == 0) kind.label else "${kind.label} $it" } }, pager)
        Stale(refresh, kept?.at)
        HorizontalPager(pager, Modifier.weight(1f)) { at ->
            val waiting = kinds[at].of(duties)
            Pullable(refresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding(top = 6.dp)) {
                    top()
                    if (waiting.isEmpty()) item("none") { Blank("暂无待处理的${kinds[at].label}") }
                    items(waiting, { it.id }) { one ->
                        val said = decided[one.key]
                        if (said != null) Card(Modifier.animateItem()) {
                            Item(said.words, color = colors.soft) { if (said.open) TextAction("撤销", { pocket.moderation.takeBack(one) }) }
                        } else Card(Modifier.animateItem()) {
                            when (one) {
                                is Report -> ReportCase(one)
                                is Held -> HeldCase(one)
                                is Suggested -> SuggestedCase(one)
                                is Flagged -> FlaggedCase(one)
                                is Doubt -> DoubtCase(one)
                            }
                        }
                    }
                }
            }
        }
    }
    if (more) Sheet({ more = false }) {
        if (runsForum) SheetItem("鼠洞管理后台", { more = false; navigator.open(Screen.Web("${BuildConfig.FORUM}/admin")) }, Icons.Gear, note = "数据、成员、版块、标签和徽章")
        if (runsClock) SheetItem("鼠钟管理后台", { more = false; navigator.open(Screen.Web("${BuildConfig.CLOCK}/admin/sources")) }, Icons.Gear, note = "通知来源、院校、标签和修改权限")
    }
}

/** What it is about, which leads there; more of it; and what can be decided, the last being what mostly is, beside what else there is to [see]. */
@Composable
private fun ColumnScope.Case(title: String, about: String, onOpen: () -> Unit, vararg answers: Pair<String, () -> Unit>, see: Pair<String, () -> Unit>? = null, content: @Composable ColumnScope.() -> Unit) {
    Item(title, onClick = onOpen, about = about, lines = 3) { Mark(Icons.Next, 17.dp, colors.soft.copy(alpha = 0.65f)) }
    Cell(space = 10.dp) {
        content()
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
            see?.let { (label, act) -> Box(Modifier.weight(1f)) { TextAction(label, act) } }
            answers.forEachIndexed { i, (label, act) -> Pill(label, act, look = if (i == answers.lastIndex) Look.TONAL else Look.QUIET) }
        }
    }
}

@Composable
private fun Said(text: String) = Words(text, style = Type.small)

@Composable
private fun ColumnScope.FloorCase(floor: FloorOf, said: String?, vararg answers: Pair<String, () -> Unit>, content: @Composable ColumnScope.() -> Unit) {
    val navigator = LocalNavigator.current
    Case(
        said ?: floor.excerpt.ifEmpty { "[图片]" }, "${floor.author.display_name}，「${floor.thread.title}」${floor.floor} 楼" + if (floor.deleted) "，已删除" else "",
        { navigator.open(Screen.Thread(floor.thread.id, floor.floor, title = floor.thread.title)) }, *answers, content = content,
    )
}

@Composable
private fun ColumnScope.ReportCase(report: Report) {
    val moderation = LocalContext.current.pocket.moderation
    val boost = report.boost
    val hide = (if (boost != null) "删除短评" else "隐藏") to { moderation.decide(report, if (boost != null) "已删除短评" else "已隐藏") { moderation.remove(report) } }
    FloorCase(
        report.post, boost?.let { "${it.user.display_name} 的短评：${it.body}" },
        *listOfNotNull(
            "驳回" to { moderation.decide(report, "已驳回") { moderation.settle(report, false) } },
            "标为已处理" to { moderation.decide(report, "已处理") { moderation.settle(report, true) } }, hide.takeIf { !report.held && !report.post.deleted },
        ).toTypedArray(),
    ) {
        Said("举报理由：${report.reason}")
        Words("${report.reporter.display_name}，${ago(report.created_at, rememberNow())}" + if (report.held) "，内容已先隐藏，驳回后恢复显示" else "", style = Type.small, color = colors.soft)
    }
}

@Composable
private fun ColumnScope.HeldCase(held: Held) {
    val moderation = LocalContext.current.pocket.moderation
    val navigator = LocalNavigator.current
    var hiding by remember { mutableStateOf(false) }
    Case(
        held.excerpt.ifEmpty { "[图片]" }, "${held.author.display_name}，${ago(held.created_at, rememberNow())}", { navigator.open(Screen.Thread(held.thread_id, held.floor, title = held.title)) },
        "不通过" to { hiding = true }, "通过" to { moderation.decide(held, "已通过") { moderation.pass(held, true) } },
    ) { Said(if (held.floor == 1) "新帖子「${held.title}」" else "回复「${held.title}」") }
    if (hiding) HideBox("pending", { hiding = false }) { reason -> hiding = false; moderation.decide(held, "未通过") { moderation.pass(held, false, reason) } }
}

@Composable
private fun ColumnScope.SuggestedCase(suggested: Suggested) {
    val moderation = LocalContext.current.pocket.moderation
    val navigator = LocalNavigator.current
    val thread = suggested.thread
    Case(
        thread.title, "${suggested.user.display_name} 建议修改，${ago(suggested.created_at, rememberNow())}", { navigator.open(Screen.Thread(thread.id, title = thread.title)) },
        "不同意" to { moderation.decide(suggested, "未同意") { moderation.answer(suggested, false) } }, "同意" to { moderation.decide(suggested, "已同意") { moderation.answer(suggested, true) } },
    ) { SuggestedChanges(suggested.suggestion, thread.title, thread.board, thread.tags) }
}

@Composable
private fun ColumnScope.FlaggedCase(flag: Flagged) {
    val moderation = LocalContext.current.pocket.moderation
    FloorCase(
        flag.post, null,
        "隐藏" to { moderation.decide(flag, "已隐藏") { moderation.clear(flag, false) } }, "确认无误" to { moderation.decide(flag, "已确认无误") { moderation.clear(flag, true) } },
    ) { Said("${flag.count} 人反馈收录有误") }
}

/** 鼠钟's names for what a notice says, and for what it asks about it. */
private val FIELDS = mapOf(
    "apply" to "报名时间", "apply:start" to "报名开始", "apply:end" to "报名截止", "apply:rolling" to "额满即止", "apply_url" to "报名入口", "event" to "活动时间", "event:start" to "活动开始",
    "event:end" to "活动结束", "event:mode" to "活动形式", "event:place" to "活动地点", "dates" to "其他时间安排", "degrees" to "招收类型", "majors" to "招收专业", "requirements" to "申请条件",
    "materials" to "申请材料", "assessment" to "考核方式", "quota" to "招收名额", "benefits" to "相关待遇", "contacts" to "联系方式",
)
private val DOUBTS = mapOf(
    "unparsed_date" to "原文注明了时间，但未能识别具体日期", "no_deadline" to "报名通知中未找到报名截止时间", "conflicts_edit" to "新通知的内容与人工修改的不同", "implausible" to "时间可能有误",
    "evidence_not_found" to "引用的原句未在通知中找到", "evidence_in_picture" to "内容出自图片，可能有错字", "low_confidence" to "模型对内容把握不足", "possible_duplicate" to "可能与已有的项目重复",
    "unknown_program" to "通知所属的项目不匹配", "unknown_college" to "通知所属的学院不匹配", "implausible_cohort" to "届别可能有误",
)

/** What else a notice has times for goes by its own name. */
private fun nameOf(key: String) = FIELDS[key] ?: key.substringAfter(':')

private fun said(key: String, value: JsonElement, year: Int): String = ProgramField(key, nameOf(key), value).run {
    // Where the name says which end it is, the time alone is enough.
    window?.run { if (key.endsWith(":start") || key.endsWith(":end")) (start ?: end)?.text(year) else text(year) } ?: said.joinToString("；")
}

/** Only what a yes or no settles is decided here; what has to be filled in is, on 鼠钟's own page. */
@Composable
private fun ColumnScope.DoubtCase(doubt: Doubt) {
    val moderation = LocalContext.current.pocket.moderation
    val navigator = LocalNavigator.current
    val year = rememberNow().beijingDay().year
    val (id, notice, program, field, extracted) = doubt.finding
    var merging by remember { mutableStateOf(false) }
    val others = extracted?.programs.orEmpty().filter { it.id != program?.id }
    fun answer(label: String, said: String, yes: Boolean) = label to { moderation.decide(doubt, said) { moderation.answer(doubt, yes) } }
    val elsewhere = { navigator.open(Screen.Web("${BuildConfig.CLOCK}/review?reason=${doubt.reason}")) }
    val answers = when (doubt.reason) {
        "no_deadline" -> listOf("补充" to elsewhere, answer("确认未注明", "已确认未注明", true))
        "unparsed_date" -> listOf("补充" to elsewhere, answer("无需补充", "已关闭", false))
        "possible_duplicate" -> listOf("合并" to { merging = true }, answer("保留为新项目", "已保留", true))
        "conflicts_edit" -> listOf("改正" to elsewhere, answer("保留当前内容", "已保留当前内容", false), answer("采用通知内容", "已采用", true))
        else -> if (field != null) listOf("改正" to elsewhere, answer("不采用", "未采用", false), answer("采用", "已采用", true)) else listOf("前往处理" to elsewhere)
    }
    Case(
        program?.run { (listOf(school, college).filter { it !in name } + name).joinToString(" ") } ?: extracted?.program?.name ?: notice.title, DOUBTS[doubt.reason] ?: "需要核对",
        { if (program != null) navigator.open(Screen.Program(program.id)) else navigator.open(Screen.Snapshot(notice.snapshot_id)) }, *answers.toTypedArray(),
        see = "查看通知" to { navigator.open(Screen.Snapshot(notice.snapshot_id)) },
    ) {
        if (field != null) {
            val new = said(field.key, field.value, year)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Words(nameOf(field.key), style = Type.small, color = colors.soft)
                Words(new, Modifier.weight(1f), Type.small)
            }
            field.now?.let { said(field.key, it, year) }?.takeIf { it != new }?.let { Words("当前为 $it", style = Type.small, color = colors.soft) }
        }
        for (quote in field?.evidence.orEmpty().map { it.quote } + extracted?.program?.unresolved_dates.orEmpty().map { it.text }) {
            Words("“$quote”", Modifier.fillMaxWidth().background(colors.bubble, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp), Type.small)
        }
        if (doubt.reason == "possible_duplicate") for (one in others.filter { extracted?.isLike(it) == true }) Said("已有项目：${one.name}" + one.apply?.let { "，报名时间 ${it.text(year)}" }.orEmpty())
    }
    if (merging && extracted != null) Sheet({ merging = false }, "合并到") {
        for (one in others.sortedByDescending(extracted::isLike)) SheetPick(
            one.name, false, { merging = false; moderation.decide(doubt, "已合并") { moderation.answer(doubt, true, one.id) } },
            listOfNotNull(extracted.colleges.find { it.id == one.college_id }?.name, "${one.cohort} 届", KINDS[one.kind]).joinToString("，"),
        )
    }
}
