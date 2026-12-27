package cn.mousebaoyan.mousepocket.core

// 学校 is what the app is arranged around (docs/design.md §5): 鼠钟's schools, the forum's tags for
// them and the main site's experiences, matched by name.

/**
 * [school] is 鼠钟's, null while it hasn't taken it in; [tags] are the forum's, the school's own first.
 * [own] are the names that mean this school and no other: 东大 is two schools'.
 */
data class Place(val name: String, val school: School?, val tags: List<Tag>, val own: List<String> = listOf(name)) {
    /** The tag for the school as a whole, which new questions about it get. */
    val tag: Tag? get() = tags.firstOrNull { it.name == name }
    val threads: Int get() = tags.sumOf { it.thread_count }
}

/** What a tag for part of a school calls that part: 软件学院 of 浙江大学软件学院. */
fun Place.partOf(tag: Tag): String = tag.name.removePrefix(base(name))

// The institutes are 中国科学院's by name, and its university's to apply to.
private fun base(school: String) = if (school == "中国科学院大学") "中国科学院" else school

fun places(schools: List<School>, tags: List<Tag>): List<Place> {
    val byName = schools.associateBy { base(it.name) }
    val names = byName.keys.sortedByDescending { it.length }
    val mine = tags.filter { it.kind == "school" }.groupBy { tag -> names.find { tag.name.startsWith(it) } }
    val shared = schools.flatMap { it.short_names }.groupingBy { it }.eachCount().filterValues { it > 1 }
    val both = schools.map { school ->
        val found = mine[base(school.name)].orEmpty()
        Place(school.name, school, found.sortedWith(compareBy({ it.name != school.name }, { -it.thread_count })), listOf(school.name) + (school.short_names - shared.keys))
    }
    val rest = mine[null].orEmpty().map { Place(it.name, null, listOf(it)) }
    return both + rest
}

/** Schools by their whole names that someone may have started to write, or wrote short. */
fun List<Place>.meant(typed: String): List<String> = if (typed.isBlank()) emptyList() else
    filter { place -> place.name != typed && place.names.any { it.contains(typed, ignoreCase = true) } }.sortedByDescending { it.threads }.map { it.name }

/** A school's name, which is broken before its last word and not in it: 中国科学院, 大学. */
fun unbroken(school: String): String = school.replace("大学", "大\u2060学")

/** The names someone may write a school by, as 鼠钟 and the forum have them. */
val Place.names: List<String> get() = (listOf(name) + school?.short_names.orEmpty() + tag?.short_names.orEmpty()).distinctBy { it.lowercase() }

/** What to call a school where there is little room: 国科大, or 东北 where its short name is another's too. */
fun List<Place>.brief(school: String): String =
    find { it.name == school }?.own.orEmpty().drop(1).firstOrNull { it.first() > '\u2E80' } ?: school.removeSuffix("大学")

/** Experiences of those who ended up here: 去向 is written freely, 国科大信工所. */
fun Place.experiences(all: List<Experience>): List<Experience> =
    all.filter { experience -> own.any { it.length > 1 && experience.target.startsWith(it) } }

/**
 * The schools a text speaks of, by any of their names, in its order. The longest names are looked for
 * first and what they took is left out for the rest, as 山东大学 has 东大 in it; one in Latin letters
 * is a word by itself, or 「neural」 would be NEU.
 */
fun List<Place>.mentioned(text: String): List<Place> {
    val rest = StringBuilder(text.lowercase())
    val called = flatMap { place -> place.names.filter { it.length > 1 }.map { it.lowercase() to place } }.groupBy({ it.first }, { it.second })
    val found = mutableMapOf<Place, Int>()
    for ((name, places) in called.entries.sortedByDescending { it.key.length }) {
        var at = rest.indexOf(name)
        while (at >= 0) {
            val end = at + name.length
            if (name.last() !in 'a'..'z' || rest.getOrNull(at - 1) !in 'a'..'z' && rest.getOrNull(end) !in 'a'..'z') {
                for (place in places) found.merge(place, at, ::minOf)
                rest.replace(at, end, "\u0000".repeat(name.length))
            }
            at = rest.indexOf(name, end)
        }
    }
    return found.entries.sortedBy { it.value }.map { it.key }
}

data class Hits(
    val places: List<Place>,
    val colleges: List<Pair<School, College>>,
    val programs: List<Program>,
    val tags: List<Tag>,
    val reads: List<Read>,
)

/** Something on the main site to read. */
data class Read(val url: String, val title: String, val about: String, val kind: String)

fun HomeContent.reads(): List<Read> =
    experiences.map { Read(it.url, it.title, "${it.author}，去向 ${it.target}", "经验") } +
        resources.map { Read(it.url, it.title, it.description, "资源") } +
        talks.map { Read(it.url, it.title, it.summary, "直播") } +
        faq.map { Read(it.url, it.title, "", "常见问题") }

/**
 * What the phone already has for what was typed: every word has to be found, each in any of a thing's
 * names, so 「北辰 夏令营」 finds that school's summer camps. The closest first.
 */
fun find(query: String, places: List<Place>, programs: List<Program>, tags: List<Tag>, reads: List<Read>, now: Long): Hits {
    val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return Hits(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    fun rank(vararg names: String): Int? {
        var worst = 0
        for (word in words) {
            val best = names.minOf { name ->
                val text = name.lowercase()
                when {
                    text == word -> 0
                    text.startsWith(word) -> 1
                    word in text -> 2
                    else -> 9
                }
            }
            if (best == 9) return null
            worst = maxOf(worst, best)
        }
        return worst
    }
    fun <T> List<T>.ranked(names: (T) -> Array<String>): List<T> =
        mapNotNull { item -> rank(*names(item))?.let { it to item } }.sortedBy { it.first }.map { it.second }

    val found = places.ranked { it.names.toTypedArray() }
    val colleges = places.mapNotNull { it.school }
        .flatMap { school -> school.colleges.map { school to it } }
        .ranked { (school, college) -> arrayOf(school.name + college.name, college.name, *school.short_names.toTypedArray()) }
    return Hits(
        places = found,
        // A school's own name would list all of its colleges, which its page does.
        colleges = colleges.filter { (school, _) -> found.none { it.name == school.name } },
        programs = programs.ranked { p ->
            arrayOf(p.school.name, *p.school.short_names.toTypedArray(), p.college.name, KINDS[p.kind].orEmpty(), p.name)
        }.sortedWith(compareBy({ it.closes_at <= now }, { it.closes_at })),
        tags = tags.filter { it.kind != "school" }.ranked { arrayOf(it.name) },
        reads = reads.ranked { arrayOf(it.title, it.about) },
    )
}
