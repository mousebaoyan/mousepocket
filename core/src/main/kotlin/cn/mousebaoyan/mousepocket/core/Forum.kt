@file:Suppress("PropertyName")

package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

// 鼠洞's API, as its docs/endpoints.md lists it: only the fields the app uses, under their own names.

/** What people call themselves, without the marks that turn round the direction of whatever follows. */
typealias Name = @Serializable(NameSerializer::class) String

object NameSerializer : KSerializer<String> by String.serializer() {
    override fun deserialize(decoder: Decoder): String = decoder.decodeString().filterNot { it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }
}

@Serializable
data class Page<T>(val items: List<T>, val next_cursor: String? = null)

@Serializable
data class Items<T>(val items: List<T>)

@Serializable
data class Frame(val key: String, val moving: Boolean = false)

@Serializable
data class UserStatus(val emoji: String, val text: String = "", val until: Long? = null)

/** Whoever wrote something: a user, or with [anonymous], only their [number] in the thread. */
@Serializable
data class Writer(
    val id: Int = 0,
    val display_name: Name,
    val avatar_url: String? = null,
    val role: String = "user",
    val level: Int = 0,
    val title: String = "",
    val user_status: UserStatus? = null,
    val frame: Frame? = null,
    val anonymous: Boolean = false,
    val number: Int = 0,
) {
    /** One an admin was shown who they are: to everyone else they are anonymous still, which their number says. */
    val revealed: Boolean get() = !anonymous && number > 0

    /** As everyone else sees them. */
    fun toOthers(): Writer = if (revealed) nobody(number) else this
}

/** Someone anonymous, by their [number] in the thread. */
fun nobody(number: Int) = Writer(display_name = if (number > 0) "匿名鼠 $number" else "匿名鼠", anonymous = true, number = number)

/** Who an anonymous one is; with [who] an admin was told that. */
@Serializable
data class Alias(val number: Int, val user: Writer)

fun Writer.reveal(who: Map<Int, Writer>): Writer = if (anonymous) who[number]?.copy(number = number) ?: this else this

@Serializable
data class BoardRef(val slug: String, val name: String, val color: String)

@Serializable
data class Board(
    val slug: String,
    val name: String,
    val description: String = "",
    val color: String,
    val default_kind: String = "discussion",
    val can_read: Boolean = true,
    val can_post: Boolean = false,
)

/** A school's has its [short_names] too. */
@Serializable
data class Tag(val id: Int, val name: String, val kind: String, val thread_count: Int = 0, val short_names: List<String> = emptyList()) {
    /** Whether what was [typed] is in one of its names. */
    fun goesBy(typed: String): Boolean = (short_names + name).any { it.contains(typed, ignoreCase = true) }
}

/** What a list of threads can be narrowed to further without coming to nothing: how many it has, in which boards and with which tags, the most common first. */
@Serializable
data class Narrowings(val total: Int, val boards: List<BoardCount>, val tags: List<TagCount>)

@Serializable
data class BoardCount(val slug: String, val name: String, val count: Int)

@Serializable
data class TagCount(val name: String, val kind: String, val count: Int)

/** Whether the forum takes the phone's word that this login is in the app itself, and why not. */
@Serializable
data class Proof(val genuine: Boolean, val refused: String? = null)

/** 一句话: the first sentence of an AI summary, or a reply and who said it. */
@Serializable
data class ThreadLine(val kind: String, val text: String, val author: Writer? = null, val floor: Int = 0)

/** Someone signed out isn't told the [author] of what only members may open. [listed_at] is when one read or kept it, on those lists. */
@Serializable
data class Thread(
    val id: Int,
    val board: BoardRef,
    val kind: String = "discussion",
    val title: String,
    val author: Writer? = null,
    val tags: List<String> = emptyList(),
    val pinned: Int = 0,
    val locked: Boolean = false,
    val solved: Boolean = false,
    val bounty_until: Long? = null,
    val reply_count: Int = 0,
    val floor_count: Int = 0,
    val view_count: Int = 0,
    val like_count: Int = 0,
    val last_post_at: Long = 0,
    val created_at: Long = 0,
    val last_read_floor: Int? = null,
    val line: ThreadLine? = null,
    val listed_at: Long? = null,
)

