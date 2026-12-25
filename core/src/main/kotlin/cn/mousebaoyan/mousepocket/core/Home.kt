package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.LocalDate
import java.time.MonthDay

// What the main site puts in /app.json for the app: the year's calendar, lists of what to read and the
// groups to join. What there is to read is whole at its own address, with .json for the last slash.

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
) {
    /** Its first day, of any year. The calendar is written by hand: a day that is none is found as the list comes in, not on a page. */
    @Transient
    val from: MonthDay = MonthDay.parse("--$start")
}

@Serializable
data class Milestone(val date: String, val label: String) {
    @Transient
    val day: LocalDate = LocalDate.parse(date)
}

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
data class Resource(val url: String, val title: String, val description: String = "", val category: String = "")

@Serializable
data class Talk(val url: String, val title: String, val date: String, val speakers: List<String> = emptyList(), val summary: String = "")

@Serializable
data class Question(val url: String, val title: String, val group: String = "", val answer: String = "", val link: HomeLink? = null)

/** One of the QQ groups; [everyone] says whether it takes students of every school. */
@Serializable
data class QQGroup(val name: String, val number: String, val label: String = "", val everyone: Boolean = true)

@Serializable
data class HomeContent(
    val phases: List<Phase> = emptyList(),
    val milestones: List<Milestone> = emptyList(),
    val experiences: List<Experience> = emptyList(),
    val resources: List<Resource> = emptyList(),
    val talks: List<Talk> = emptyList(),
    val faq: List<Question> = emptyList(),
    val groups: List<QQGroup> = emptyList(),
) {
    /** The phase [day] is in: each runs until the next starts. */
    fun phaseOn(day: LocalDate): Phase? =
        phases.lastOrNull { it.from <= MonthDay.from(day) }

    /** The next official date within [days] of [today]. */
    fun nextMilestone(today: LocalDate, days: Long = 14): Milestone? =
        milestones.filter { it.day in today..today.plusDays(days) }.minByOrNull { it.day }
}

/** An experience, whole. */
@Serializable
data class Story(val title: String, val author: String, val date: String, val school: String = "", val target: String = "", val minutes: Int = 0, val html: String)

/** A resource, whole, with where it is to be had. */
@Serializable
data class Tool(val title: String, val description: String = "", val link: String, val html: String)

@Serializable
data class Slide(val thumb: String, val image: String)

@Serializable
data class Chapter(val title: String, val page: Int)

/** The slides of one of a talk's speakers. */
@Serializable
data class Deck(val id: String, val title: String, val speaker: String = "", val pdf: String = "", val ratio: Float, val chapters: List<Chapter> = emptyList(), val pages: List<Slide>)

/** A talk, whole: where to watch it, and its slides. */
@Serializable
data class Recording(
    val title: String,
    val date: String,
    val speakers: List<String> = emptyList(),
    val summary: String = "",
    val minutes: Int? = null,
    val video: String,
    val decks: List<Deck> = emptyList(),
)
