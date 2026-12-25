package cn.mousebaoyan.mousepocket.today

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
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
import cn.mousebaoyan.mousepocket.forum.Starter
import cn.mousebaoyan.mousepocket.forum.TopicRow
import cn.mousebaoyan.mousepocket.forum.bodyOf
import cn.mousebaoyan.mousepocket.forum.unreadCount
import cn.mousebaoyan.mousepocket.forum.words
import cn.mousebaoyan.mousepocket.plan.SettleCard
import cn.mousebaoyan.mousepocket.plan.WantButton
import cn.mousebaoyan.mousepocket.plan.applied
import cn.mousebaoyan.mousepocket.plan.goApply
import cn.mousebaoyan.mousepocket.plan.waiting
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.remind.openNotificationSettings
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.PickedAgain
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Pullable
import cn.mousebaoyan.mousepocket.ui.RootBar
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Shelf
import cn.mousebaoyan.mousepocket.ui.Stale
import cn.mousebaoyan.mousepocket.ui.Tab
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Turning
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
import cn.mousebaoyan.mousepocket.ui.screenFor
import cn.mousebaoyan.mousepocket.ui.slice
import cn.mousebaoyan.mousepocket.ui.top
import cn.mousebaoyan.mousepocket.ui.upTo
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Opened again after this long, what is new counts from the last time. */
private const val A_WHILE = 4 * 3600L
private const val WEEK = 7 * 86_400L