/** A question several people asked, on several days; [lead] is the first sentence of its summary. */
@Serializable
data class Frequent(val thread: Thread, val askers: Int, val lead: String? = null)

/** How much goes on in it, weighed as the forum's own hot list does (its docs/design.md §8.9). */
val Thread.heat: Int get() = reply_count * 2 + like_count + view_count / 20

/**
 * Those begun [since] someone was last here, and of the days before as many as it takes for [least], each as a whole, so that there is always
 * something. A later day comes first; of one day those of [schools], then what has the most going on.
 */
fun List<Thread>.newest(since: Long, schools: Set<String>, least: Int = 5): List<Thread> =
    groupBy { it.created_at.beijingDay() }.toSortedMap(reverseOrder()).values.fold(emptyList()) { later, day ->
        later + day.filter { later.size < least || it.created_at > since }
            .sortedWith(compareByDescending<Thread> { it.tags.any(schools::contains) }.thenByDescending { it.heat })
    }

@Serializable
data class PollOption(val id: Int, val row: Int = 0, val label: String, val votes: Int? = null, val abstain: Boolean = false)

@Serializable
data class Poll(
    val multiple: Boolean = false,
    val max_choices: Int? = null,
    val anonymous: Boolean = false,
    val results: String = "voted",
    val rows: List<String>? = null,
    val preset: String? = null,
    val closes_at: Long? = null,
    val closed: Boolean = false,
    val voter_count: Int = 0,
    val options: List<PollOption> = emptyList(),
    val my_votes: List<Int>? = null,
)

@Serializable
data class Prize(val name: String, val winners: Int, val won_by: List<Writer>? = null)

@Serializable
data class Lottery(
    val prizes: List<Prize>,
    val entry: String = "button",
    val min_level: Int = 0,
    val draws_at: Long,
    val drawn_at: Long? = null,
    val cancelled: Boolean = false,
    val entry_count: Int = 0,
    val entered: Boolean? = null,
)

/** Someone taking part; [prize] is the one they won, counting from 0. */
@Serializable
data class LotteryEntry(val user: Writer, val prize: Int? = null)
@Serializable
data class SummaryPoint(val text: String, val floors: List<Int> = emptyList())

@Serializable
data class Summary(val lead: String, val points: List<SummaryPoint> = emptyList(), val replies: Int = 0)

/** What someone who may not change a thread themselves would have changed of it; null what is to stay. */
@Serializable
data class Suggestion(
    val id: Int, val user: Writer, val title: String? = null, val board: BoardRef? = null, val tags: List<String>? = null, val reason: String? = null, val created_at: Long,
)

@Serializable
data class ThreadDetail(
    val id: Int,
    val board: BoardRef,
    val kind: String = "discussion",
    val title: String,
    val author: Writer,
    val tags: List<String> = emptyList(),
    /** 1 in its board, 2 everywhere. */
    val pinned: Int = 0,
    val featured: Boolean = false,
    val locked: Boolean = false,
    val solved: Boolean = false,
    val bounty_until: Long? = null,
    val reply_count: Int = 0,
    val floor_count: Int = 0,
    val view_count: Int = 0,
    val created_at: Long = 0,
    val url: String,
    val status: String = "visible",
    val author_anonymous: Boolean = false,
    val anonymous_replies: Boolean = false,
    val poll: Poll? = null,
    val lottery: Lottery? = null,
    val my_alias: Int? = null,
    val my_anonymity: String? = null,
    val read_floors: List<List<Int>> = emptyList(),
    val bookmarked: Boolean = false,
    val notify_level: String = "normal",
    val can: List<String> = emptyList(),
    val summary: Summary? = null,
    /** For its author and those who may decide on them. */
    val suggestions: List<Suggestion> = emptyList(),
)

