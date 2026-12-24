package cn.mousebaoyan.mousepocket.today

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.ClockMessage
import cn.mousebaoyan.mousepocket.core.Entry
import cn.mousebaoyan.mousepocket.core.Follow
import cn.mousebaoyan.mousepocket.core.HomeContent
import cn.mousebaoyan.mousepocket.core.InboxFilter
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.NewThreads
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.beijing
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.daysAway
import cn.mousebaoyan.mousepocket.core.exact
import cn.mousebaoyan.mousepocket.core.plain
import cn.mousebaoyan.mousepocket.core.quote
import cn.mousebaoyan.mousepocket.core.said
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.core.told
import cn.mousebaoyan.mousepocket.core.unix
import cn.mousebaoyan.mousepocket.core.weekday
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.data.TodayBlock
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.TopicRow
import cn.mousebaoyan.mousepocket.forum.bodyOf
import cn.mousebaoyan.mousepocket.forum.isRead
import cn.mousebaoyan.mousepocket.forum.unreadCount
import cn.mousebaoyan.mousepocket.forum.words
import cn.mousebaoyan.mousepocket.plan.WantButton
import cn.mousebaoyan.mousepocket.plan.applied
import cn.mousebaoyan.mousepocket.plan.goApply
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.screenFor
import cn.mousebaoyan.mousepocket.ui.top
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Opened again after this long, what is new counts from the last time. */
private const val A_WHILE = 4 * 3600L
private const val WEEK = 7 * 86_400L

val UNANSWERED = ThreadQuery("unanswered")
val UNREAD = ThreadQuery("unread")

