package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.MonthDay

// What the main site puts in /app.json for the app: the year's calendar and lists of what to read.

@Serializable
data class HomeLink(val label: String, val url: String)

@Serializable
data class Phase(
    val id: String,
    val name: String,
    val start: String,
    val range: String,
    val goal: String,
    val todo: List<String> = emptyList(),
    val links: List<HomeLink> = emptyList(),
)

@Serializable
data class Milestone(val date: String, val label: String)

@Serializable
data class Experience(
    val url: String,
    val title: String,
    val author: String,
    val date: String,
    val school: String = "",
    val target: String = "",
    val excerpt: String = "",
)

@Serializable
data class Resource(val url: String, val title: String, val description: String = "")

@Serializable
data class Talk(val url: String, val title: String, val date: String, val summary: String = "")

@Serializable
data class Question(val url: String, val title: String)

@Serializable
data class HomeContent(
    val phases: List<Phase> = emptyList(),
    val milestones: List<Milestone> = emptyList(),
    val experiences: List<Experience> = emptyList(),
    val resources: List<Resource> = emptyList(),
    val talks: List<Talk> = emptyList(),
    val faq: List<Question> = emptyList(),
) {
    /** The phase [day] is in: each runs until the next starts. */
    fun phaseOn(day: LocalDate): Phase? =
        phases.lastOrNull { MonthDay.parse("--${it.start}") <= MonthDay.from(day) }

    /** The next official date within [days] of [today]. */
    fun nextMilestone(today: LocalDate, days: Long = 14): Milestone? =
        milestones.filter { LocalDate.parse(it.date) in today..today.plusDays(days) }.minByOrNull { it.date }
}
