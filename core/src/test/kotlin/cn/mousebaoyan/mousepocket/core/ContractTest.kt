package cn.mousebaoyan.mousepocket.core

import cn.mousebaoyan.mousepocket.forum.MergedInto
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Test

// What the app needs of the sites, written to contract/ for them to check their own API documents
// against (docs/design.md §9): phones that don't update go on asking for these.
//
// To write the files anew after a change: ./gradlew :core:test --tests '*ContractTest*' -Pcontract

/**
 * [query] and [body] say what is sent, by type, or as it is where it is one of a few words or numbers: "integer|null",
 * "want|applied", "1..30". A name ending in ? isn't always there. [answer] is null where nothing is read of it.
 */
private class Call(val method: String, val path: String, val query: JsonObject? = null, val body: JsonObject? = null, val answer: SerialDescriptor? = null)

private inline fun <reified T> get(path: String, vararg query: Pair<String, Any>) = Call("GET", path, query = json(*query), answer = serializer<T>().descriptor)
private fun tell(method: String, path: String, vararg body: Pair<String, Any>) = Call(method, path, body = json(*body))
private inline fun <reified T> ask(method: String, path: String, vararg body: Pair<String, Any>) = Call(method, path, body = json(*body), answer = serializer<T>().descriptor)

/** The document has [body] as sometimes missing, though it comes when asked for. */
@Serializable
private data class Source(val body: String = "")

@Serializable
private data class Rendered(val html: String)

private val MARKDOWN = json("markdown" to "string")
private val PRIZES = listOf(json("name" to "string", "winners" to "1..100"))
/** What 今天 asked for up to 0.3.0. */
@Serializable
private data class NewThreads(val items: List<Thread>, val total: Int)

private const val WRITINGS = "discussion|question|poll|positioning|lottery|null"

private fun draftOf(poll: Any = "null", lottery: Any = "null", positioning: Any = "null") = tell(
    "PUT", "/me/drafts/{}", "title" to "string", "board" to "string|null", "kind" to WRITINGS, "poll" to poll, "lottery" to lottery, "positioning" to positioning,
    "tags" to listOf("string"), "author_anonymous" to "boolean", "anonymous_replies" to "boolean", "body" to "string", "reply_to_id" to "null",
)

private fun threadOf(kind: String, vararg more: Pair<String, Any>) = ask<ThreadDetail>(
    "POST", "/threads", "kind" to kind, "board" to "string", "tags" to listOf("string"), "anonymous" to "boolean", "anonymous_replies" to "boolean",
    "title" to "string", "content" to MARKDOWN, *more,
)

