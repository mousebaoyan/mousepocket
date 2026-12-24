package cn.mousebaoyan.mousepocket.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.Clash
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.brief
import cn.mousebaoyan.mousepocket.core.clashes
import cn.mousebaoyan.mousepocket.core.daysAway
import cn.mousebaoyan.mousepocket.core.firstDay
import cn.mousebaoyan.mousepocket.core.inOrder
import cn.mousebaoyan.mousepocket.core.lastDay
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Slidable
import cn.mousebaoyan.mousepocket.ui.Slide
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.flies
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.top
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** 计划: what is applied to, by what comes next (docs/experience.md §6.5). */
@Composable
fun PlanBody(now: Long) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val kept by rememberKept(Keys.plan)
    val plan = kept?.value.orEmpty()
    var byStage by rememberSaveable { mutableStateOf(false) }
    val refresh = rememberRefresh(signIn.signedIn) { if (pocket.account.signedIn()) pocket.plans.refresh() }
    val clashing = remember(plan) { clashes(plan) }
    val list = rememberLazyListState()
    LaunchedEffect(navigator.again) { if (navigator.again > 0) if (list.canScrollBackward) list.animateScrollToItem(0) else refresh.go() }
    // Kept from before their session ended, it is still theirs to look at.
    if (!signIn.signedIn && plan.isEmpty()) return Blank("登录后，想报的项目会记录在这里，包括下一步安排、时间和冲突提示", action = "登录", onAction = { signIn.then {} })
    Stale(refresh, kept?.at)
    Pullable(refresh) {
        if (plan.isEmpty()) return@Pullable LazyColumn(Modifier.fillMaxSize()) {
            item { Blank("计划为空。在项目页点击「想报」即可加入，截止前会提醒你", action = "查看报名中的项目", onAction = { navigator.open(Screen.Search("报名中")) }) }
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            top()
            item("events") { Events(plan, now) }
            item("order") {
                Row(Modifier.padding(horizontal = EDGE), Arrangement.spacedBy(8.dp)) {
                    Chip("按时间", !byStage, { byStage = false })
                    Chip("按进度", byStage, { byStage = true })
                }
            }
            if (byStage) for (stage in Stage.entries) {
                val some = plan.filter { it.stage == stage }
                if (some.isEmpty()) continue
                item("stage ${stage.key}") { Heading("${stage.label}，${some.size} 个", Modifier.padding(horizontal = EDGE)) }
                items(some.inOrder(now), key = { it.program.id }) { PlanRow(it, now, clashing[it.program.id].orEmpty(), Modifier.animateItem()) }
            } else {
                val (going, over) = plan.inOrder(now).partition { !it.stage.done }
                items(going, key = { it.program.id }) { PlanRow(it, now, clashing[it.program.id].orEmpty(), Modifier.animateItem()) }
                if (over.isNotEmpty()) item("over") { Heading("已结束", Modifier.padding(horizontal = EDGE)) }
                items(over, key = { it.program.id }) { PlanRow(it, now, emptyList(), Modifier.animateItem()) }
            }
            if (plan.any { it.stage == Stage.EXCELLENT }) item("story") { Story(plan) }
        }
    }
}

