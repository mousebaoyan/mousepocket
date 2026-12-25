package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime

// 计划: the programs someone means to apply to, what comes next for each, which of their events
// clash, and when to remind of them (docs/reminders.md §3).

enum class Stage(val key: String, val label: String) {
    WANT("want", "想报"),
    APPLIED("applied", "已报名"),
    SUBMITTED("submitted", "已交材料"),
    ADMITTED("admitted", "入营"),
    EXCELLENT("excellent", "优营"),
    FAILED("failed", "未通过"),
    GAVE_UP("gave_up", "放弃");

    /** Over, one way or another. */
    val done get() = this == FAILED || this == GAVE_UP

    /** One further, for a swipe; null at the end. */
    val next get() = if (this < EXCELLENT) entries[ordinal + 1] else null

    companion object {
        fun of(key: String) = entries.find { it.key == key } ?: WANT
    }
}

/** A program in the plan; [detail] once fetched, which alone tells more than when to apply. */
@Serializable
data class Planned(
    val program: Program,
    val stageKey: String,
    val note: String = "",
    val updatedAt: Long = 0,
    val detail: ProgramDetail? = null,
) {
    val stage get() = Stage.of(stageKey)

    private val apply get() = detail?.let { d ->
        Window(d.field("apply:start")?.window?.start, d.field("apply:end")?.window?.end)
    } ?: Window(program.apply?.start, program.apply?.end)

    val rolling get() = program.apply?.rolling == true
    val opening: Moment? get() = apply.start?.let { Moment(OPENING, "报名开始", it) }
    val deadline: Moment? get() = apply.end?.let { Moment(DEADLINE, "报名截止", it, ends = true) }

    val event: Window?
        get() {
            val start = detail?.field("event:start")?.window?.start
            val end = detail?.field("event:end")?.window?.end
            return if (start == null && end == null) null else Window(start, end)
        }

    /** Everything with a time after applying, by the notice's own names. */
    val stretches: List<Stretch>
        get() = listOfNotNull(event?.let { Stretch("event", "活动", it) }) +
            detail?.fields.orEmpty().filter { it.field.startsWith("dates:") && !it.label.isApplying() }
                .mapNotNull { field -> field.window?.let { Stretch(field.field, field.label, it) } }

    /** The same, by when each begins and ends. */
    val dates: List<Moment> get() = stretches.flatMap(Stretch::moments)

    /** One of them by its key. */
    fun moment(key: String?): Moment? = (listOfNotNull(opening, deadline) + dates).find { it.key == key }

    /** The next thing with a time: until applied, when to apply; from then on, what follows. */
    fun next(now: Long): Moment? {
        if (stage.done) return null
        val ahead = if (stage == Stage.WANT) {
            listOfNotNull(opening?.takeIf { it.at > now }, deadline)
        } else {
            dates
        }
        return ahead.filter { it.over > now }.minByOrNull { it.at }
    }
}

/** Applying to the college itself, by whatever name; to the national system comes after. */
private fun String.isApplying() = "报名" in this && AFTER.none { it in this }
private val AFTER = listOf("推免", "教育部", "国家", "材料", "复试", "审", "确认", "通知")

/** The keys of when applying opens and closes. */
const val OPENING = "apply:start"
const val DEADLINE = "apply:end"

/** One end of a window. [ends] is a deadline or an end, which has passed only once the day is over. */
data class Moment(val key: String, val label: String, val value: TimeValue, val ends: Boolean = false) {
    val isDeadline: Boolean get() = key == DEADLINE

    /** 报名截止 6月30日 17:00 */
    fun text(thisYear: Int): String = "$label ${value.text(thisYear)}"
    val at: Long get() = if (ends) value.deadline() else value.start()
    val day: LocalDate get() = if (ends) value.deadlineDay else value.firstDay

    /** Until when it is still ahead: something on a day, at no stated hour, may be at any of it. */
    val over: Long get() = if (value.exact && value.time == null && !ends) day.plusDays(1).unix() else at
}

/** Something that goes on for a while, or happens once when only one end of it is known. */
data class Stretch(val key: String, val label: String, val window: Window)

private fun Stretch.moments(): List<Moment> {
    // What begins and ends on one day is one thing, at its start.
    val both = window.start != null && window.end != null && window.start != window.end && window.start.firstDay != window.end.lastDay
    return listOfNotNull(
        window.start?.let { Moment("$key:start", if (both) "${label}开始" else label, it) },
        window.end?.takeIf { both || window.start == null }
            ?.let { Moment("$key:end", if (both) "${label}结束" else label, it, ends = true) },
    )
}

