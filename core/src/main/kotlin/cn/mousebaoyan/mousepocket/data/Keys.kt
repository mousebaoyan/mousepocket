package cn.mousebaoyan.mousepocket.data

import cn.mousebaoyan.mousepocket.core.About
import cn.mousebaoyan.mousepocket.core.Badge
import cn.mousebaoyan.mousepocket.core.Between
import cn.mousebaoyan.mousepocket.core.Board
import cn.mousebaoyan.mousepocket.core.ClockMe
import cn.mousebaoyan.mousepocket.core.ClockMessage
import cn.mousebaoyan.mousepocket.core.CollegePage
import cn.mousebaoyan.mousepocket.core.Draft
import cn.mousebaoyan.mousepocket.core.DraftBrief
import cn.mousebaoyan.mousepocket.core.Duties
import cn.mousebaoyan.mousepocket.core.EmailSettings
import cn.mousebaoyan.mousepocket.core.Expected
import cn.mousebaoyan.mousepocket.core.ExtraAlarm
import cn.mousebaoyan.mousepocket.core.Follow
import cn.mousebaoyan.mousepocket.core.HomeContent
import cn.mousebaoyan.mousepocket.core.LevelProgress
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.MySettings
import cn.mousebaoyan.mousepocket.core.Narrowings
import cn.mousebaoyan.mousepocket.core.Notification
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.ProgramDetail
import cn.mousebaoyan.mousepocket.core.ProgramVersion
import cn.mousebaoyan.mousepocket.core.Recording
import cn.mousebaoyan.mousepocket.core.School
import cn.mousebaoyan.mousepocket.core.Story
import cn.mousebaoyan.mousepocket.core.Subscriptions
import cn.mousebaoyan.mousepocket.core.Tag
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.Tool
import cn.mousebaoyan.mousepocket.core.User
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** The questions asked again and again, a list of its own on the forum. */
const val FREQUENT = "frequent"

/** Threads that have all of the [tags], of which none has more than [MOST_TAGS]. */
@Serializable
data class ThreadQuery(val view: String = "latest", val board: String? = null, val tags: List<String> = emptyList(), val within: Between = Between.ALL) {
    // No tag has a line break in it.
    internal val name: String get() = listOfNotNull(view, board.orEmpty(), tags.joinToString("\n"), within.since, within.until).joinToString(":")

    /** Whether one that is among them stays, as it is [now]. */
    fun keeps(was: Thread, now: Thread): Boolean = (board != was.board.slug || board == now.board.slug) && (was.tags - now.tags.toSet()).none(tags::contains)
}

const val MOST_TAGS = 5

/** Several pages in a row of what was asked for; [next] fetches the one after. */
@Serializable
data class ThreadList(val items: List<Thread>, val next: String?, val of: ThreadQuery = ThreadQuery())

/** Reminders someone turned off, by [cn.mousebaoyan.mousepocket.core.Alarm.key], and those they added. */
@Serializable
data class AlarmChoices(val off: Set<String> = emptySet(), val extra: List<ExtraAlarm> = emptyList())

/** A floor being changed, [from] what it says now [to] something else. */
@Serializable
data class Edit(val from: String, val to: String)

/** A draft as the forum last said it has it, and as it was sent since: anything else there is from another device. */
@Serializable
data class Heard(val said: JsonObject? = null, val sent: JsonObject? = null)

/** A new thread, as it was sent when no answer came: it may be there all the same. */
@Serializable
data class Attempt(val once: String, val written: Draft, val at: Long)

/** The names everything is kept under. */
object Keys {
    val me = key<Me>("me")
    /** Whose things these are, once their session has ended and until someone signs in. */
    val lapsed = key<Int>("lapsed")
    val level = key<LevelProgress>("level")
    val clockMe = key<ClockMe>("clock-me")
    val settings = key<MySettings>("settings")
    val badges = key<List<Badge>>("badges")
    val emails = key<EmailSettings>("emails")

    val boards = key<List<Board>>("boards")
    val tags = key<List<Tag>>("tags", mine = false)
    val schools = key<List<School>>("schools", mine = false)
    val home = key<HomeContent>("home", mine = false)
    fun story(path: String) = key<Story>("read:$path", mine = false)
    fun tool(path: String) = key<Tool>("read:$path", mine = false)
    fun recording(path: String) = key<Recording>("read:$path", mine = false)
    /** What the names of those of all cohorts start with. */
    val allPrograms = key<List<Program>>("programs:", mine = false)
    fun programs(cohort: Int) = key<List<Program>>("programs:$cohort", mine = false)
    fun expected(cohort: Int) = key<List<Expected>>("expected:$cohort", mine = false)
    fun expectedAt(cohort: Int, school: Int) = key<List<Expected>>("expected:$cohort:$school", mine = false)
    fun program(id: Int) = key<ProgramDetail>("program:$id", mine = false)
    fun versions(id: Int) = key<List<ProgramVersion>>("versions:$id", mine = false)
    fun college(id: Int) = key<CollegePage>("college:$id")

    /** What the names of all lists of threads start with. */
    val lists = key<ThreadList>("threads:")
    fun threads(query: ThreadQuery) = key<ThreadList>("threads:${query.name}")
    /** And of what those can be narrowed to. */
    val allNarrowings = key<Narrowings>("narrowings:")
    fun narrowings(query: ThreadQuery) = key<Narrowings>("narrowings:${query.name}")
    /** The last page of them by when they were begun. */
    val lately = key<List<Thread>>("lately")
    fun thread(id: Int) = key<ThreadDetail>("thread:$id")
    /** What the names of all parts of its floors start with. */
    fun allPosts(id: Int) = key<List<Post>>("posts:$id:")
    fun posts(id: Int, part: Int = 0) = key<List<Post>>("posts:$id:$part")
    fun user(id: Int) = key<User>("user:$id")
    fun about(id: Int) = key<About>("about:$id")
    fun draft(threadId: Int?) = key<Draft>("draft:${threadId ?: "new"}")
    val drafts = key<List<DraftBrief>>("drafts")
    fun heard(threadId: Int?) = key<Heard>("heard:${threadId ?: "new"}")
    val attempt = key<Attempt>("attempt")
    /** Only here, as the forum has no drafts of these. */
    fun edit(postId: Int) = key<Edit>("edit:$postId")

    /** What waits for those who look after the sites. */
    val duties = key<Duties>("duties")

    val plan = key<List<Planned>>("plan")
    /** What someone went off to apply to, to be asked how it went when they come back. */
    val applying = key<Planned>("applying")
    val subscriptions = key<Subscriptions>("subscriptions")
    val follows = key<List<Follow>>("follows")
    val alarms = key<AlarmChoices>("alarms")
    fun materials(programId: Int) = key<Set<String>>("materials:$programId")

    /** The web view was given the sessions, which it has to forget as they end. */
    val lent = key<Boolean>("lent", mine = false)
    /** When this login was last tried to be proven to be in the app itself, and whether it was. */
    val proof = key<Boolean>("proof")
    /** Whether the sites were last told that this phone shows what they have to say. */
    val phoneTold = key<Boolean>("phone-told")
    val notifications = key<List<Notification>>("notifications")
    val messages = key<List<ClockMessage>>("messages")

    /** What was searched for lately, and how someone described themselves when last asking for a 定位. */
    val searches = key<List<String>>("searches")
    val background = key<Map<String, String>>("background")

    /** Threads marked as looked at, on this phone alone: the floor count then. */
    val seen = key<Map<Int, Int>>("seen")
}