/** 今天 (docs/experience.md §3). */
@Composable
fun TodayPage() {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    val now = rememberNow()
    val today = now.beijingDay()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val content by pocket.schools.content.collectAsStateWithLifecycle()
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val entries by pocket.messages.entries.collectAsStateWithLifecycle()
    val unread by pocket.messages.unread.collectAsStateWithLifecycle()
    val fresh by rememberKept(Keys.newThreads)
    val asked by rememberKept(Keys.threads(UNANSWERED))
    val goOn by rememberKept(Keys.threads(UNREAD))
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val seenKept by rememberKept(Keys.seen)
    val seen = seenKept?.value.orEmpty()

    // Started, as far as whoever opened the app is concerned.
    ReportDrawnWhen { fresh != null }
    // A visit ends once it has been left for a while; until then what is new stays put.
    LifecycleResumeEffect(Unit) {
        val at = now()
        // The first time ever, since yesterday morning says enough.
        val before = pocket.choices.now.todayAt.takeIf { it > 0 } ?: at.beijingDay().minusDays(1).unix()
        pocket.choices.change { (if (at - before > A_WHILE) copy(todaySince = maxOf(before, at - WEEK)) else this).copy(todayAt = at).risen(at) }
        onPauseOrDispose { pocket.choices.change { copy(todayAt = now()) } }
    }
    val since = choices.todaySince.takeIf { it > 0 } ?: today.minusDays(1).unix()
    val refresh = rememberRefresh(since to signIn.signedIn) {
        val anyone = arrayOf<suspend () -> Unit>(
            { pocket.threads.refreshNew(since) },
            { pocket.threads.refresh(UNANSWERED) },
            { pocket.schools.refreshDaily() },
            { if ((pocket.store.get(Keys.tags)?.at ?: 0) < now() - 86_400) pocket.threads.refreshTags() },
        )
        val mine = arrayOf<suspend () -> Unit>(
            { pocket.account.refresh() },
            { pocket.threads.refresh(UNREAD) },
            { pocket.messages.refreshForum() },
            { pocket.messages.refreshClock() },
            { pocket.plans.refresh() },
            { pocket.schools.refreshFollows() },
        )
        if (pocket.account.signedIn()) together(*anyone, *mine) else together(*anyone)
    }

    val agenda = remember(plan, now / 60) { agendaOf(plan, now) }
    val mySchools = remember(follows, choices.picked) { mySchools(follows, choices) }
    val topics = remember(fresh, mySchools) { topicsOf(fresh?.value, mySchools) }
    val news = remember(entries) { entries.filterIsInstance<Entry.OfClock>().map { it.message }.filter { it.kind == "college_news" && it.created_at > since } }
    val calls = remember(entries) { entries.filter { it.unread && it is Entry.OfThread && it.fits(InboxFilter.ME) } }
    val questions = remember(asked, mySchools, choices.directions) {
        asked?.value?.items.orEmpty().sortedByDescending { t -> t.tags.count { it in mySchools || it in choices.directions } }.take(3)
    }
    val left = remember(goOn, topics) { goOn?.value?.items.orEmpty().filter { t -> !t.isRead(seen) && topics.none { it.id == t.id } }.take(3) }
    var all by rememberSaveable(since) { mutableStateOf(false) }
    var day by rememberSaveable { mutableStateOf<String?>(null) }

    val list = rememberLazyListState()
    val stuck by remember { derivedStateOf { list.firstVisibleItemIndex > 1 || list.firstVisibleItemScrollOffset > 60 } }
    LaunchedEffect(navigator.again) {
        if (navigator.again == 0) return@LaunchedEffect
        if (list.canScrollBackward) list.animateScrollToItem(0) else refresh.go()
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(
                "${today.monthValue}月${today.dayOfMonth}日 ${today.weekday}", Modifier.weight(1f).semantics { heading() },
                if (stuck) Type.title else Type.page, lines = 1,
            )
            MidnightMouse(now)
            Tap(Icons.Search, "搜索", { navigator.open(Screen.Search()) })
            Tap(Icons.Bell, if (unread > 0) "消息，$unread 条未读" else "消息", { signIn.then { navigator.open(Screen.Inbox) } }, dot = unread > 0)
        }
        if (stuck) Rule()
        Stale(refresh, fresh?.at)
        Pullable(refresh, Modifier.weight(1f)) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                top()
                askedOnce(choices, now)
                if (!choices.landed) item("phase") { PhaseLine(content, today) { navigator.open(Screen.Web(it)) } }
                for (block in choices.blocks) if (block !in choices.hidden) when (block) {
                    TodayBlock.WEEK -> if (!choices.landed) {
                        item("week") { Week(agenda, today, day) { day = if (day == it) null else it } }
                        val picked = day?.let(LocalDate::parse)
                        if (picked != null) items(agenda.filter { it.moment.day == picked }, key = { "day ${it.key}" }) { AgendaRow(it, now) { navigator.open(Screen.Program(it.planned.program.id)) } }
                    }
                    TodayBlock.TODO -> {
                        todo(agenda, now, today, onOpen = { navigator.open(Screen.Program(it)) })
                        items(calls.take(3), key = { "call ${it.key}" }) { CallRow(it as Entry.OfThread, now) { pocket.scope.launch { pocket.messages.markRead(it) }; navigator.open(Screen.Thread(it.first.thread!!.id, it.floor, title = it.first.thread!!.title)) } }
                    }
                    TodayBlock.NEW -> {
                        val new = fresh?.value
                        if (new == null) {
                            item("loading") { Unfetched(refresh) }
                            continue
                        }
                        item("since") {
                            Heading(if (new.total == 0) "${sinceWords(since, now)}暂无新话题" else "${sinceWords(since, now)}，${new.total} 个话题", Modifier.padding(horizontal = EDGE))
                        }
                        topics.firstOrNull()?.let { first -> item("hot ${first.id}") { HotTopic(first, now) { floor -> navigator.open(Screen.Thread(first.id, floor, title = first.title)) } } }
                        val rest = topics.drop(1)
                        items(if (all) rest else rest.take(4), key = { "topic ${it.id}" }) { topic ->
                            Column(Modifier.animateItem()) {
                                TopicRow(topic, now, seen, { navigator.open(Screen.Thread(topic.id, title = topic.title)) }, created = true)
                                Rule(Modifier.padding(horizontal = EDGE))
                            }
                        }
                        if (!all && rest.size > 4) item("more") { TextAction("展开其余 ${rest.size - 4} 个", { all = true }, Modifier.fillMaxWidth().padding(horizontal = EDGE)) }
                        if (all && new.total > topics.size) item("rest") { TextAction("在「讨论」中查看其余话题", { navigator.pick(Tab.FORUM) }, Modifier.fillMaxWidth().padding(horizontal = EDGE)) }
                    }
                    TodayBlock.COLLEGES -> if (!choices.landed && news.isNotEmpty()) {
                        item("news") { Heading("关注的学院", Modifier.padding(horizontal = EDGE)) }
                        items(news, key = { "news ${it.id}" }) { NewsRow(it, plan) }
                    }
                    TodayBlock.ASKED -> if (questions.isNotEmpty()) {
                        item("asked") { Heading("暂无回复的帖子", Modifier.padding(horizontal = EDGE)) }
                        items(questions, key = { "asked ${it.id}" }) { AskedRow(it, now) { reply -> if (reply) signIn.then { navigator.open(Screen.Thread(it.id, reply = true, title = it.title)) } else navigator.open(Screen.Thread(it.id, title = it.title)) } }
                    }
                    TodayBlock.GO_ON -> if (left.isNotEmpty()) {
                        item("left") { Heading("继续阅读", Modifier.padding(horizontal = EDGE)) }
                        items(left, key = { "left ${it.id}" }) { thread ->
                            GoOnRow(thread, thread.unreadCount(seen)) { navigator.open(Screen.Thread(thread.id, title = thread.title)) }
                        }
                    }
                }
                if (choices.mornings >= 4 && !choices.offeredDaily && Kind.DAILY in choices.muted) item("daily") {
                    AskCard(
                        "是否开启每日话题提醒？开启后，每天 8:30 汇总昨晚至今的话题",
                        "开启" to {
                            pocket.choices.change { copy(offeredDaily = true) }
                            pocket.letThrough(Kind.DAILY)
                        },
                        "暂不开启" to { pocket.choices.change { copy(offeredDaily = true) } },
                    )
                }
                if (fresh != null) item("end") {
                    Column(Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        Mouse()
                        Words("已全部看完", style = Type.small, color = colors.soft)
                    }
                }
            }
        }
    }
}