private val FORUM = listOf(
    get<LoginMethods>("/auth/methods"),
    ask<LoginCode>("POST", "/auth/code"),
    get<LoginCode>("/auth/code"),
    tell("POST", "/auth/email", "qq" to "integer"),
    tell("POST", "/auth/email/verify", "qq" to "integer", "code" to "string"),
    tell("POST", "/auth/logout"),
    get<Me>("/me"),
    tell(
        "PATCH", "/me", "weekly_email?" to "boolean", "hide_from_guests?" to "boolean", "relations_public?" to "boolean", "allow_proxy?" to "boolean", "notify_email?" to "true",
        "notify_prefs?" to json(
            *listOf("reply", "mention", "thread_reply", "watching", "following", "solved", "lottery", "like", "boost", "badge", "level").map { "$it?" to json("email" to "boolean") }.toTypedArray(),
        ),
    ),
    tell(
        "PATCH", "/me", "custom_name?" to "string|null", "custom_bio?" to "string|null", "title_badge_id?" to "integer|null",
        "background?" to "mist|paper|waves|sunrise|stars|aurora|shimmer|gilded|null", "frame?" to "teal|apricot|flow|breath|laurel|sprout|gilt|trophy|wreath|confetti|medal|null",
        "user_status?" to json("emoji" to "string", "text" to "string", "until" to "integer|null"),
    ),
    tell("PATCH", "/me", "user_status" to "null"),
    get<MySettings>("/me/settings"),
    // A form with the picture in it.
    Call("PUT", "/me/avatar"),
    tell("DELETE", "/me/avatar"),
    get<CoinPage>("/me/coins", "since?" to "integer", "until?" to "integer", "reason?" to "check_in|liked|accepted|bounty|question|look", "cursor?" to "integer"),
    get<Items<Badge>>("/badges"),
    get<Items<SessionInfo>>("/me/sessions"),
    tell("DELETE", "/me/sessions/{}"),
    tell("PUT", "/me/phone", "notifies" to "boolean"),
    ask<Proof>("PUT", "/me/phone/proof", "certificates" to listOf("string")),
    tell(
        "PUT", "/me/phone/days/{}", "version" to "string", "counts" to json("*" to "integer"), "times" to json("*" to listOf("integer")), "switches" to listOf("string"),
        "crashes" to listOf(json("at" to "integer", "frozen" to "boolean", "trace" to "string")),
    ),
    tell("DELETE", "/me/phone/days"),
    get<Items<DraftBrief>>("/me/drafts"),
    get<Draft>("/me/drafts/{}"),
    draftOf(),
    draftOf(
        poll = json(
            "options" to listOf("string"), "multiple" to "boolean", "max_choices" to "integer|null", "anonymous" to "boolean", "results" to "voted|always",
            "days" to "1..30|null", "closes_at" to "integer|null",
        ),
    ),
    draftOf(lottery = json("prizes" to PRIZES, "entry" to "button|reply", "min_level" to "0..5", "days" to "1..30|null", "draws_at" to "integer|null")),
    draftOf(positioning = json("fields" to json("*" to "string"), "schools" to listOf("string"))),
    tell("PUT", "/me/drafts/{}", "body" to "string", "author_anonymous" to "boolean", "reply_to_id" to "integer|null"),
    tell("DELETE", "/me/drafts/{}"),
    get<Page<Notification>>("/notifications", "cursor?" to "string"),
    tell("POST", "/notifications/read", "ids" to listOf("integer")),
    tell("POST", "/notifications/read", "all" to "true"),
    tell("POST", "/notifications/shown", "shown" to listOf(json("id" to "integer", "count" to "integer"))),
    tell("POST", "/mail/clicks", "mail" to "string"),
    Call("GET", "/stream", query = json("app" to "true")),
    get<Items<Board>>("/boards"),
    get<Items<Tag>>("/tags"),
    get<Page<Thread>>(
        "/threads", "view" to "latest|hot|created|unread|unsolved|unanswered|unvoted|posted|bookmarked|read",
        "board?" to "string", "tag?" to "string", "since?" to "integer", "until?" to "integer", "cursor?" to "string", "lines" to "true",
    ),
    // Several tags since 0.4.0, one up to then.
    get<Page<Thread>>("/threads", "tag" to listOf("string")),
    get<Narrowings>(
        "/threads/tags", "view" to "latest|hot|created|unread|unsolved|unanswered|unvoted|posted|bookmarked|read|frequent",
        "board?" to "string", "tag?" to listOf("string"), "since?" to "integer", "until?" to "integer",
    ),
    get<NewThreads>("/threads/new", "since" to "integer"),
    get<Page<Frequent>>("/threads/frequent", "tag?" to "string", "cursor?" to "string"),
    get<Page<Frequent>>("/threads/frequent", "tag" to listOf("string")),
    threadOf("discussion|question"),
    threadOf(
        "poll",
        "poll" to json("options" to listOf("string"), "multiple" to "boolean", "max_choices" to "integer|null", "anonymous" to "boolean", "results" to "voted|always", "closes_at" to "integer|null"),
    ),
    threadOf("poll", "poll" to json("preset" to "positioning", "rows" to listOf("string"))),
    threadOf("lottery", "lottery" to json("prizes" to PRIZES, "entry" to "button|reply", "min_level" to "0..5", "draws_at" to "integer")),
    get<ThreadDetail>("/threads/{}"),
    ask<ThreadDetail>("PATCH", "/threads/{}", "title?" to "string", "tags?" to listOf("string")),
    ask<ThreadDetail>("PATCH", "/threads/{}", "board?" to "string", "pinned?" to "0..2", "featured?" to "boolean", "locked?" to "boolean", "status?" to "visible|hidden", "reason?" to "string"),
    tell("POST", "/threads/{}/suggestions", "title?" to "string", "board?" to "string", "tags?" to listOf("string"), "reason?" to "string"),
    tell("PATCH", "/suggestions/{}", "status" to "accepted|rejected"),
    ask<MergedInto>("POST", "/threads/{}/merge", "into" to "integer", "title" to "string", "board" to "string", "tags" to listOf("string"), "kind" to "discussion|question"),
    get<Items<Alias>>("/threads/{}/aliases"),
    get<Items<Writer>>("/threads/{}/poll/options/{}/voters"),
    tell("DELETE", "/threads/{}"),
    get<Items<Post>>("/threads/{}/posts", "after" to "integer", "limit" to "500"),
    ask<Post>("POST", "/threads/{}/posts", "content" to MARKDOWN, "reply_to_id?" to "integer", "anonymous?" to "boolean"),
    Call("GET", "/threads/{}/stream"),
    tell("POST", "/threads/{}/read", "floors" to listOf(listOf("integer")), "seconds" to "0..120"),
    tell("PUT", "/threads/{}/bookmark"),
    tell("DELETE", "/threads/{}/bookmark"),
    tell("PUT", "/threads/{}/subscription", "level" to "watching|normal|muted"),
    // The document says these two may be null wherever they are, though here they never are.
    ask<Poll?>("PUT", "/threads/{}/poll/vote", "options" to listOf("integer")),
    ask<Poll?>("POST", "/threads/{}/poll/close"),
    ask<Lottery?>("PUT", "/threads/{}/lottery/entry"),
    ask<Lottery?>("DELETE", "/threads/{}/lottery/entry"),
    ask<Lottery?>("POST", "/threads/{}/lottery/cancel"),
    get<Items<LotteryEntry>>("/threads/{}/lottery/entries"),
    ask<ThreadDetail>("PUT", "/threads/{}/answers/{}"),
    ask<ThreadDetail>("DELETE", "/threads/{}/answers/{}"),
    get<Source>("/posts/{}", "body" to "markdown"),
    ask<Post>("PATCH", "/posts/{}", "content" to MARKDOWN),
    ask<Post>("PATCH", "/posts/{}", "status" to "visible|hidden", "reason?" to "string"),
    get<Items<Revision>>("/posts/{}/revisions"),
    get<Items<Reaction>>("/posts/{}/reactions"),
    tell("DELETE", "/posts/{}"),
    tell("PUT", "/posts/{}/reaction", "emoji" to REACTIONS.keys.joinToString("|")),
    tell("DELETE", "/posts/{}/reaction"),
    tell("PUT", "/posts/{}/boost", "body" to "string"),
    tell("DELETE", "/posts/{}/boost"),
    tell("POST", "/posts/{}/report", "reason" to "string"),
    tell("POST", "/boosts/{}/report", "reason" to "string"),
    tell("DELETE", "/boosts/{}"),
    tell("PUT", "/posts/{}/archive-flag"),
    tell("DELETE", "/posts/{}/archive-flag"),
    ask<Rendered>("POST", "/preview", "markdown" to "string"),
    // A form with the picture in it.
    Call("POST", "/uploads", answer = serializer<Upload>().descriptor),
    get<SearchHits>("/search", "q" to "string", "sort" to "relevance|created|last_post|hot", "since?" to "integer", "until?" to "integer", "author?" to "string", "cursor?" to "integer"),
    get<SearchHits>("/search", "q" to "string", "board?" to "string", "tag?" to listOf("string"), "view?" to "read|posted|bookmarked"),
    get<Items<SimilarThread>>("/search/similar", "text" to "string"),
    get<Page<Writer>>("/users/search", "q" to "string"),
    get<Items<Writer>>("/users", "q" to "string"),
    get<User>("/users/{}"),
    get<LevelProgress>("/users/{}/level"),
    get<Showcase>("/users/{}/showcase"),
    get<Digest>("/users/{}/summary"),
    get<Items<WonBadge>>("/users/{}/badges"),
    get<Page<Thread>>("/users/{}/threads", "since?" to "integer", "until?" to "integer", "cursor?" to "string"),
    get<Page<UserPost>>("/users/{}/posts", "solved?" to "true", "since?" to "integer", "until?" to "integer", "cursor?" to "integer"),
    get<Page<LikedPost>>("/users/{}/likes", "since?" to "integer", "until?" to "integer", "cursor?" to "integer"),
    get<Page<Relation>>("/users/{}/relations", "list" to "following|followers|endorsing|endorsers", "cursor?" to "integer"),
    tell("PUT", "/users/{}/follow"),
    tell("DELETE", "/users/{}/follow"),
    tell("PUT", "/users/{}/endorsement"),
    tell("DELETE", "/users/{}/endorsement"),
    tell("PUT", "/users/{}/restriction", "type" to "mute|ban", "until" to "integer|null", "reason" to "string"),
    tell("DELETE", "/users/{}/restriction"),
    tell("PATCH", "/users/{}", "role" to "user|moderator|admin|null"),
    tell("PUT", "/users/{}/level", "level" to "0..5", "locked" to "boolean"),
    tell("DELETE", "/users/{}/customization/{}", "reason" to "string"),
    get<Page<Report>>("/admin/reports", "cursor?" to "integer"),
    tell("PATCH", "/admin/reports/{}", "status" to "resolved|dismissed"),
    get<Page<Held>>("/admin/content", "cursor?" to "integer"),
    get<Page<Suggested>>("/admin/suggestions", "cursor?" to "integer"),
    get<Page<Flagged>>("/admin/archive-flags"),
    tell("DELETE", "/admin/archive-flags/{}"),
)