/** How much of a kind is listed before the rest is asked for. */
private const val FEW = 3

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
    val content by pocket.library.content.collectAsStateWithLifecycle()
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
            { pocket.schools.refreshSchools() },
            // The main site may take its time, and nothing here waits for it.
            { pocket.always.launch { pocket.library.refresh() } },
            { if (!pocket.store.isFresh(Keys.tags, 86_400)) pocket.threads.refreshTags() },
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
    val waiting = remember(plan, choices.putOff, now / 3600) { plan.waiting(choices, now) }
    val mySchools = remember(follows, choices.picked) { mySchools(follows, choices) }
    val news = remember(entries) { entries.filterIsInstance<Entry.OfClock>().map { it.message }.filter { it.kind == "college_news" && it.created_at > since } }
    val calls = remember(entries) { entries.filter { it.unread && it is Entry.OfThread && it.fits(InboxFilter.ME) } }
    // The one that suits them best; the others are a tap away.
    val question = remember(asked, mySchools, choices.directions) { asked?.value?.items.orEmpty().maxByOrNull { t -> t.tags.count { it in mySchools || it in choices.directions } } }
        .takeIf { TodayBlock.ASKED !in choices.hidden }
    // Nothing is there twice.
    val topics = remember(fresh, mySchools, question) { topicsOf(fresh?.value, mySchools).filter { it.id != question?.id } }
    val left = remember(goOn, seen, topics) { goOn?.value?.items.orEmpty().filter { t -> t.unreadCount(seen) > 0 && topics.none { it.id == t.id } }.take(3) }
    var all by rememberSaveable(since) { mutableStateOf(false) }
    var allNews by rememberSaveable(since) { mutableStateOf(false) }

    val list = rememberLazyListState()
    PickedAgain(Tab.TODAY, list, refresh)
    fun open(from: TodayBlock, thread: Thread, floor: Int? = null, reply: Boolean = false) {
        pocket.used(from)
        navigator.open(thread.screen(floor, reply))
    }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        RootBar("${today.monthValue}月${today.dayOfMonth}日", about = today.weekday) {
            Tap(Icons.Search, "搜索", { navigator.open(Screen.Search()) })
            Tap(Icons.Bell, if (unread > 0) "消息，$unread 条未读" else "消息", { signIn.then { navigator.open(Screen.Inbox) } }, dot = unread > 0)
        }
        Stale(refresh, fresh?.at)
        Pullable(refresh, Modifier.weight(1f)) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                top()
                askedOnce(choices, now)
                if (!choices.landed) item("calendar") { CalendarCard(agenda.takeIf { TodayBlock.WEEK !in choices.hidden }.orEmpty(), content, now, today) }
                for (block in choices.blocks) if (block !in choices.hidden) when (block) {
                    TodayBlock.WEEK -> Unit
                    TodayBlock.TODO -> {
                        todo(agenda, now, today, onOpen = { pocket.used(block); navigator.open(Screen.Program(it)) })
                        if (waiting.isNotEmpty()) item("waiting") { SettleCard(waiting) }
                        if (calls.isNotEmpty()) item("calls") {
                            Card(title = "与我相关", action = "全部消息", onAction = { navigator.open(Screen.Inbox) }) {
                                for (entry in calls.take(3)) key(entry.key) {
                                    CallRow(entry as Entry.OfThread, now) { pocket.used(block); pocket.scope.launch { pocket.messages.markRead(entry) }; navigator.open(Screen.Thread(entry.first.thread!!.id, entry.floor, title = entry.first.thread!!.title)) }
                                }
                            }
                        }
                    }
                    TodayBlock.NEW -> {
                        val new = fresh?.value
                        if (new == null) {
                            item("loading") { Unfetched(refresh) }
                            continue
                        }
                        val shown = if (all) topics else topics.upTo(5)
                        item("since") {
                            val count = new.total - (new.items.size - topics.size)
                            Heading("最新话题", Modifier.padding(start = 24.dp, end = 16.dp), note = if (count == 0) "暂无" else "$count 个")
                        }
                        val more = topics.size - shown.size
                        val rest = all && new.total > new.items.size
                        itemsIndexed(shown, key = { _, topic -> "topic ${topic.id}" }) { i, topic ->
                            Box(Modifier.animateItem().slice(i == 0, i == shown.lastIndex && more == 0 && !rest)) {
                                if (i == 0) HotTopic(topic, now) { open(block, topic, it) } else TopicRow(topic, now, seen, { open(block, topic) }, created = true)
                            }
                        }
                        if (more > 0) item("more") { Box(Modifier.slice(last = true)) { Unfold("展开其余 $more 个", false, { all = true }) } }
                        if (rest) item("rest") { Box(Modifier.slice(last = true), Alignment.Center) { TextAction("在「讨论」中查看其余话题", { navigator.pick(Tab.FORUM) }, to = To.ON) } }
                    }
                    TodayBlock.COLLEGES -> if (!choices.landed && news.isNotEmpty()) item("news") {
                        Card(title = "关注的学院") {
                            val some = if (allNews) news else news.upTo(FEW)
                            for (one in some) key(one.id) { NewsRow(one, plan) }
                            if (some.size < news.size) Unfold("展开其余 ${news.size - some.size} 个", false, { allNews = true })
                        }
                    }
                    TodayBlock.ASKED -> if (question != null) item("asked") {
                        Card(title = "等待回答", action = "全部", onAction = { navigator.open(Screen.Threads("等待回答", view = "unanswered")) }) { AskedRow(question, now) { reply -> if (reply) signIn.then { open(block, question, reply = true) } else open(block, question) } }
                    }
                    TodayBlock.GO_ON -> if (left.isNotEmpty()) item("left") {
                        Card(title = "继续阅读") { for (thread in left) key(thread.id) { GoOnRow(thread, thread.unreadCount(seen)) { open(block, thread) } } }
                    }
                }
                if (choices.mornings >= 4 && !choices.offeredDaily && Kind.DAILY in choices.muted) item("daily") {
                    AskCard(
                        "每日话题提醒", "每天 8:30 汇总前一晚的新话题", Icons.Bubble,
                        "开启" to {
                            pocket.choices.change { copy(offeredDaily = true) }
                            pocket.letThrough(Kind.DAILY)
                        },
                        "暂不开启" to { pocket.choices.change { copy(offeredDaily = true) } },
                    )
                }
                if (fresh != null) item("end") {
                    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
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
            "$over 届推免已结束", "请更新你的状态", Icons.Cap,
            "已录取" to { pocket.choices.change { copy(cohort = null, landed = true) } },
            "改为 $current 届" to { pocket.choices.change { copy(cohort = current) } },
            "暂不更新" to { pocket.choices.change { copy(askedAfter = over) } },
        )
    }
    if (choices.swiped && !choices.offeredHiding) item("hiding") {
        val context = LocalContext.current
        val done = { context.pocket.choices.change { copy(offeredHiding = true) } }
        AskCard(
            "不再显示「后台连接」通知", "在系统设置中关闭这一类通知，新消息和提醒不受影响", Icons.Bell,
            "前往关闭" to { done(); context.openNotificationSettings(Kind.LIVE) }, "保留" to done,
        )
    }
    if (choices.rangLate || choices.cutOff >= 3) item("held") {
        val pocket = LocalContext.current.pocket
        val settle = { pocket.choices.change { copy(rangLate = false, cutOff = 0) } }
        AskCard(
            if (choices.rangLate) "有提醒延迟较久" else "后台连接多次中断", if (choices.rangLate) "可能受到手机省电功能的限制" else "新消息可能延迟", Icons.Clock,
            "查看设置方法" to { settle(); pocket.guide.value = true }, "忽略" to settle,
        )
    }
}