fun mySchools(follows: List<Follow>, choices: Choices): Set<String> = follows.mapTo(HashSet()) { it.school.name } + choices.picked

/** What is new, with one's own schools first. */
fun topicsOf(new: NewThreads?, mySchools: Set<String>): List<Thread> = new?.items.orEmpty().sortedByDescending { it.tags.any(mySchools::contains) }

/** Counts the mornings in a row it was opened on. */
private fun Choices.risen(at: Long): Choices {
    val today = at.beijingDay().toEpochDay()
    if (at.beijing().hour !in 5..11 || morning == today) return this
    return copy(mornings = if (morning == today - 1) mornings + 1 else 1, morning = today)
}

/** What only has to be asked or said once: how the year went, and that the phone holds reminders back. */
private fun LazyListScope.askedOnce(choices: Choices, now: Long) {
    val current = currentCohort(now)
    val over = choices.cohort?.takeIf { it < current && it != choices.askedAfter }
    if (over != null) item("over") {
        val pocket = LocalContext.current.pocket
        AskCard(
            "$over 届推免已结束，请更新你的状态",
            "已录取" to { pocket.choices.change { copy(cohort = null, landed = true) } },
            "改为 $current 届" to { pocket.choices.change { copy(cohort = current) } },
            "暂不更新" to { pocket.choices.change { copy(askedAfter = over) } },
        )
    }
    if (choices.rangLate || choices.cutOff >= 3) item("held") {
        val pocket = LocalContext.current.pocket
        val settle = { pocket.choices.change { copy(rangLate = false, cutOff = 0) } }
        AskCard(
            if (choices.rangLate) "有提醒延迟较久，可能受到手机省电功能的限制" else "后台连接多次被系统中断，新消息可能延迟",
            "查看设置方法" to { settle(); pocket.guide.value = true }, "忽略" to settle,
        )
    }
}

@Composable
private fun AskCard(text: String, vararg answers: Pair<String, () -> Unit>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp).background(colors.bubble, RoundedCornerShape(18.dp)).padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 5.dp)) {
        Words(text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            answers.forEachIndexed { i, (label, act) -> Pill(label, act, look = if (i == 0) Look.PICKED else Look.QUIET) }
        }
    }
}

/** 昨晚至今, 上午至今, 6月20日至今. */
fun sinceWords(since: Long, now: Long): String {
    val day = since.beijingDay()
    val today = now.beijingDay()
    val hour = since.let { (it + 8 * 3600) / 3600 % 24 }
    val part = when (hour) { in 5..11 -> "上午"; in 12..13 -> "中午"; in 14..17 -> "下午"; else -> "晚上" }
    return when (day) {
        today -> if (hour < 5) "凌晨至今" else "${part}至今"
        today.minusDays(1) -> if (hour < 5) "昨天至今" else if (part == "晚上") "昨晚至今" else "昨天${part}至今"
        else -> "${day.text(today.year)}至今"
    }
}