/** Two events on the same days; [maybe] when a notice only said which part of the month. */
data class Clash(val with: Program, val days: Int, val maybe: Boolean)

private data class Days(val first: LocalDate, val last: LocalDate, val exact: Boolean)

private fun Planned.eventDays(): Days? {
    val window = event ?: return null
    val start = window.start ?: window.end ?: return null
    val end = window.end ?: start
    return Days(start.firstDay, maxOf(end.lastDay, start.lastDay), start.exact && end.exact)
}

/** The events of what was applied to that fall on the same days, by program. */
fun clashes(plan: List<Planned>): Map<Int, List<Clash>> {
    val going = plan.filter { it.stage in Stage.APPLIED..Stage.EXCELLENT }.mapNotNull { p -> p.eventDays()?.let { p to it } }
    return going.associate { (mine, days) ->
        mine.program.id to going.mapNotNull { (other, theirs) ->
            val first = maxOf(days.first, theirs.first)
            val last = minOf(days.last, theirs.last)
            if (other.program.id == mine.program.id || first > last) null
            else Clash(other.program, (last.toEpochDay() - first.toEpochDay()).toInt() + 1, !(days.exact && theirs.exact))
        }.sortedBy { it.maybe }
    }.filterValues { it.isNotEmpty() }
}

/** The plan in the order things come up, what is over last. */
fun List<Planned>.inOrder(now: Long): List<Planned> =
    sortedWith(compareBy({ it.stage.done }, { it.next(now)?.at ?: Long.MAX_VALUE }, { -it.updatedAt }))

/** When the phone rings, and about what where that is known: [key] stays the same however often this is worked out. */
data class Alarm(val key: String, val at: Long, val programId: Int, val moment: Moment?)

/** A time someone added themselves, [about] a [Moment] by its key: null when there was none after it. */
@Serializable
data class ExtraAlarm(val programId: Int, val at: Long, val about: String? = null)

val MORNING: LocalTime = LocalTime.of(9, 0)
val EVENING: LocalTime = LocalTime.of(20, 0)
/** Before most things begin that day. */
private val EARLY: LocalTime = LocalTime.of(8, 0)
private const val HOUR = 3600L

/** How long ahead of something the phone rings. [key] tells its alarms apart, and stays. */
enum class Ahead(val key: String, private val days: Long) {
    WEEK("7d", 7), DAYS("3d", 3), EVE("1d", 1), DAY("day", 0), SOON("3h", 0), LAST("1h", 0);

    /** Before a deadline: that many days before at 9, or hours, but never at night. */
    fun of(deadline: Moment): Long = when (this) {
        SOON -> awake(deadline.at - 3 * HOUR)
        LAST -> awake(deadline.at - HOUR)
        else -> deadline.day.minusDays(days).atTime(MORNING).unix()
    }

    /** Before something begins: the evening before is time enough to pack, and on the day itself early. */
    fun before(moment: Moment): Long = moment.day.minusDays(days).atTime(if (this == DAY) EARLY else EVENING).unix()

    /** As someone picks it, before a [deadline] or before something begins. */
    fun label(deadline: Boolean): String = when (this) {
        SOON -> "截止前 3 小时"
        LAST -> "截止前 1 小时"
        DAY -> if (deadline) "当天 9:00" else "当天 8:00"
        else -> (if (this == EVE) "前一天 " else "$days 天前 ") + if (deadline) "9:00" else "20:00"
    }
}

/** Between 23 and 8 it is the evening before that rings. */
private fun awake(at: Long): Long = at.beijing().let { time ->
    if (time.hour in 8..22) at else time.toLocalDate().minusDays(if (time.hour < 8) 1 else 0).atTime(EVENING).unix()
}

/** When the phone rings where nothing else was chosen for a program: before its deadline, and before what follows once applied. */
@Serializable
data class Rings(val deadline: Set<Ahead> = setOf(Ahead.DAYS, Ahead.DAY, Ahead.SOON), val event: Set<Ahead> = setOf(Ahead.EVE)) {
    companion object {
        /** What there is to choose from. */
        val DEADLINE = Ahead.entries.toList()
        val EVENT = listOf(Ahead.DAYS, Ahead.EVE, Ahead.DAY)
    }
}