@Serializable
data class ReplyTo(val id: Int, val floor: Int, val author: Writer)

@Serializable
data class Boost(val id: Int, val user: Writer, val body: String)

/** With everyone on it as an admin who asked is shown them, or as everyone else sees them. */
fun Post.reveal(who: Map<Int, Writer>) = seen { it.reveal(who) }
fun Post.toOthers() = seen(Writer::toOthers)
private fun Post.seen(look: (Writer) -> Writer) = copy(author = look(author), reply_to = reply_to?.let { it.copy(author = look(it.author)) }, boosts = boosts.map { it.copy(user = look(it.user)) })

/** A floor before it was changed for the [rev]th time, and by whom that was. */
@Serializable
data class Revision(val rev: Int, val title: String? = null, val body: String, val editor: Writer, val created_at: Long)

/** Someone who reacted to a floor, and how. */
@Serializable
data class Reaction(val user: Writer, val emoji: String)

@Serializable
data class Post(
    val id: Int,
    val thread_id: Int,
    val floor: Int,
    val author: Writer,
    val html: String? = null,
    val via: String = "web",
    val reply_to: ReplyTo? = null,
    val reply_count: Int = 0,
    val like_count: Int = 0,
    val reactions: Map<String, Int> = emptyMap(),
    val my_reaction: String? = null,
    val boosts: List<Boost> = emptyList(),
    val boost_count: Int = 0,
    val my_boost: String? = null,
    val my_archive_flag: Boolean? = null,
    val deleted: Boolean = false,
    val members_only: Boolean = false,
    val status: String = "visible",
    val accepted: Boolean = false,
    val can: List<String> = emptyList(),
    val edited_at: Long? = null,
    val created_at: Long,
)

/** What a search found, or, where that is nothing, what comes [near] it, by any of [words]: a school's name was looked for as all it goes by. */
@Serializable
data class SearchHits(val items: List<SearchHit>, val near: List<SearchHit> = emptyList(), val words: List<String> = emptyList(), val next_cursor: String? = null)

@Serializable
data class SearchHit(val thread: Thread, val post: FloorRef, val snippet: String)

/** Where the [words] of a search, the longest first, stand in what it found: one of letters and digits only as a whole. */
fun String.marks(words: List<String>): List<IntRange> {
    if (words.isEmpty()) return emptyList()
    val any = words.joinToString("|") { if (LATIN.matches(it)) "(?<![A-Za-z0-9])$it(?![A-Za-z0-9])" else Regex.escape(it) }
    return Regex(any, RegexOption.IGNORE_CASE).findAll(this).map { it.range }.toList()
}

private val LATIN = Regex("[A-Za-z0-9]+")

@Serializable
data class FloorRef(val id: Int, val floor: Int)

val Post.ref: FloorRef get() = FloorRef(id, floor)

@Serializable
data class ThreadRef(val id: Int, val title: String)

@Serializable
data class Notification(
    val id: Long,
    val type: String,
    val actor: Writer? = null,
    val count: Int = 1,
    val thread: ThreadRef? = null,
    val post: FloorRef? = null,
    val excerpt: String = "",
    val data: Map<String, String> = emptyMap(),
    val read: Boolean,
    val created_at: Long,
)

@Serializable
data class Restriction(val type: String, val until: Long? = null)

@Serializable
data class MyCounts(val posted: Int = 0, val bookmarked: Int = 0, val read: Int = 0, val badges: Int = 0)

@Serializable
data class Me(
    val id: Int,
    val display_name: Name,
    val avatar_url: String? = null,
    val role: String = "user",
    val level: Int = 0,
    val member_status: String = "member",
    val restriction: Restriction? = null,
    val coins: Int = 0,
    val counts: MyCounts = MyCounts(),
)

