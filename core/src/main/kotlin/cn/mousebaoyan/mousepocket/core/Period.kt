package cn.mousebaoyan.mousepocket.core

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** From the moment [since] up to but not at [until], or without the one or the other. */
@Serializable
data class Between(val since: Long? = null, val until: Long? = null) {
    operator fun contains(at: Long): Boolean = at >= (since ?: 0) && at < (until ?: Long.MAX_VALUE)

    companion object {
        val ALL = Between()
    }
}

/**
 * The period a list is narrowed to: the [last] so many of them, today among them, or all [from] one [to] another.
 * With neither it is all there are.
 */
@Serializable
data class Period(val last: Int = 0, val from: String? = null, val to: String? = null) : java.io.Serializable {
    val isAll: Boolean get() = last == 0 && from == null

    /** What it comes to on this day: the last few aren't the same tomorrow. */
    fun on(today: LocalDate): Between = Between(
        if (last > 0) today.minusDays(last - 1L).unix() else from?.let { LocalDate.parse(it).unix() }, to?.let { LocalDate.parse(it).plusDays(1).unix() },
    )

    fun label(thisYear: Int): String = when {
        last == 1 -> "今天"
        last > 1 -> "最近 $last 天"
        from == null || to == null -> "全部时间"
        from == to -> LocalDate.parse(from).text(thisYear)
        else -> "${LocalDate.parse(from).text(thisYear)} 至 ${LocalDate.parse(to).text(thisYear)}"
    }

    companion object {
        val ALL = Period()
        val MONTH = Period(last = 30)
        /** Those most people want, before some of their own. */
        val USUAL = listOf(ALL, Period(last = 1), Period(last = 7), MONTH)
    }
}