/**
 * Until applied, before the deadline; from then on before what follows. Times that have passed or come
 * after what they remind of are left out, and only one is kept of those at the same time.
 */
fun alarmsFor(planned: Planned, now: Long, rings: Rings): List<Alarm> {
    val id = planned.program.id
    if (planned.stage.done) return emptyList()
    if (planned.stage == Stage.WANT) {
        val moment = planned.deadline ?: return emptyList()
        return Rings.DEADLINE.filter { it in rings.deadline }.map { Alarm("$id:${it.key}", it.of(moment), id, moment) }
            .filter { it.at > now && it.at < moment.at }.distinctBy { it.at }
    }
    return planned.dates.filter { it.value.exact && it.key != "event:end" }
        .flatMap { moment -> Rings.EVENT.filter { it in rings.event }.map { Alarm("$id:${moment.key}" + if (it == Ahead.EVE) "" else ":${it.key}", it.before(moment), id, moment) } }
        .filter { it.at > now }
        .distinctBy { it.at }
}

/** When someone may want to hear of it again, as long as that is some time before its [end]. */
fun laters(now: Long, end: Long?): List<Pair<String, Long>> {
    val today = now.beijingDay()
    return listOf(
        "15 分钟后" to now + HOUR / 4, "30 分钟后" to now + HOUR / 2, "1 小时后" to now + HOUR, "3 小时后" to now + 3 * HOUR,
        "今晚 20:00" to today.atTime(EVENING).unix(), "明天 9:00" to today.plusDays(1).atTime(MORNING).unix(),
    ).filter { (_, at) -> at > now + 600 && (end == null || at < end - 300) }.sortedBy { it.second }
}

/** A deadline that rang and that nobody has seen to: it rings again [at], and so many times in all as are [left]. */
@Serializable
data class Echo(val programId: Int, val at: Long, val left: Int)

/** How often a deadline rings again at most. */
const val ECHOES = 3

/** What rings again now, and what is left to: those that [rang] just now start anew, [every] so many minutes; 0 is never. */
fun echoed(before: List<Echo>, rang: Set<Int>, now: Long, every: Int): Pair<List<Int>, List<Echo>> {
    if (every == 0) return emptyList<Int>() to emptyList()
    val next = now + every * 60
    val (due, waiting) = before.filter { it.programId !in rang }.partition { it.at <= now }
    return due.map { it.programId } to waiting + due.filter { it.left > 1 }.map { it.copy(at = next, left = it.left - 1) } + rang.map { Echo(it, next, ECHOES) }
}

/** What a program's time having come and gone leaves to be told, and where each answer puts it. */
enum class Unsettled(val question: String, val answers: List<Pair<String, Stage>>) {
    APPLYING("报名已截止，是否已报名？", listOf("已报名" to Stage.APPLIED, "未报名" to Stage.GAVE_UP)),
    COMING("活动已开始，是否入营？", listOf("已入营" to Stage.ADMITTED, "未入营" to Stage.FAILED)),
    RESULT("活动已结束，结果如何？", listOf("优营" to Stage.EXCELLENT, "未通过" to Stage.FAILED)),
}

fun Planned.unsettled(now: Long): Unsettled? = when (stage) {
    Stage.WANT -> Unsettled.APPLYING.takeIf { deadline?.let { it.at <= now } == true }
    Stage.APPLIED, Stage.SUBMITTED -> Unsettled.COMING.takeIf { event?.run { start ?: end }?.let { it.exact && it.start() <= now } == true }
    Stage.ADMITTED -> Unsettled.RESULT.takeIf { event?.run { end ?: start }?.let { it.exact && it.deadline() <= now } == true }
    else -> null
}

/** Those of [extra] about this one, as long as they still matter: no deadline once applied, and nothing the notice no longer has. */
fun extrasFor(planned: Planned, extra: List<ExtraAlarm>, now: Long): List<Alarm> =
    if (planned.stage.done) emptyList()
    else extra.filter { it.programId == planned.program.id && it.at > now }.mapNotNull { added ->
        val moment = planned.moment(added.about)
        val matters = when (added.about) {
            null -> true
            OPENING, DEADLINE -> planned.stage == Stage.WANT
            else -> moment != null
        }
        if (matters) Alarm("${added.programId}:at ${added.at}", added.at, added.programId, moment) else null
    }