/** Whether they have what a level gives; moderators and up aren't held by levels. */
fun Me.reaches(level: Int): Boolean = this.level >= level || isStaff

/** What isn't said of each thing in its `can` goes by these. */
val Me.isStaff: Boolean get() = role in STAFF
val Me.isAdmin: Boolean get() = role in setOf("admin", "owner")
val STAFF = setOf("moderator", "admin", "owner")

@Serializable
data class BadgeRef(val id: Int, val name: String, val tier: String)

@Serializable
data class BadgeProgress(val have: Double, val need: Double)

/** [granted] is how often one was given it; [progress] how far one is where it can be counted; what a [hidden] one is for is told only once it is won. */
@Serializable
data class Badge(
    val id: Int,
    val name: String,
    val description: String,
    val tier: String,
    val grouping: String,
    val hidden: Boolean = false,
    val granted_count: Int = 0,
    val granted: Int = 0,
    val progress: BadgeProgress? = null,
)

/** One that someone has, how often, and since when. */
@Serializable
data class WonBadge(val id: Int, val name: String, val description: String, val tier: String, val count: Int = 1, val granted_at: Long)

@Serializable
data class Background(
    val preset: String? = null,
    val card_url: String? = null,
)

@Serializable
data class UserStats(
    val threads: Int = 0,
    val posts: Int = 0,
    val likes: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
    val endorsements: Int = 0,
    val solved: Int = 0,
    val badges: Int = 0,
    val days_visited: Int = 0,
    val read_seconds: Long = 0,
    val threads_read: Int = 0,
    val posts_read: Int = 0,
    val people_reached: Int = 0,
    val reads: Int = 0,
)

@Serializable
data class User(
    val id: Int,
    val display_name: Name,
    val avatar_url: String? = null,
    val role: String = "user",
    val level: Int = 0,
    val title: String = "",
    val user_status: UserStatus? = null,
    val frame: Frame? = null,
    val bio: String = "",
    val background: Background? = null,
    val background_opacity: Int = 100,
    val card: String? = null,
    val joined_at: Long? = null,
    val last_sent_at: Long? = null,
    /** Whether others may see what they liked, and whom they follow and endorse. */
    val relations_public: Boolean = true,
    val followed: Boolean? = null,
    val endorsed: Boolean? = null,
    val badges: List<BadgeRef> = emptyList(),
    val stats: UserStats = UserStats(),
    /** For themselves and moderators. */
    val restriction: Restriction? = null,
)

@Serializable
data class LevelItem(val key: String, val label: String, val have: Double, val need: Double)

/** Its [items] count what was done in the last [days], or with null, ever. */
@Serializable
data class NextLevel(val level: Int, val items: List<LevelItem>, val days: Int? = null)

@Serializable
data class LevelProgress(val level: Int, val locked: Boolean = false, val next: NextLevel? = null)

@Serializable
data class UserPost(
    val id: Int,
    val floor: Int,
    val thread: ThreadRef,
    val excerpt: String = "",
    val like_count: Int = 0,
    val created_at: Long,
)

/** A floor someone left a reaction on, with which and when. */
@Serializable
data class LikedPost(
    val id: Int,
    val floor: Int,
    val thread: ThreadRef,
    val excerpt: String = "",
    val emoji: String,
    val liked_at: Long,
)

/** One of a list of whom someone follows, or who follows or endorses whom. */
@Serializable
data class Relation(val user: Writer)

/** A thread someone put on their page. */
@Serializable
data class Pin(val id: Int, val title: String, val board: BoardRef, val reply_count: Int = 0, val like_count: Int = 0)

/** What someone wrote about themselves, and the threads they put forward. */
@Serializable
data class Showcase(val showcase_html: String? = null, val pins: List<Pin> = emptyList())

@Serializable
data class Fan(val user: Writer, val count: Int)

