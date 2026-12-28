package cn.mousebaoyan.mousepocket.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

// Times as 鼠钟 reads them (its server/modules/programs/time.ts), everything in Beijing's, which has
// been UTC+8 all year since 1991.

val BEIJING: ZoneOffset = ZoneOffset.ofHours(8)

fun Long.beijing(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(this), BEIJING)
fun Long.beijingDay(): LocalDate = beijing().toLocalDate()
fun LocalDateTime.unix(): Long = toEpochSecond(BEIJING)
fun LocalDate.unix(): Long = atStartOfDay().unix()

private val PART_FIRST_DAY = mapOf("early" to 1, "mid" to 11, "late" to 21)
private val PARTS = mapOf("early" to "上旬", "mid" to "中旬", "late" to "下旬")
private val MARKS = mapOf("before" to "前", "about" to "前后")

/** The first day it can mean. */
val TimeValue.firstDay: LocalDate
    get() = if (month != null) YearMonth.parse(month).atDay(PART_FIRST_DAY[part] ?: 1) else LocalDate.parse(date)

/** The last day it can mean. */
val TimeValue.lastDay: LocalDate
    get() = when {
        month == null -> firstDay
        part == "early" || part == "mid" -> firstDay.plusDays(9)
        else -> YearMonth.parse(month).atEndOfMonth()
    }

/** Whether it says which day, or only which part of a month. */
val TimeValue.exact: Boolean get() = month == null

/** The earliest moment it can mean: when an application opens, say. */
fun TimeValue.start(): Long = when {
    time == null -> firstDay.unix()
    time == "24:00" -> firstDay.plusDays(1).unix()
    else -> firstDay.atTime(LocalTime.parse(time)).unix()
}

/**
 * When it has passed as a deadline, erring early: a bare date runs to the end of the day, one marked
 * 「前」 or 「前后」 to the end of the day before, part of a month only to its start.
 */
fun TimeValue.deadline(): Long = when {
    month != null || time != null -> start()
    mark != null -> firstDay.unix()
    else -> firstDay.plusDays(1).unix()
}

/** The day a deadline falls on, which reminders count back from, erring early the same way. */
val TimeValue.deadlineDay: LocalDate
    get() = if (mark != null && time == null) firstDay.minusDays(1) else firstDay

private fun date(day: LocalDate, thisYear: Int) =
    (if (day.year == thisYear) "" else "${day.year}年") + "${day.monthValue}月${day.dayOfMonth}日"

/** As the notice wrote it, the year left out when it is [thisYear]. */
fun TimeValue.text(thisYear: Int): String {
    if (month != null) {
        val of = YearMonth.parse(month)
        return (if (of.year == thisYear) "" else "${of.year}年") + "${of.monthValue}月" + (PARTS[part] ?: "")
    }
    val day = date(firstDay, thisYear)
    return if (time != null) "$day $time" else day + (MARKS[mark] ?: "")
}

/** What its end has in common with its start isn't said again. */
fun Window.text(thisYear: Int): String {
    val from = start?.text(thisYear)
    val sameDay = start?.time != null && start.date == end?.date
    val to = end?.time.takeIf { sameDay } ?: end?.text(start?.firstDay?.year ?: thisYear)
    return when {
        from != null && to != null -> if (from == to) from else "$from 至 $to"
        from != null -> "$from 起"
        else -> "至 ${to.orEmpty()}"
    }
}

/** Only the hour of a deadline that says it: 17:00. */
val TimeValue.clock: String get() = time ?: ""

private val WEEKDAYS = mapOf(
    DayOfWeek.MONDAY to "周一",
    DayOfWeek.TUESDAY to "周二",
    DayOfWeek.WEDNESDAY to "周三",
    DayOfWeek.THURSDAY to "周四",
    DayOfWeek.FRIDAY to "周五",
    DayOfWeek.SATURDAY to "周六",
    DayOfWeek.SUNDAY to "周日",
)

val LocalDate.weekday: String get() = WEEKDAYS.getValue(dayOfWeek)

fun LocalDate.text(thisYear: Int): String = date(this, thisYear)

/** How far off a day is, counted in days: 今天, 明天, 还有 3 天. */
fun daysAway(day: LocalDate, today: LocalDate): String = when (val days = ChronoUnit.DAYS.between(today, day)) {
    0L -> "今天"
    1L -> "明天"
    2L -> "后天"
    -1L -> "昨天"
    else -> if (days > 0) "还有 $days 天" else "${-days} 天前"
}

/** A deadline said in passing: 今天 17:00, 明天, 6月30日 17:00. */
fun TimeValue.near(today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, deadlineDay)
    if (month != null || days !in 0L..1L) return text(today.year)
    return listOfNotNull(if (days == 0L) "今天" else "明天", time).joinToString(" ")
}

/** How long until then, finer the nearer it is: 3 天, 1 天 22 小时, 5 小时 20 分. */
fun timeLeft(until: Long, now: Long): String {
    val seconds = until - now
    return when {
        seconds < 60 -> "不足 1 分钟"
        seconds < 3600 -> "${seconds / 60} 分钟"
        seconds < 86_400 -> {
            val minutes = seconds % 3600 / 60
            "${seconds / 3600} 小时" + if (minutes > 0) " $minutes 分" else ""
        }
        seconds < 3 * 86_400 -> {
            val hours = seconds % 86_400 / 3600
            "${seconds / 86_400} 天" + if (hours > 0) " $hours 小时" else ""
        }
        // As days are counted everywhere else.
        else -> "${ChronoUnit.DAYS.between(now.beijingDay(), (until - 1).beijingDay())} 天"
    }
}

/** When something was said, as chats write it: 刚刚, 9:05, 昨天, 6月27日. */
fun ago(at: Long, now: Long): String {
    val then = at.beijing()
    val today = now.beijingDay()
    return when {
        now - at < 60 -> "刚刚"
        now - at < 3600 -> "${(now - at) / 60} 分钟前"
        then.toLocalDate() == today -> clock(at)
        then.toLocalDate() == today.minusDays(1) -> "昨天"
        else -> then.toLocalDate().text(today.year)
    }
}

/** 9:05 */
fun clock(at: Long): String = at.beijing().let { "${it.hour}:${it.minute.toString().padStart(2, '0')}" }

/** A line between floors far apart: 今天 9:05, 昨天 23:10, 6月27日 9:05. */
fun moment(at: Long, now: Long): String {
    val day = at.beijingDay()
    val today = now.beijingDay()
    val date = when (day) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> day.text(today.year)
    }
    return "$date ${clock(at)}"
}

/** The cohort applying now: from November the camps are for the one after that just finished. */
fun currentCohort(now: Long): Int = now.beijingDay().let { it.year + if (it.monthValue >= 11) 2 else 1 }

enum class Status { UPCOMING, OPEN, CLOSED }

/** Null when the notice gave no times. */
fun statusOf(start: Long?, deadline: Long?, closesAt: Long, now: Long): Status? = when {
    closesAt <= now -> Status.CLOSED
    start != null && start > now -> Status.UPCOMING
    start == null && deadline == null -> null
    else -> Status.OPEN
}

fun Program.status(now: Long) = statusOf(apply_start, apply_deadline, closes_at, now)