@Composable
private fun AskCard(title: String, text: String, icon: ImageVector, vararg answers: Pair<String, () -> Unit>) {
    Card {
        Column(Modifier.cell().padding(EDGE), Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Lead(icon, Tone.SUN)
                Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                    Words(title, style = Type.item)
                    Words(text, style = Type.small, color = colors.soft)
                }
            }
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) { answers.reversed().forEach { (label, act) -> Pill(label, act, look = if (label == answers.first().first) Look.TONAL else Look.QUIET) } }
        }
    }
}

/** Something of this block was opened. */
private fun Pocket.used(block: TodayBlock) = usage.count("today.${block.name.lowercase()}")

/** Something in the plan with a time. */
private data class Due(val planned: Planned, val moment: Moment) {
    val key = "${planned.program.id} ${moment.key}"
}

/** Everything ahead in the plan, soonest first. */
private fun agendaOf(plan: List<Planned>, now: Long): List<Due> = plan.filter { !it.stage.done }.flatMap { planned ->
    val moments = if (planned.stage == Stage.WANT) listOfNotNull(planned.next(now)) else planned.dates.filter { it.over > now && it.value.exact }
    moments.map { Due(planned, it) }
}.sortedBy { it.moment.at }

/** The days ahead with what the plan has on them, and what part of the year it is. */
@Composable
private fun CalendarCard(agenda: List<Due>, content: HomeContent, now: Long, today: LocalDate) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    val phase = content.phaseOn(today)
    if (agenda.isEmpty() && phase == null) return
    Card {
        if (agenda.isNotEmpty()) {
            Column(Modifier.cell()) { Week(agenda, today, day) { day = if (day == it) null else it } }
            // As it closes, it still has what it showed.
            var picked by remember { mutableStateOf(day) }
            if (day != null) picked = day
            Folds(day != null) { for (due in agenda.filter { it.moment.day.toString() == picked }) key(due.key) { AgendaRow(due, now) { pocket.used(TodayBlock.WEEK); navigator.open(Screen.Program(due.planned.program.id)) } } }
        }
        if (phase != null) {
            val next = content.nextMilestone(today)?.let { "${it.day.text(today.year)} ${it.label}" }
            Item(phase.name, onClick = { navigator.open(Screen.Library(Shelf.CALENDAR)) }, about = next ?: phase.goal, lead = { Lead(Icons.Calendar, Tone.SUN) }, aboutColor = if (next != null) colors.clay else colors.soft, label = "查看保研日历") {
                Mark(Icons.Next, 17.dp, colors.soft.copy(alpha = 0.65f))
            }
        }
    }
}

/** The next seven days, those with something in the plan marked: clay to apply, teal for the rest. */
@Composable
private fun Week(agenda: List<Due>, today: LocalDate, picked: String?, onPick: (String) -> Unit) {
    var month by rememberSaveable { mutableStateOf(false) }
    val next = agenda.first()
    if (next.moment.day > today.plusDays(6)) return Row(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        Words(daysAway(next.moment.day, today).removePrefix("还有 ") + "后", color = colors.clay, weight = FontWeight.SemiBold)
        Words("${next.planned.program.school.name}${next.moment.label}", Modifier.weight(1f), lines = 1)
        Words(next.moment.day.text(today.year), style = Type.small, color = colors.soft)
    }
    val byDay = remember(agenda) { agenda.groupBy { it.moment.day } }
    // The whole weeks of a month, or the seven days from today.
    val first = if (month) today.minusDays(today.dayOfWeek.value.toLong() - 1) else today
    Column(Modifier.fillMaxWidth().animateContentSize().padding(horizontal = 8.dp)) {
        Row { for (i in 0L until 7) Words(first.plusDays(i).weekday.removePrefix("周"), Modifier.weight(1f).padding(top = 4.dp), Type.tiny, colors.soft, align = TextAlign.Center) }
        for (week in 0L until if (month) 5 else 1) Row { for (i in 0L until 7) Day(first.plusDays(week * 7 + i), byDay, today, picked, Modifier.weight(1f), onPick) }
    }
    Box(Modifier.fillMaxWidth().height(26.dp).clickable(role = Role.Button, onClickLabel = if (month) "收起月历" else "展开月历") { month = !month }, Alignment.Center) { Turning(month) }
}