/** Someone's best liked floors, and who likes theirs most and whose they do: null where they keep that to themselves. */
@Serializable
data class Digest(val top_posts: List<UserPost> = emptyList(), val likers: List<Fan>? = null, val liked: List<Fan>? = null)

/** What there is to see of someone besides their card. */
@Serializable
data class About(val showcase: Showcase, val digest: Digest, val badges: List<WonBadge>)

@Serializable
data class NotifyPref(val site: Boolean = true, val email: Boolean? = null)

@Serializable
data class Unlocked(val backgrounds: List<String> = emptyList(), val frames: List<String> = emptyList())

/** [custom_name] and [custom_bio] are null while they follow QQ; [proxy_optional] and [usage_optional] tell whether the forum lets members turn those off. */
@Serializable
data class MySettings(
    val custom_name: String? = null,
    val custom_bio: String? = null,
    val avatar_custom: Boolean = false,
    val title_badge_id: Int? = null,
    val title_badges: List<BadgeRef> = emptyList(),
    val background: String? = null,
    val frame: String? = null,
    val unlocked: Unlocked = Unlocked(),
    val user_status: UserStatus? = null,
    val hide_from_guests: Boolean = false,
    val relations_public: Boolean = true,
    val allow_proxy: Boolean = true,
    val proxy_optional: Boolean = false,
    val usage_optional: Boolean = false,
    val notify_email: Boolean = true,
    val weekly_email: Boolean = true,
    val notify_prefs: Map<String, NotifyPref> = emptyMap(),
)

@Serializable
data class LoginMethods(val code: Boolean = false, val link: Boolean = false, val email: Boolean = false)

@Serializable
data class LoginCode(val status: String = "pending", val code: String = "", val expires_at: Long = 0, val hint: String = "")

@Serializable
data class SessionInfo(
    val id: Int,
    val device: String,
    val ip: String? = null,
    val last_seen_at: Long,
    val current: Boolean = false,
)

@Serializable
data class Upload(val id: Int, val url: String, val width: Int, val height: Int)

/**
 * How far the forum shrinks a picture (its server/platform/images.ts), so sending it larger is no use:
 * its long side to 2048, but its short one to no less than 1080, or a long screenshot couldn't be read.
 */
fun keptScale(width: Int, height: Int): Float {
    val long = maxOf(width, height).toFloat()
    return minOf(1f, maxOf(2048 / long, 1080f / minOf(width, height)), 16_383 / long)
}

@Serializable
data class DraftReplyTo(val id: Int, val floor: Int, val name: String)

@Serializable
data class DraftPoll(
    val options: List<String> = listOf("", ""),
    val multiple: Boolean = false,
    val max_choices: Int? = null,
    val anonymous: Boolean = false,
    val results: String = "voted",
    val days: Int? = null,
    val closes_at: Long? = null,
)

@Serializable
data class DraftPrize(val name: String = "", val winners: Int = 1)

@Serializable
data class DraftLottery(
    val prizes: List<DraftPrize> = listOf(DraftPrize()),
    val entry: String = "button",
    val min_level: Int = 0,
    val days: Int? = 3,
    val draws_at: Long? = null,
)

@Serializable
data class DraftPositioning(val fields: Map<String, String> = emptyMap(), val schools: List<String> = emptyList())

@Serializable
data class Draft(
    val thread_id: Int? = null,
    val title: String = "",
    val board: String? = null,
    val kind: String? = null,
    val poll: DraftPoll? = null,
    val lottery: DraftLottery? = null,
    val positioning: DraftPositioning? = null,
    val tags: List<String> = emptyList(),
    val author_anonymous: Boolean = false,
    val anonymous_replies: Boolean = false,
    val body: String = "",
    val reply_to: DraftReplyTo? = null,
    val updated_at: Long = 0,
)