private val CLOCK = listOf(
    tell("POST", "/auth/logout"),
    get<ClockMe>("/me"),
    tell("PUT", "/me/phone", "notifies" to "boolean"),
    get<EmailSettings>("/me/email-settings"),
    tell(
        "PATCH", "/me/email-settings",
        *listOf("deadline_soon", "deadline_changed", "college_news", "inclusion_result", "feedback_result").map { "$it?" to "boolean" }.toTypedArray(),
    ),
    get<Applications>("/me/applications"),
    get<Subscriptions>("/me/subscriptions"),
    get<Follows>("/me/follows", "cohort" to "integer"),
    get<ClockMessages>("/messages"),
    tell("POST", "/messages/seen", "ids" to listOf("integer")),
    tell("POST", "/messages/seen", "up_to" to "integer"),
    tell("POST", "/messages/shown", "ids" to listOf("integer")),
    get<SchoolList>("/colleges"),
    get<CollegePage>("/colleges/{}"),
    tell("PATCH", "/me/follows", "follow" to listOf("integer"), "unfollow" to listOf("integer")),
    // Up to 0.3.0.
    tell("PUT", "/colleges/{}/follow"),
    tell("DELETE", "/colleges/{}/follow"),
    tell("PUT", "/colleges/{}/tags/{}"),
    tell("DELETE", "/colleges/{}/tags/{}"),
    get<InclusionRequests>("/inclusion-requests"),
    tell("POST", "/inclusion-requests", "college_id" to "integer", "url_hint" to "string|null"),
    tell("POST", "/inclusion-requests", "school_id" to "integer", "college_name" to "string", "url_hint" to "string|null"),
    tell("POST", "/inclusion-requests", "school_name" to "string", "college_name" to "string", "url_hint" to "string|null"),
    tell("PUT", "/inclusion-requests/{}/vote"),
    tell("DELETE", "/inclusion-requests/{}/vote"),
    get<ProgramTable>("/programs", "cohort" to "integer"),
    get<ExpectedList>("/programs/expected", "cohort" to "integer", "school?" to "integer"),
    get<ProgramTable>("/programs/by-notice", "url" to "string"),
    get<ProgramDetail>("/programs/{}"),
    get<ProgramVersions>("/programs/{}/versions"),
    tell("PUT", "/programs/{}/application", "stage" to Stage.entries.joinToString("|") { it.key }, "note" to "string"),
    tell("DELETE", "/programs/{}/application"),
    tell("PUT", "/programs/{}/subscription"),
    tell("DELETE", "/programs/{}/subscription"),
    tell("POST", "/programs/{}/feedback", "kind" to "problem", "field" to "string|null", "reason" to "string", "basis" to "string|null"),
    get<Findings>(
        "/review-items",
        "reason?" to "unparsed_date|no_deadline|conflicts_edit|implausible|evidence_not_found|evidence_in_picture|low_confidence|unknown_program|unknown_college|implausible_cohort|possible_duplicate",
        "page?" to "integer", "per_page" to "100",
    ),
    tell("POST", "/review-items/{}/accept", "program_id?" to "integer"),
    tell("POST", "/review-items/{}/reject"),
    tell("POST", "/programs/{}/verify"),
    tell("DELETE", "/programs/{}", "reason" to "string"),
    get<Snapshot>("/snapshots/{}"),
    Call("GET", "/snapshots/{}/attachments/{}"),
)