/** Something in the plan with a time. */
data class Due(val planned: Planned, val moment: Moment) {
    val key = "${planned.program.id} ${moment.key}"
}

/** Everything ahead in the plan, soonest first. */
fun agendaOf(plan: List<Planned>, now: Long): List<Due> = plan.filter { !it.stage.done }.flatMap { planned ->
    val moments = if (planned.stage == Stage.WANT) listOfNotNull(planned.next(now)) else planned.dates.filter { it.over > now && it.value.exact }
    moments.map { Due(planned, it) }
}.sortedBy { it.moment.at }

@Composable
private fun PhaseLine(content: HomeContent, today: LocalDate, onOpen: (String) -> Unit) {
    val phase = content.phaseOn(today) ?: return
    val next = content.nextMilestone(today)
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().animateContentSize().clickable { open = !open }.padding(horizontal = EDGE, vertical = 3.dp)) {
        Words("${phase.name}：${phase.goal}", style = Type.small, color = colors.soft)
        next?.let { Words("${LocalDate.parse(it.date).text(today.year)} ${it.label}", style = Type.small, color = colors.clay) }
        if (open) Column(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(5.dp)) {
            for (item in phase.todo) Words("• $item", style = Type.small)
            for (link in phase.links) TextAction(link.label, { onOpen(if (link.url.startsWith("/")) BuildConfig.HOME + link.url else link.url) })
        }
    }
}

/** The next seven days, those with something in the plan marked: clay to apply, teal for the rest. */
@Composable
private fun Week(agenda: List<Due>, today: LocalDate, picked: String?, onPick: (String) -> Unit) {
    var month by rememberSaveable { mutableStateOf(false) }
    val soon = agenda.any { it.moment.day <= today.plusDays(6) }
    val next = agenda.firstOrNull() ?: return
    if (!soon) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp).background(colors.clayWash, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 11.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Words(daysAway(next.moment.day, today).removePrefix("还有 ") + "后", color = colors.clay, weight = FontWeight.SemiBold)
            Words("${next.planned.program.school.name}${next.moment.label}", Modifier.weight(1f), lines = 1)
            Words(next.moment.day.text(today.year), style = Type.small, color = colors.soft)
        }
        return
    }
    val byDay = remember(agenda) { agenda.groupBy { it.moment.day } }
    // The whole weeks of a month, or the seven days from today.
    val days = if (month) {
        val first = today.minusDays(today.dayOfWeek.value.toLong() - 1)
        (0L until 35L).map(first::plusDays)
    } else (0L until 7L).map(today::plusDays)
    val pull = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // Pulled down it opens and up it closes; the other way is the page's, to scroll.
            val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, over -> if (over > 0 != month) change.consume() } ?: return@awaitEachGesture
            month = !month
            verticalDrag(drag.id) { it.consume() }
        }
    }
    Column(pull.fillMaxWidth().animateContentSize().padding(horizontal = 12.dp).padding(top = 8.dp)) {
        days.chunked(7).forEachIndexed { row, week -> Row {
            for (date in week) {
                val due = byDay[date].orEmpty()
                val on = picked == date.toString()
                val past = date < today
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on || date == today && picked == null) colors.bubble else colors.paper)
                        .clickable(enabled = due.isNotEmpty(), role = Role.Button) { onPick(date.toString()) }.padding(top = 6.dp, bottom = 7.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "${date.text(today.year)}，${if (due.isEmpty()) "暂无安排" else "${due.size} 项安排"}" },
                    Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
                ) {
                    if (row == 0) Words(date.weekday.removePrefix("周"), style = Type.tiny, color = colors.soft)
                    Words("${date.dayOfMonth}", weight = FontWeight.SemiBold, color = if (past) colors.soft else colors.ink)
                    Row(Modifier.height(5.dp), Arrangement.spacedBy(3.dp)) {
                        if (due.any { it.moment.isDeadline }) Box(Modifier.size(5.dp).background(colors.clay, CircleShape))
                        if (due.any { !it.moment.isDeadline }) Box(Modifier.size(5.dp).background(colors.teal, CircleShape))
                    }
                }
            }
        } }
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            Tap(Icons.Down, if (month) "收起月历" else "展开月历", { month = !month }, Modifier.height(30.dp).rotate(if (month) 180f else 0f), colors.soft, 18.dp)
        }
    }
}

