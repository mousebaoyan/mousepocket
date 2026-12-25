package cn.mousebaoyan.mousepocket.core

import java.time.LocalDate

/** The three kinds of change, in the order they are told. */
enum class Change(val label: String) { NEW("新功能"), BETTER("改进"), FIXED("修复") }

/** One thing a version changed in the part of the app called [about]. */
data class Note(val change: Change, val about: String, val text: String)

/** A version as it was released on [day]. */
data class Version(val name: String, val day: LocalDate, val notes: List<Note>)

/** What a change can be about, in the order it is told. */
val AREAS = listOf("今天", "讨论", "院校", "计划", "搜索", "消息", "我的", "提醒", "小组件", "界面", "更新")

private val SECTION = Regex("""## (\d+\.\d+\.\d+) · (\d{4}-\d\d-\d\d)""")

/** The versions in CHANGELOG.md, the newest first. What isn't released yet is none of them. */
fun changelog(markdown: String): List<Version> {
    val versions = mutableListOf<Pair<MatchResult, MutableList<Note>>>()
    var released = false
    var change = Change.NEW
    var about = ""
    for (line in markdown.lines()) when {
        line.startsWith("## ") -> {
            val heading = SECTION.matchEntire(line)
            released = heading != null
            heading?.let { versions += it to mutableListOf() }
        }
        line.startsWith("### ") -> change = Change.entries.first { it.label == line.drop(4) }
        line.startsWith("#### ") -> about = line.drop(5)
        line.startsWith("- ") && released -> versions.last().second += Note(change, about, line.drop(2))
    }
    return versions.map { (heading, notes) -> Version(heading.groupValues[1], LocalDate.parse(heading.groupValues[2]), notes) }
}

/** Several versions' notes told as one: by kind, then by what they are about, each with the version it came in. */
fun List<Version>.together(): Map<Change, Map<String, List<Pair<Note, Version>>>> =
    flatMap { version -> version.notes.map { it to version } }
        .sortedWith(compareBy({ it.first.change }, { AREAS.indexOf(it.first.about) }))
        .groupBy { it.first.change }.mapValues { (_, notes) -> notes.groupBy { it.first.about } }