@Composable
private fun PlanRow(planned: Planned, now: Long, clashing: List<Clash>, modifier: Modifier = Modifier) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val haptics = LocalHapticFeedback.current
    val program = planned.program
    val today = now.beijingDay()
    val next = planned.next(now)
    var staging by remember { mutableStateOf(false) }
    var noting by remember { mutableStateOf(false) }
    val further = planned.stage.next
    Slidable(
        toRight = further?.let { Slide(it.label, Icons.Check) { haptics.performHapticFeedback(HapticFeedbackType.Confirm); pocket.move(program, it, "${program.school.name}：${it.label}") } },
        toLeft = Slide("备注", Icons.Edit) { noting = true }, modifier = modifier,
    ) {
        Column(Modifier.fillMaxWidth().clickable { navigator.open(Screen.Program(program.id)) }.padding(horizontal = EDGE, vertical = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SchoolLogo(program.school.name, program.school.logo, 38.dp, Modifier.flies("program ${program.id}"))
                Column(Modifier.weight(1f)) {
                    Words(program.school.name, lines = 1)
                    Words("${program.college.name} ${KINDS[program.kind].orEmpty()}", style = Type.small, color = colors.soft, lines = 1)
                }
                Words(
                    planned.stage.label,
                    Modifier.clip(CircleShape).background(if (planned.stage == Stage.EXCELLENT) colors.apricot else if (planned.stage == Stage.WANT || planned.stage.done) colors.bubble else colors.tealWash)
                        .clickable(onClickLabel = "更改进度") { staging = true }.padding(horizontal = 12.dp, vertical = 7.dp),
                    Type.tiny, if (planned.stage == Stage.EXCELLENT) Color(0xFF1F2A28) else if (planned.stage == Stage.WANT || planned.stage.done) colors.soft else colors.teal, weight = FontWeight.SemiBold,
                )
            }
            Column(Modifier.padding(start = 50.dp), Arrangement.spacedBy(2.dp)) {
                if (next != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Words("${next.label} ${next.value.text(today.year)}", style = Type.small)
                    Words(daysAway(next.day, today), style = Type.small, color = colors.clay, weight = FontWeight.SemiBold)
                } else if (!planned.stage.done) Words(
                    if (planned.stage != Stage.WANT) "后续时间未注明" else planned.deadline?.let { "${it.text(today.year)}，已截止" } ?: "截止时间未注明，注明后会提醒你",
                    style = Type.small, color = colors.soft,
                )
                for (clash in clashing) Words(
                    (if (clash.maybe) "可能与" else "与") + "${clash.with.school.name}${clash.with.college.name}时间冲突" + if (clash.maybe) "" else "，共 ${clash.days} 天",
                    style = Type.small, color = colors.clay,
                )
                if (planned.note.isNotBlank()) Words(planned.note, Modifier.clickable { noting = true }, Type.small, colors.soft, lines = 3)
            }
        }
    }
    Rule(Modifier.padding(horizontal = EDGE))
    if (staging) StageSheet(planned) { staging = false }
    if (noting) NoteBox(planned) { noting = false }
}

private class Bar(val planned: Planned, val first: LocalDate, val last: LocalDate, val clashes: Boolean)