@Composable
private fun Day(date: LocalDate, agenda: Map<LocalDate, List<Due>>, today: LocalDate, picked: String?, modifier: Modifier, onPick: (String) -> Unit) {
    val due = agenda[date].orEmpty()
    val on = picked == date.toString()
    Column(
        modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(13.dp)).background(if (on) colors.tealWash else if (date == today) colors.bubble else Color.Transparent)
            .clickable(enabled = due.isNotEmpty(), role = Role.Button) { onPick(date.toString()) }.padding(top = 5.dp, bottom = 7.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${date.text(today.year)}，${if (due.isEmpty()) "暂无安排" else "${due.size} 项安排"}" },
        Arrangement.spacedBy(1.dp), Alignment.CenterHorizontally,
    ) {
        Words("${date.dayOfMonth}", weight = FontWeight.SemiBold, color = if (date < today) colors.soft else if (on) colors.teal else colors.ink)
        Row(Modifier.height(5.dp), Arrangement.spacedBy(3.dp)) {
            if (due.any { it.moment.isDeadline }) Box(Modifier.size(5.dp).background(colors.clay, CircleShape))
            if (due.any { !it.moment.isDeadline }) Box(Modifier.size(5.dp).background(colors.teal, CircleShape))
        }
    }
}

@Composable
private fun AgendaRow(due: Due, now: Long, onOpen: () -> Unit) {
    val program = due.planned.program
    Item(program.school.name, onClick = onOpen, about = "${program.college.name}，${due.moment.label} ${due.moment.value.text(now.beijingDay().year)}", lead = { SchoolLogo(program.school.name, program.school.logo, 40.dp) }, lines = 1)
}

/** What to do about the plan within three days, today's deadlines in clay. */
private fun LazyListScope.todo(agenda: List<Due>, now: Long, today: LocalDate, onOpen: (Int) -> Unit) {
    val near = agenda.filter { it.moment.day <= today.plusDays(2) }
    val ending = near.filter { it.moment.isDeadline && it.moment.day <= today }
    if (ending.isNotEmpty()) item("due") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(CARD).background(colors.clayWash).padding(top = 12.dp, bottom = 5.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), Arrangement.SpaceBetween) {
                Words("今天截止", Modifier.semantics { heading() }, Type.section, colors.clay)
                Words("还有 ${timeLeft(ending.first().moment.at, now)}", style = Type.section, color = colors.clay)
            }
            for (due in ending) DueRow(due, now, onOpen)
        }
    }
    val rest = near - ending.toSet()
    if (rest.isNotEmpty()) item("near") { Card(title = "近三天") { for (due in rest) key(due.key) { DueRow(due, now, onOpen, plain = true) } } }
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
        Row(Modifier.fillMaxWidth().then(if (plain) Modifier.cell() else Modifier).clickable { onOpen(program.id) }.heightIn(min = 64.dp).padding(end = EDGE), verticalAlignment = Alignment.CenterVertically) {
            if (applying) Box(
                Modifier.size(54.dp, 48.dp).clickable(shows = false, role = Role.Checkbox, onClickLabel = "标为已报名") {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    pocket.signIn.then {
                        done = true
                        pocket.scope.launch {
                            // The row closes first.
                            delay(260)
                            pocket.applied(program)
                        }
                    }
                }, Alignment.Center,
            ) { Box(Modifier.size(22.dp).border(1.6.dp, colors.clay, CircleShape)) }
            // Nothing to tick off, though it lines up with what has.
            else Box(Modifier.size(54.dp, 48.dp), Alignment.Center) { Box(Modifier.size(8.dp).background(colors.teal, CircleShape)) }
            Words(
                if (plain) daysAway(due.moment.day, now.beijingDay()) else due.moment.value.time ?: "24:00",
                Modifier.padding(end = 12.dp), if (plain) Type.small else Type.title.copy(fontFeatureSettings = "tnum"), if (applying) colors.clay else colors.teal, weight = if (plain) FontWeight.Medium else null,
            )
            Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
                Words(program.school.name, style = Type.item, lines = 1)
                Words("${program.college.name} ${if (applying) KINDS[program.kind].orEmpty() else due.moment.label}", style = Type.small, color = colors.soft, lines = 1)
            }
            if (applying) due.planned.detail?.applyUrl?.let { url -> Pill("前往报名", { context.goApply(due.planned, url) }, look = if (plain) Look.TONAL else Look.CLAY) }
        }
    }
}

@Composable
private fun CallRow(entry: Entry.OfThread, now: Long, onOpen: () -> Unit) {
    val first = entry.first
    Item(first.said(), onClick = onOpen, about = first.quote().ifEmpty { null }, lead = { first.actor?.let { Avatar(it, 40.dp) } ?: Lead(Icons.Bell, Tone.SUN) }, aboutLines = 1) {
        Words(ago(entry.at, now), style = Type.tiny, color = colors.soft)
    }
}