/** Pages of the sites rather than calls. */
private val PAGES = setOf("/login", "/healthz", "/app.json", "/faq/#{}", "/")

/** Whatever wraps other types is written out in place, as one name can't stand for all of them. */
private val WRAPPERS = setOf("Page", "Items")

private class Types {
    val named = sortedMapOf<String, JsonElement>()

    fun of(type: SerialDescriptor): JsonElement = when (type.kind) {
        PrimitiveKind.STRING -> JsonPrimitive("string")
        PrimitiveKind.BOOLEAN -> JsonPrimitive("boolean")
        PrimitiveKind.INT, PrimitiveKind.LONG -> JsonPrimitive("integer")
        PrimitiveKind.DOUBLE, PrimitiveKind.FLOAT -> JsonPrimitive("number")
        StructureKind.LIST -> JsonArray(listOf(of(type.getElementDescriptor(0))))
        StructureKind.MAP -> JsonObject(mapOf("*" to of(type.getElementDescriptor(1))))
        StructureKind.CLASS -> {
            val name = type.serialName.removeSuffix("?").substringAfterLast('.')
            if (name in WRAPPERS) fields(type) else {
                if (name !in named) {
                    named[name] = JsonPrimitive("being written")
                    named[name] = fields(type)
                }
                JsonPrimitive(name)
            }
        }
        // JSON taken as it comes.
        else -> JsonPrimitive("any")
    }