/** Only what kind it is to be has been picked. */
val Draft.isEmpty: Boolean
    get() = title.isBlank() && body.isBlank() && poll?.options.orEmpty().all(String::isBlank) && lottery?.prizes.orEmpty().all { it.name.isBlank() } &&
        positioning?.schools.orEmpty().all(String::isBlank) && positioning?.fields.orEmpty().values.all(String::isBlank)

/**
 * This and what another device made of the same draft, neither knowing of the other, as one. What only one
 * of them changed since [before], as both last had it, is as that one has it; where both did, the words of
 * both stay, those from [there] first.
 */
fun Draft.with(there: Draft, before: JsonObject?): Draft {
    val (mine, theirs) = toSave() to there.toSave()
    fun inBoth(name: String) = mine[name] != before?.get(name) && theirs[name] != before?.get(name)
    val all = together(before, mine, theirs).jsonObject
    val made = ApiJson.decodeFromJsonElement(Draft.serializer(), all)
    val words = if (!inBoth("body")) made.body else if (there.body in body) body else if (body in there.body) there.body else there.body + "\n\n" + body
    // There is room for one title, so the other goes with the words.
    val title = there.title.takeIf { inBoth("title") && it != made.title }
    return made.copy(
        thread_id = thread_id, body = listOfNotNull(title, words).filter { it.isNotBlank() }.joinToString("\n\n"),
        // Of two kinds the one with something filled in.
        kind = if (inBoth("kind") && poll == null && lottery == null && positioning == null) there.kind ?: kind else made.kind,
        tags = made.tags.take(5), reply_to = listOfNotNull(reply_to, there.reply_to).find { JsonPrimitive(it.id) == all["reply_to_id"] },
    )
}

/** Changed in both since [before]: of lists and of what has parts, all that either wrote stays; what is on in either is on; and of the rest [mine] goes. */
private fun together(before: JsonElement?, mine: JsonElement, theirs: JsonElement): JsonElement {
    fun JsonElement.isNothing() = this is JsonPrimitive && (this is JsonNull || isString && content.isBlank())
    if (theirs == before || theirs.isNothing()) return mine
    if (mine == before || mine.isNothing()) return theirs
    if (mine is JsonObject && theirs is JsonObject) {
        val old = before as? JsonObject
        return JsonObject((theirs.keys + mine.keys).associateWith { together(old?.get(it), mine[it] ?: JsonNull, theirs[it] ?: JsonNull) })
    }
    if (mine is JsonArray && theirs is JsonArray) {
        val old = before as? JsonArray
        val lines = List(maxOf(mine.size, theirs.size, old?.size ?: 0)) { Triple(old?.getOrNull(it), mine.getOrNull(it), theirs.getOrNull(it)) }
        // Line by line, unless one was changed in both.
        val apart = lines.all { (was, here, there) -> here == was || there == was || here == there }
        return JsonArray(if (apart) lines.mapNotNull { (was, here, there) -> if (there == was) here else there } else (theirs + mine).distinct())
    }
    return if (mine == JsonPrimitive(false)) theirs else mine
}

/** How the address of a picture starts that only this phone has yet. */
const val HERE = "picture:"

/** Nothing left out, as the forum takes a poll or a lottery only whole. */
private val Whole = Json { encodeDefaults = true }

/** What the forum is sent to keep: of a reply only what a reply has. */
fun Draft.toSave(): JsonObject {
    val all = Whole.encodeToJsonElement(Draft.serializer(), this).jsonObject
    val own = if (thread_id == null) all - setOf("thread_id", "reply_to", "updated_at") else all.filterKeys { it == "body" || it == "author_anonymous" }
    return JsonObject(own + ("reply_to_id" to JsonPrimitive(reply_to?.id)))
}

@Serializable
data class DraftBrief(
    val thread: ThreadRef? = null,
    val title: String = "",
    val excerpt: String = "",
    val updated_at: Long,
)

@Serializable
data class SimilarThread(val thread: Thread, val score: Double)
