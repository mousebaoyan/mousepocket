package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

// What waits for those who look after the forum and 鼠钟, as the two have it (docs/experience.md §10.5).

/** Something to decide on. */
sealed interface Waits {
    val id: Int

    /** Which one of its kind it is, however it has changed since. */
    val key: Any get() = javaClass to id
}

@Serializable
data class FloorOf(val id: Int, val floor: Int, val thread: ThreadRef, val author: Writer, val excerpt: String = "", val deleted: Boolean = false) {
    val ref get() = FloorRef(id, floor)
}

/** Of a floor, or of a [boost] under it; [held] is one that was hidden as it was reported, and shows again if that is turned down. */
@Serializable
data class Report(
    override val id: Int, val reason: String, val held: Boolean = false, val reporter: Writer, val post: FloorOf, val boost: Boost? = null, val created_at: Long,
) : Waits

/** Written in a board where nobody sees what is new before a moderator has. */
@Serializable
data class Held(override val id: Int, val floor: Int, val thread_id: Int, val title: String, val author: Writer, val excerpt: String = "", val created_at: Long) : Waits

@Serializable
data class Suggested(
    override val id: Int, val user: Writer, val title: String? = null, val board: BoardRef? = null, val tags: List<String>? = null, val reason: String? = null, val created_at: Long, val thread: Thread,
) : Waits {
    val suggestion get() = Suggestion(id, user, title, board, tags, reason, created_at)
}

/** Taken over from a group chat, and wrong as [count] people say. */
@Serializable
data class Flagged(val post: FloorOf, val count: Int, val flagged_at: Long) : Waits {
    override val id get() = post.id
}

@Serializable
data class FoundIn(val title: String, val url: String, val snapshot_id: Int)

@Serializable
data class FoundProgram(val id: Int, val name: String, val college: String, val school: String)

@Serializable
data class FoundField(val key: String, val value: JsonElement, val evidence: List<Evidence> = emptyList(), private val current: JsonObject? = null) {
    /** What the program has there now. */
    val now: JsonElement? get() = current?.get("value")?.takeIf { it !is JsonNull }
}

/** One a school has already. */
@Serializable
data class Known(val id: Int, val college_id: Int, val cohort: Int, val kind: String, val name: String, val apply: Window? = null)

/** What a notice has of one, which may have times nobody could tell the day of. */
@Serializable
data class Candidate(val college_id: Int, val cohort: Int, val kind: String, val name: String, val unresolved_dates: List<Unresolved> = emptyList())

/** A time as the notice puts it. */
@Serializable
data class Unresolved(val text: String)

/** A program from a notice, and those of the school it may be one of. */
@Serializable
data class Extracted(val colleges: List<ProgramCollege> = emptyList(), val programs: List<Known> = emptyList(), val program: Candidate) {
    /** What it is most likely the same as. */
    fun isLike(one: Known) = one.college_id == program.college_id && one.cohort == program.cohort && one.kind == program.kind
}

/** What 鼠钟 read in a notice and isn't sure of: a field of a program, or the program itself. */
@Serializable
data class Finding(val id: Int, val notice: FoundIn, val program: FoundProgram? = null, val field: FoundField? = null, val extracted: Extracted? = null, val created_at: Long)

/** Some of those for one [reason], and how many there are for each. */
@Serializable
data class Findings(val reason: String, val counts: Map<String, Int>, val items: List<Finding>, val total: Int, val page: Int, val per_page: Int) {
    val next: String? get() = "${page + 1}".takeIf { page * per_page < total }
}

/** Why it is asked decides what the answers to it are (鼠钟's docs/design.md §12.2). */
@Serializable
data class Doubt(val reason: String, val finding: Finding) : Waits {
    override val id get() = finding.id
}

/** All of it, as it was when last asked for. */
@Serializable
data class Duties(
    val reports: List<Report> = emptyList(), val held: List<Held> = emptyList(), val suggestions: List<Suggested> = emptyList(), val flags: List<Flagged> = emptyList(), val doubts: List<Doubt> = emptyList(),
) {
    val count get() = reports.size + held.size + suggestions.size + flags.size + doubts.size

    /** As a floor stands now: only a pending one is held, and one others can't see is flagged no more. */
    fun withFloor(post: Int, status: String) = copy(held = held.filter { it.id != post || status == "pending" }, flags = flags.filter { it.post.id != post || status == "visible" })

    /** The same of a whole thread, with which its replies are out of sight as well. */
    fun withThread(id: Int, status: String) =
        copy(held = held.filter { it.thread_id != id || it.floor > 1 || status == "pending" }, flags = flags.filter { it.post.thread.id != id || status == "visible" })

    /** All but those of these [keys]. */
    operator fun minus(keys: Set<Any>): Duties {
        fun <T : Waits> List<T>.left() = filter { it.key !in keys }
        return Duties(reports.left(), held.left(), suggestions.left(), flags.left(), doubts.left())
    }
}
