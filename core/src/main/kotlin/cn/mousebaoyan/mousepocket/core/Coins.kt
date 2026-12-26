package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.Serializable

/** 鼠币 that came, or with a negative [amount] went. */
@Serializable
data class CoinEntry(val amount: Int, val reason: String, val day: String, val created_at: Long, val thread: ThreadRef? = null) {
    /** What tells it from the others: two may have come in one second, for two threads. */
    val key: String get() = "$day $reason $created_at ${thread?.id}"
}

/** What one reason brought or took over the days asked for. */
@Serializable
data class CoinTotal(val reason: String, val count: Int, val amount: Int)

@Serializable
data class CoinPage(val items: List<CoinEntry>, val next_cursor: String? = null, val totals: List<CoinTotal> = emptyList())

/** What comes every day by itself, and is told in one line for the day. */
private val DAILY = setOf("check_in", "liked")

/** One line of the details, of [day] or of so many [days] up to it. A day's routine is one, and anything else one by itself; the [first] of a day says which it is. */
data class CoinLine(val day: String, val entries: List<CoinEntry>, val first: Boolean = true) {
    val amount: Int = entries.sumOf { it.amount }
    val key: String = entries.first().let { if (it.reason in DAILY) day else it.key }
    /** With nothing but coming by, which many days in a row are. */
    val idle: Boolean = entries.all { it.reason == "check_in" }
    /** The earliest of its days, where it has more than one. */
    val since: String? = entries.last().day.takeIf { it != day }
}

/** [all] come by day, the latest first. Days one only came by on are one line [together], unless those are what is looked at. */
fun coinLines(all: List<CoinEntry>, together: Boolean = true): List<CoinLine> {
    val lines = all.groupBy { it.day }.flatMap { (day, entries) ->
        val (routine, own) = entries.partition { it.reason in DAILY }
        (listOfNotNull(routine.sortedBy { it.reason != "check_in" }.ifEmpty { null }) + own.map(::listOf)).mapIndexed { i, some -> CoinLine(day, some, i == 0) }
    }
    if (!together) return lines
    val alone = lines.groupingBy { it.day }.eachCount()
    return lines.fold(mutableListOf()) { made, line ->
        val before = made.lastOrNull()
        val both = before != null && before.idle && line.idle && alone[before.entries.last().day] == 1 && alone[line.day] == 1
        if (both) made[made.lastIndex] = before.copy(entries = before.entries + line.entries) else made += line
        made
    }
}