    /** One ending in ? may be null or missing, though it has to be there in the document. */
    private fun fields(type: SerialDescriptor) = JsonObject((0 until type.elementsCount).associate { i ->
        val free = type.isElementOptional(i) || type.getElementDescriptor(i).isNullable
        type.getElementName(i) + (if (free) "?" else "") to of(type.getElementDescriptor(i))
    })
}

private val PRETTY = Json { prettyPrint = true; prettyPrintIndent = "  " }

private fun contract(calls: List<Call>): String {
    val types = Types()
    val written = calls.map { call ->
        JsonObject(
            buildMap {
                put("call", JsonPrimitive("${call.method} ${call.path}"))
                call.query?.takeIf { it.isNotEmpty() }?.let { put("query", it) }
                call.body?.takeIf { it.isNotEmpty() }?.let { put("body", it) }
                call.answer?.let { put(if (it.isNullable) "answer?" else "answer", types.of(it)) }
            },
        )
    }
    return PRETTY.encodeToString(JsonElement.serializer(), JsonObject(mapOf("calls" to JsonArray(written), "types" to JsonObject(types.named)))) + "\n"
}

class ContractTest {
    private val root = File(System.getProperty("user.dir")).parentFile

    @Test
    fun `what the sites are held to is what the app asks for`() {
        for ((name, calls) in listOf("forum" to FORUM, "clock" to CLOCK)) {
            val file = File(root, "contract/$name.json")
            if (System.getProperty("contract") != null) file.apply { parentFile.mkdirs() }.writeText(contract(calls))
            assertEquals("contract/$name.json is out of date: run with -Pcontract", contract(calls), file.readText())
        }
    }

    @Test
    fun `no call is left out`() {
        val written = listOf("app", "core").asSequence().flatMap { File(root, "$it/src/main/kotlin").walk() }.filter { it.extension == "kt" }.flatMap { file ->
            Regex(""""(/[a-z](?:[^"$]|\$\{(?:[^{}"]|"[^"]*")*}|\$\w+)*)"""").findAll(file.readText()).map { it.groupValues[1] }
        }.map { it.replace(Regex("""\$\{(?:[^{}"]|"[^"]*")*}|\$\w+"""), "{}") }.filterNot { '\\' in it || it.startsWith("/api/") }.toSortedSet()
        assertEquals(emptySet<String>(), written - (FORUM + CLOCK).mapTo(HashSet()) { it.path } - PAGES)
    }
}