/** The one with the most going on, with a little of what was said. */
@Composable
private fun HotTopic(thread: Thread, now: Long, onOpen: (Int?) -> Unit) {
    val pocket = LocalContext.current.pocket
    val posts by rememberKept(Keys.posts(thread.id))
    LaunchedEffect(thread.id) { pocket.threads.prefetch(listOf(thread), part = 0) }
    val quoted = remember(posts, thread.author == null) {
        // Nor what was kept, for someone who can't open it any more.
        val all = posts?.value.orEmpty().filter { thread.author != null && it.floor > 1 && it.html != null && !it.deleted }
        // Two that read on from each other: the best liked, and what was said to it, or next.
        val best = all.maxByOrNull { it.like_count * 1000 - it.floor } ?: return@remember emptyList()
        val after = all.find { it.reply_to?.floor == best.floor } ?: all.firstOrNull { it.floor > best.floor } ?: all.lastOrNull { it.floor < best.floor }
        listOfNotNull(best, after).distinctBy { it.floor }.sortedBy { it.floor }
    }
    Column(Modifier.fillMaxWidth().clickable { onOpen(null) }.padding(horizontal = EDGE, vertical = 16.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Starter(thread)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Words(thread.title, style = Type.title, lines = 3)
                Words("${thread.board.name}，${thread.reply_count} 条回复，${ago(thread.created_at, now)}", style = Type.tiny, color = colors.soft, lines = 1)
            }
        }
        if (quoted.isEmpty()) thread.line?.let { Words(it.words(), Modifier.padding(start = 54.dp), Type.small, colors.soft, lines = 2) }
        for (post in quoted) Row(Modifier.padding(start = 54.dp), Arrangement.spacedBy(8.dp)) {
            Avatar(post.author, 26.dp, seed = post.thread_id)
            Words(
                bodyOf(post.html.orEmpty()).plain().replace('\n', ' '),
                Modifier.clip(RoundedCornerShape(4.dp, 14.dp, 14.dp, 14.dp)).background(colors.bubble).clickable { onOpen(post.floor) }.padding(horizontal = 12.dp, vertical = 6.dp),
                Type.small, lines = 3,
            )
        }
    }
}

@Composable
private fun NewsRow(message: ClockMessage, plan: List<Planned>) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val only = message.programs.singleOrNull()
    val table = rememberKept(Keys.programs(currentCohort(now()))).value?.value.orEmpty()
    val program = remember(table, only) { table.find { it.id == only } }
    val planned = plan.find { it.program.id == only }
    Item(
        program?.let { "${it.school.name} ${it.college.name}" } ?: message.told(null).first, onClick = {
            pocket.used(TodayBlock.COLLEGES)
            if (only != null) navigator.open(Screen.Program(only, program)) else screenFor(BuildConfig.CLOCK + message.link)?.let(navigator::open)
        },
        about = message.body.ifEmpty { null }, lead = { if (program != null) SchoolLogo(program.school.name, program.school.logo, 40.dp) else Lead(Icons.Cap) }, lines = 1,
    ) { program?.let { WantButton(it, planned) } }
}

@Composable
private fun AskedRow(thread: Thread, now: Long, onOpen: (reply: Boolean) -> Unit) {
    Item(thread.title, onClick = { onOpen(false) }, about = "${thread.board.name}，${ago(thread.created_at, now)}", lead = { Starter(thread) }, aboutLines = 1) {
        Pill("回答", { onOpen(true) }, look = Look.TONAL)
    }
}

/** How far one has read in it, as a ring that fills. */
@Composable
private fun GoOnRow(thread: Thread, more: Int, onOpen: () -> Unit) {
    val read = 1 - more / thread.floor_count.coerceAtLeast(1).toFloat()
    val (line, teal) = colors.line to colors.teal
    Item(thread.title, onClick = onOpen, about = "读到第 ${thread.floor_count - more} 楼，还有 $more 楼", aboutLines = 1, lead = {
        Box(
            Modifier.size(40.dp).drawBehind {
                val stroke = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round)
                val edge = stroke.width / 2
                val area = Size(size.width - stroke.width, size.height - stroke.width)
                drawArc(line, 0f, 360f, false, Offset(edge, edge), area, style = stroke)
                drawArc(teal, -90f, 360f * read, false, Offset(edge, edge), area, style = stroke)
            }, Alignment.Center,
        ) { Words("${(read * 100).toInt()}%", style = Type.tiny.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"), color = colors.soft) }
    }) { Mark(Icons.Next, 17.dp, colors.soft.copy(alpha = 0.65f)) }
}