@Composable
private fun AgendaRow(due: Due, now: Long, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SchoolLogo(due.planned.program.school.name, due.planned.program.school.logo, 32.dp)
        Column(Modifier.weight(1f)) {
            Words(due.planned.program.school.name, lines = 1)
            Words("${due.planned.program.college.name}，${due.moment.label} ${due.moment.value.text(now.beijingDay().year)}", style = Type.small, color = colors.soft, lines = 1)
        }
    }
}

/** What to do about the plan within three days, today's deadlines in clay. */
private fun LazyListScope.todo(agenda: List<Due>, now: Long, today: LocalDate, onOpen: (Int) -> Unit) {
    val near = agenda.filter { it.moment.day <= today.plusDays(2) }
    val ending = near.filter { it.moment.isDeadline && it.moment.day <= today }
    if (ending.isNotEmpty()) item("due") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).background(colors.clayWash, RoundedCornerShape(22.dp)).padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 4.dp)) {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), Arrangement.SpaceBetween) {
                Words("今天截止", style = Type.section, color = colors.clay)
                Words("还有 ${timeLeft(ending.first().moment.at, now)}", style = Type.section, color = colors.clay)
            }
            for (due in ending) DueRow(due, now, onOpen)
        }
    }
    items(near - ending.toSet(), key = { "near ${it.key}" }) { due -> Box(Modifier.animateItem().padding(start = 14.dp, end = EDGE)) { DueRow(due, now, onOpen, plain = true) } }
}

@Composable
private fun DueRow(due: Due, now: Long, onOpen: (Int) -> Unit, plain: Boolean = false) {
    val context = LocalContext.current
    val pocket = context.pocket
    val haptics = LocalHapticFeedback.current
    val program = due.planned.program
    val applying = due.moment.isDeadline
    var done by remember(due.key) { mutableStateOf(false) }
    AnimatedVisibility(!done, exit = shrinkVertically() + fadeOut()) {
        Row(Modifier.fillMaxWidth().clickable { onOpen(program.id) }, verticalAlignment = Alignment.CenterVertically) {
            if (applying) Box(
                Modifier.size(48.dp).clickable(null, null, role = Role.Checkbox, onClickLabel = "标为已报名") {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    pocket.signIn.then {
                        done = true
                        pocket.scope.launch {
                            // The row closes first.
                            delay(260)
                            pocket.applied(program)
                        }
                    }
                }, Alignment.CenterStart,
            ) { Box(Modifier.size(24.dp).border(1.8.dp, colors.clay, CircleShape)) }
            // Nothing to tick off, though it lines up with what has.
            else Box(Modifier.size(48.dp), Alignment.CenterStart) { Box(Modifier.padding(start = 8.dp).size(8.dp).background(colors.teal, CircleShape)) }
            Words(
                if (plain) daysAway(due.moment.day, now.beijingDay()) else due.moment.value.time ?: "24:00",
                Modifier.padding(end = 10.dp), if (plain) Type.small else Type.title.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), if (applying) colors.clay else colors.teal,
            )
            Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
                Words(program.school.name, lines = 1)
                Words("${program.college.name} ${if (applying) KINDS[program.kind].orEmpty() else due.moment.label}", style = Type.small, color = colors.soft, lines = 1)
            }
            if (applying) due.planned.detail?.applyUrl?.let { url -> Pill("前往报名", { context.goApply(due.planned, url) }, look = if (plain) Look.QUIET else Look.CLAY) }
        }
    }
}

@Composable
private fun CallRow(entry: Entry.OfThread, now: Long, onOpen: () -> Unit) {
    val first = entry.first
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        first.actor?.let { Avatar(it, 32.dp) }
        Column(Modifier.weight(1f)) {
            Row {
                Words(first.said(), Modifier.weight(1f), lines = 2)
                Words(ago(entry.at, now), style = Type.tiny, color = colors.soft)
            }
            Words(first.quote(), style = Type.small, color = colors.soft, lines = 1)
        }
    }
}