/** The events ahead across three weeks, so that two on the same days are seen to be. */
@Composable
private fun Events(plan: List<Planned>, now: Long) {
    val places by LocalContext.current.pocket.schools.places.collectAsStateWithLifecycle()
    val today = now.beijingDay()
    val navigator = LocalNavigator.current
    val clashing = remember(plan) { clashes(plan) }
    val bars = plan.filter { it.stage in Stage.APPLIED..Stage.EXCELLENT }.mapNotNull { planned ->
        val event = planned.event ?: return@mapNotNull null
        val from = event.start ?: event.end ?: return@mapNotNull null
        val to = event.end ?: from
        Bar(planned, from.firstDay, maxOf(to.lastDay, from.firstDay), planned.program.id in clashing).takeIf { it.last >= today }
    }.sortedBy { it.first }
    if (bars.isEmpty()) return
    // From the first of them, or today, for as long as three weeks.
    val start = maxOf(bars.first().first, today).minusDays(1)
    // Bars grow with the text in them.
    val letter = with(LocalDensity.current) { Type.tiny.fontSize.toDp() }
    val line = letter * 1.4f + 15.dp
    val days = 21L.coerceAtMost(maxOf(7, ChronoUnit.DAYS.between(start, bars.maxOf { it.last }) + 2))
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE).padding(top = 14.dp, bottom = 8.dp)) {
        Heading("后续活动", Modifier.padding(bottom = 6.dp).offset(y = (-14).dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val day = maxWidth / days.toInt()
            val rows = mutableListOf<LocalDate>()
            val shown = bars.filter { it.first < start.plusDays(days) }.map { bar ->
                // Under one another when they meet, beside when they don't, with room between for a name.
                val row = rows.indexOfFirst { it.plusDays(4) < bar.first }.let { if (it >= 0) it else rows.size.also { rows += LocalDate.MIN } }
                rows[row] = bar.last
                bar to row
            }
            val step = ceil((letter * 3.2f + 6.dp) / day).toInt()
            Column {
                Row {
                    for (i in 0 until days.toInt()) {
                        val date = start.plusDays(i.toLong())
                        // As often as there is room for a number, with its month as that starts.
                        if (i % step == 0) Words(
                            if (i == 0 || date.dayOfMonth <= step) "${date.monthValue}/${date.dayOfMonth}" else "${date.dayOfMonth}",
                            Modifier.width(day * step).wrapContentWidth(Alignment.Start, unbounded = true), Type.tiny, if (date == today) colors.clay else colors.soft, lines = 1,
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(line * rows.size)) {
                    for ((bar, row) in shown) {
                        val from = ChronoUnit.DAYS.between(start, maxOf(bar.first, start)).toInt()
                        val length = (ChronoUnit.DAYS.between(maxOf(bar.first, start), bar.last).toInt() + 1).coerceAtMost(days.toInt() - from)
                        val school = bar.planned.program.school
                        val name = places.brief(school.name)
                        val color = if (bar.clashes) colors.clay else colors.teal
                        // One too short for its name has it beside, before where that would leave the page.
                        val wide = letter * (name.length + 0.3f)
                        val room = day * length >= wide + 14.dp
                        val left = !room && day * (days.toInt() - from - length) < wide + 5.dp
                        val open = Modifier.clickable { navigator.open(Screen.Program(bar.planned.program.id)) }
                        Box(
                            Modifier.offset(x = day * from, y = line * row + 3.dp).width((day * length).coerceAtLeast(10.dp)).height(line - 5.dp).clip(RoundedCornerShape(9.dp)).background(color).then(open)
                                .semantics { contentDescription = "${school.name} ${bar.first.text(today.year)} 至 ${bar.last.text(today.year)}" + if (bar.clashes) "，时间冲突" else "" },
                            Alignment.CenterStart,
                        ) { if (room) Words(name, Modifier.padding(horizontal = 7.dp), Type.tiny, colors.paper, lines = 1, weight = FontWeight.SemiBold) }
                        if (!room) Words(
                            name, Modifier.offset(x = if (left) day * from - wide - 5.dp else day * (from + length) + 5.dp, y = line * row + 8.dp).then(open), Type.tiny, color, lines = 1, weight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/** Got in somewhere: what others want most is to read how. */
@Composable
private fun Story(plan: List<Planned>) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxWidth().padding(EDGE).background(colors.tealWash, RoundedCornerShape(20.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mouse(size = 64.dp, asleep = false)
        Words("恭喜获得优营", weight = FontWeight.SemiBold)
        Words("欢迎在流程结束后撰写一篇经验帖。草稿已根据计划生成，可以匿名发布", style = Type.small, color = colors.soft, align = TextAlign.Center)
        TextAction("撰写经验帖", { navigator.open(Screen.Write(body = story(plan), board = "experience", kind = "discussion")) })
    }
}

private fun story(plan: List<Planned>): String = buildString {
    append("## 背景\n\n- 本科层次与专业：\n- 排名：\n- 英语：\n- 科研和竞赛：\n\n## 报名情况\n\n| 学校和学院 | 类型 | 结果 |\n| --- | --- | --- |\n")
    for (p in plan.sortedBy { it.program.closes_at }) append("| ${p.program.school.name} ${p.program.college.name} | ${KINDS[p.program.kind]} | ${p.stage.label} |\n")
    append("\n## 过程\n\n\n\n## 建议\n\n")
}