/** The one with the most going on, with a little of what was said. */
@Composable
private fun HotTopic(thread: Thread, now: Long, onOpen: (Int?) -> Unit) {
    val pocket = LocalContext.current.pocket
    val posts by rememberKept(Keys.posts(thread.id))
    LaunchedEffect(thread.id) { pocket.threads.prefetch(listOf(thread)) }
    val quoted = remember(posts) {
        val all = posts?.value.orEmpty().filter { it.floor > 1 && it.html != null && !it.deleted }
        // Two that read on from each other: the best liked, and what was said to it, or next.
        val best = all.maxByOrNull { it.like_count * 1000 - it.floor } ?: return@remember emptyList()
        val after = all.find { it.reply_to?.floor == best.floor } ?: all.firstOrNull { it.floor > best.floor } ?: all.lastOrNull { it.floor < best.floor }
        listOfNotNull(best, after).distinctBy { it.floor }.sortedBy { it.floor }
    }
    Column(Modifier.fillMaxWidth().clickable { onOpen(null) }.padding(horizontal = EDGE).padding(top = 9.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Words(thread.title, Modifier.weight(1f).alignByBaseline(), Type.title, lines = 3)
            Words("${thread.reply_count} 条", Modifier.alignByBaseline(), Type.tiny, colors.soft)
        }
        if (quoted.isEmpty()) thread.line?.let { Text(it.words(), color = colors.soft, style = Type.small, maxLines = 2) }
        for (post in quoted) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Avatar(post.author, 24.dp, seed = post.thread_id)
            Words(
                bodyOf(post.html.orEmpty()).plain().replace('\n', ' '),
                Modifier.clip(RoundedCornerShape(4.dp, 14.dp, 14.dp, 14.dp)).background(colors.bubble).clickable { onOpen(post.floor) }.padding(horizontal = 11.dp, vertical = 6.dp),
                Type.small.copy(fontSize = 14.sp), lines = 3,
            )
        }
    }
    Rule(Modifier.padding(horizontal = EDGE))
}

@Composable
private fun NewsRow(message: ClockMessage, plan: List<Planned>) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val only = message.programs.singleOrNull()
    val table = rememberKept(Keys.programs(currentCohort(now()))).value?.value.orEmpty()
    val program = remember(table, only) { table.find { it.id == only } }
    val planned = plan.any { it.program.id == only }
    Row(
        Modifier.fillMaxWidth().clickable { if (only != null) navigator.open(Screen.Program(only, program)) else screenFor(BuildConfig.CLOCK + message.link)?.let(navigator::open) }
            .padding(horizontal = EDGE, vertical = 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Words(program?.let { "${it.school.name} ${it.college.name}" } ?: message.told(null).first, lines = 1)
            Words(message.body, style = Type.small, color = colors.soft, lines = 2)
        }
        program?.let { WantButton(it, planned) }
    }
}

@Composable
private fun AskedRow(thread: Thread, now: Long, onOpen: (reply: Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onOpen(false) }.padding(horizontal = EDGE, vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(thread.title, style = Type.item, lines = 2)
            Words(ago(thread.created_at, now), style = Type.tiny, color = colors.soft)
        }
        Pill("回答", { onOpen(true) }, look = Look.QUIET)
    }
}

@Composable
private fun GoOnRow(thread: Thread, more: Int, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = EDGE, vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(thread.title, style = Type.item, lines = 1)
            Words("已读至第 ${thread.last_read_floor} 楼，还有 $more 楼未读", style = Type.small, color = colors.soft, lines = 1)
        }
        Mark(Icons.Next, 17.dp, colors.soft)
    }
}

/** Hickory, dickory, dock: at midnight a mouse goes up the clock beside the date, and at one it runs down. */
@Composable
private fun MidnightMouse(now: Long) {
    val minutes = ((now + 8 * 3600) % 86_400 / 60).toInt()
    if (minutes > 60) return
    val up = if (minutes == 60) 0f else minutes / 59f
    Box(Modifier.size(30.dp, 40.dp).semantics { contentDescription = "小鼠正在爬钟" }, Alignment.TopCenter) {
        Mark(Icons.Clock, 20.dp, colors.soft)
        Mouse(Modifier.padding(top = (24 * (1 - up)).dp), 16.dp, asleep = false)
    }
}
