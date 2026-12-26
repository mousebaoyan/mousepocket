package cn.mousebaoyan.mousepocket.forum

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Board
import cn.mousebaoyan.mousepocket.core.FloorRef
import cn.mousebaoyan.mousepocket.core.Frequent
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Lottery
import cn.mousebaoyan.mousepocket.core.Narrowings
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Poll
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Tag
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.ThreadLine
import cn.mousebaoyan.mousepocket.core.ThreadRef
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.FREQUENT
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.ThreadList
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.data.Waiting
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.data.switch
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Floors are fetched and kept so many at a time: few threads have more, and of one that has only what is looked at is asked for. */
const val PART = 100
private const val THREADS_KEPT = 500
private const val LISTS_KEPT = 50
private const val WEEK = 7 * 86_400L

/** Which part of its thread a floor is in, counting from 0. */
fun partOf(floor: Int) = (floor - 1) / PART
/** The thread was merged into another, where its floors now are. */
class Merged(val threadId: Int, val floor: Int) : Exception()

class Threads(private val store: Store, private val forum: Site, private val sync: Sync, private val scope: CoroutineScope) {
    // ---- Lists

    /** [reading] is how far down the list someone is: the pages they scrolled through to get there stay under the new first one. */
    suspend fun refresh(query: ThreadQuery, reading: Int = 0) {
        sync.fetch(false, ask = { fetch(query, null) }) { page ->
            val new = page.items.associateBy { it.id }
            val old = get(Keys.threads(query))?.value?.takeIf { page.next_cursor != null && reading >= page.items.size }
            // Only where the two meet, or some would be missing between them; those at the top always do. What isn't there any more above that is gone.
            val met = old?.items?.indexOfLast { it.pinned == 0 && new[it.id]?.last_post_at == it.last_post_at } ?: -1
            put(Keys.threads(query), if (met < 0) ThreadList(page.items, page.next_cursor) else ThreadList(page.items + old!!.items.drop(met + 1).filter { it.id !in new }, old.next))
        }
        store.trim(Keys.lists.name, LISTS_KEPT)
    }

    suspend fun more(query: ThreadQuery) {
        val next = store.get(Keys.threads(query))?.value?.next ?: return
        once("more $query") {
            store.take(ask = { fetch(query, next) }) { page ->
                update(Keys.threads(query)) { list ->
                    // One that moved up since is only shown where it is now.
                    val known = list.items.mapTo(HashSet()) { it.id }
                    if (list.next != next) list else ThreadList(list.items + page.items.filter { it.id !in known }, page.next_cursor)
                }
            }
        }
    }

    private suspend fun fetch(query: ThreadQuery, cursor: String?): Page<Thread> =
        if (query.view == FREQUENT) {
            val page = forum.get<Page<Frequent>>("/threads/frequent", "tag" to query.tags, "cursor" to cursor)
            Page(page.items.map { it.thread.copy(line = ThreadLine(FREQUENT, listOfNotNull("${it.askers} 人问过", it.lead).joinToString("，"))) }, page.next_cursor)
        } else forum.get(
            "/threads", "view" to query.view, "board" to query.board, "tag" to query.tags, "since" to query.within.since, "until" to query.within.until,
            "cursor" to cursor, "lines" to true,
        )

    /** What else the list can be narrowed to. */
    suspend fun refreshNarrowings(query: ThreadQuery) {
        store.take(ask = {
            forum.get<Narrowings>("/threads/tags", "view" to query.view, "board" to query.board, "tag" to query.tags, "since" to query.within.since, "until" to query.within.until)
        }) { put(Keys.narrowings(query), it) }
        store.trim(Keys.allNarrowings.name, LISTS_KEPT)
    }

    suspend fun refreshLately() = sync.fetch(false, ask = { fetch(ThreadQuery("created"), null) }) { put(Keys.lately, it.items) }

    suspend fun refreshBoards() {
        store.take(ask = { forum.get<Items<Board>>("/boards") }) { put(Keys.boards, it.items) }
    }

    suspend fun refreshTags() = store.put(Keys.tags, forum.get<Items<Tag>>("/tags").items)

    /** Marked by hand as looked at, which only this phone knows. */
    suspend fun markSeen(thread: Thread) = store.update(Keys.seen, emptyMap()) { it + (thread.id to thread.floor_count) }
    // ---- One thread

    /** The thread and its first floors. Opening counts as a view, so [prefetch] only takes floors. */
    suspend fun open(id: Int) {
        try {
            sync.fetchShared(Keys.thread(id), Keys.posts(id), ask = {
                coroutineScope {
                    val detail = async { forum.get<ThreadDetail>("/threads/$id") }
                    floors(id, 0) to detail.await()
                }
            }) { (posts, detail) ->
                // What was read here isn't unread again for not having been told yet.
                val read = get(Keys.thread(id))?.value?.read_floors.orEmpty()
                put(Keys.thread(id), detail.copy(read_floors = joined(detail.read_floors, read)))
                put(Keys.posts(id), posts.of(0))
            }
            store.trim("posts:", THREADS_KEPT)
            store.trim("thread:", THREADS_KEPT)
        } catch (e: ApiException) {
            val to = e.details["thread_id"]
            if (e.code != "thread_merged" || to == null) throw e
            throw Merged(to.jsonPrimitive.int, e.details["floor"]?.jsonPrimitive?.int ?: 1)
        }
    }

    suspend fun refreshFloors(id: Int, part: Int, ahead: Boolean = false) = sync.fetchShared(Keys.posts(id, part), ask = { floors(id, part, ahead = ahead) }) { posts ->
        put(Keys.posts(id, part), posts.of(part))
        posts.lastOrNull()?.let { last -> update(Keys.thread(id)) { it.withFloor(last.floor) } }
    }

    /** Those someone wrote, changed or took away just now, as the forum tells while the thread is open. */
    suspend fun refreshThese(id: Int, floors: Set<Int>) {
        for ((part, some) in floors.groupBy(::partOf)) {
            val key = Keys.posts(id, part)
            // One not looked at is fetched when it is.
            val kept = store.get(key)?.value ?: continue
            val last = kept.lastOrNull()?.floor ?: (part * PART)
            // What comes after all that is here is all there is to ask for.
            if (some.min() <= last) refreshFloors(id, part)
            else sync.fetchShared(key, ask = { floors(id, part, last) }) { new -> update(key) { it.with(new.of(part)) } }
        }
        store.update(Keys.thread(id)) { it.withFloor(floors.max()) }
    }

    /** What the forum has of a part, [after] a floor of it; in place of those not to be seen come some of the next part's. */
    private suspend fun floors(id: Int, part: Int, after: Int = part * PART, ahead: Boolean = false): List<Post> =
        forum.get<Items<Post>>("/threads/$id/posts", "after" to after, "limit" to PART, ahead = ahead).items

    private fun List<Post>.of(part: Int) = filter { partOf(it.floor) == part }

    /** [new] is the later word on a floor that is in both, as when one's own reply came in while the rest was asked for. */
    private fun List<Post>.with(new: List<Post>) = (new + this).distinctBy { it.floor }.sortedBy { it.floor }

    /** With one more at its end, where it isn't known of yet. */
    private fun ThreadDetail.withFloor(floor: Int) =
        if (floor <= floor_count) this else copy(floor_count = floor, reply_count = reply_count + floor - floor_count)
    private val going = mutableSetOf<String>()

    /** Not while the same is on its way already. */
    private suspend fun once(what: String, work: suspend () -> Unit) {
        if (!synchronized(going) { going.add(what) }) return
        try {
            work()
        } finally {
            synchronized(going) { going.remove(what) }
        }
    }

    /**
     * Those on the screen, so that opening one takes no time: the [part] each will open at, unless one is
     * named. Not what someone signed out can't open, nor what has been quiet for a week: few open that,
     * and the forum takes going through its old threads for crawling (its docs/design.md §10.2).
     */
    fun prefetch(threads: List<Thread>, part: Int? = null) {
        for (thread in threads) if (thread.author != null && thread.last_post_at > now() - WEEK) fetch(thread, part, ahead = true)
    }

    /** One looked at before it is opened. */
    fun look(thread: Thread) = fetch(thread, 0, ahead = false)

    private fun fetch(thread: Thread, part: Int?, ahead: Boolean) = scope.launch {
        once("floors ${thread.id}") {
            try {
                val part = part ?: thread.last_read_floor?.takeIf { it in 1 until thread.floor_count }?.let { partOf(it + 1) } ?: 0
                val kept = store.get(Keys.posts(thread.id, part))
                if (kept == null || kept.at < thread.last_post_at) refreshFloors(thread.id, part, ahead)
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
        }
    }

    // ---- What people do in one. Each shows at once and is sent when it can be.

    private val Post.key get() = Keys.posts(thread_id, partOf(floor))

    private fun Store.Turn.change(post: Post, new: (Post) -> Post) =
        update(post.key) { posts -> posts.map { if (it.id == post.id) new(it) else it } }
    /** The same emoji again takes it back. */
    suspend fun react(post: Post, emoji: String) = sync.act {
        val mine = if (post.my_reaction == emoji) null else emoji
        change(post) { it.reacted(mine) }
        send(switch("/posts/${post.id}/reaction", mine != null, json("emoji" to mine)), post.key)
    }

    /** From the shade, where it isn't known whether it was liked already: never takes that back. */
    suspend fun like(threadId: Int, post: FloorRef) = sync.act {
        val key = Keys.posts(threadId, partOf(post.floor))
        update(key) { posts -> posts.map { if (it.id == post.id && it.my_reaction == null) it.reacted("heart") else it } }
        send(switch("/posts/${post.id}/reaction", true, json("emoji" to "heart")), key)
    }
    suspend fun boost(post: Post, body: String?) = sync.act {
        change(post) { it.copy(my_boost = body) }
        send(switch("/posts/${post.id}/boost", body != null, json("body" to body)), post.key)
    }

    suspend fun bookmark(threadId: Int, on: Boolean) = sync.act {
        update(Keys.thread(threadId)) { it.copy(bookmarked = on) }
        send(switch("/threads/$threadId/bookmark", on), Keys.thread(threadId))
    }

    suspend fun notifyLevel(threadId: Int, level: String) = sync.act {
        update(Keys.thread(threadId)) { it.copy(notify_level = level) }
        send(switch("/threads/$threadId/subscription", true, json("level" to level)), Keys.thread(threadId))
    }

    /**
     * Floors read, and for how long, together with what is waiting to be told of the same thread. Lists
     * take it as read that far from now on.
     */
    suspend fun read(threadId: Int, floors: List<Pair<Int, Int>>, seconds: Int) = sync.act {
        val new = floors.map { listOf(it.first, it.second) }
        update(Keys.thread(threadId)) { it.copy(read_floors = joined(it.read_floors, new)) }
        floors.maxOfOrNull { it.second }?.let { last -> update(Keys.seen, emptyMap()) { it + (threadId to maxOf(it[threadId] ?: 0, last)) } }
        val slot = "read:$threadId"
        val before = waiting.find { it.write.slot == slot }?.write?.body?.let { ApiJson.decodeFromJsonElement(ReadReport.serializer(), it) } ?: ReadReport()
        // The forum counts two minutes of one report at most, and takes so many stretches.
        val report = ReadReport(joined(before.floors, new).takeLast(100), (before.seconds + seconds).coerceAtMost(120))
        send(Write(method = "POST", path = "/threads/$threadId/read", slot = slot, body = json("floors" to report.floors, "seconds" to report.seconds)))
        onRead(threadId, floors)
    }

    /** What told of these floors has been seen with them. */
    var onRead: Store.Turn.(Int, List<Pair<Int, Int>>) -> Unit = { _, _ -> }

    /** From the shade, where there is no draft. */
    suspend fun reply(threadId: Int, body: String, replyTo: Int?) = sync.act { send(replyOf(threadId, body, replyTo, null)) }

    /** Replies not in the thread yet: on their way, or turned down. */
    fun unsent(threadId: Int): Flow<List<Waiting>> = store.waiting.map { all -> all.filter { it.write.repliesTo() == threadId } }

    /** What the forum says back to a reply is the reply as it stands there. */
    fun Store.Turn.sent(write: Write, answer: String) {
        val thread = write.repliesTo() ?: return
        // It is there all the same when that can't be read, and shows once the thread is fetched again.
        val post = try { forum.read(Post.serializer(), answer) } catch (_: Unreachable) { return }
        // One floor is not all of a part that hasn't been fetched, unless it is its first.
        update(post.key, emptyList<Post>().takeIf { post.floor % PART == 1 }) { it.with(listOf(post)) }
        update(Keys.thread(thread)) { it.withFloor(post.floor) }
    }

    suspend fun vote(threadId: Int, options: List<Int>) = poll(threadId) { forum.write("PUT", "/threads/$threadId/poll/vote", json("options" to options)) }

    suspend fun closePoll(threadId: Int) = poll(threadId) { forum.write("POST", "/threads/$threadId/poll/close") }

    private suspend fun poll(threadId: Int, tell: suspend () -> String) {
        store.take(ask = tell) { answer -> update(Keys.thread(threadId)) { it.copy(poll = ApiJson.decodeFromString<Poll?>(answer)) } }
    }

    suspend fun enterLottery(threadId: Int, enter: Boolean) = lottery(threadId) { forum.write(if (enter) "PUT" else "DELETE", "/threads/$threadId/lottery/entry") }

    suspend fun cancelLottery(threadId: Int) = lottery(threadId) { forum.write("POST", "/threads/$threadId/lottery/cancel") }

    private suspend fun lottery(threadId: Int, tell: suspend () -> String) {
        store.take(ask = tell) { answer -> update(Keys.thread(threadId)) { it.copy(lottery = ApiJson.decodeFromString<Lottery?>(answer)) } }
    }

    suspend fun accept(post: Post, on: Boolean) {
        store.take(ask = { forum.write(if (on) "PUT" else "DELETE", "/threads/${post.thread_id}/answers/${post.id}") }) { answer ->
            val new = ApiJson.decodeFromString<ThreadDetail>(answer)
            // What someone did here themselves may still be on its way there.
            update(Keys.thread(post.thread_id)) { new.copy(bookmarked = it.bookmarked, notify_level = it.notify_level, read_floors = it.read_floors) }
            change(post) { it.copy(accepted = on) }
        }
    }

    /** Under its new title and tags at once wherever it is listed. */
    suspend fun rename(id: Int, title: String, tags: List<String>) {
        store.take(ask = { forum.write("PATCH", "/threads/$id", json("title" to title, "tags" to tags)) }) { answer ->
            val new = ApiJson.decodeFromString<ThreadDetail>(answer)
            update(Keys.thread(id)) { it.copy(title = new.title, tags = new.tags) }
            relist(id) { it.copy(title = new.title, tags = new.tags) }
            update(Keys.drafts) { all -> all.map { if (it.thread?.id == id) it.copy(thread = ThreadRef(id, new.title)) else it } }
        }
    }

    /** Changes a thread wherever it is listed, or takes it off the lists. */
    private fun Store.Turn.relist(id: Int, change: (Thread) -> Thread?) {
        fun List<Thread>.changed() = mapNotNull { if (it.id == id) change(it) else it }
        updateAll(Keys.lists) { it.copy(items = it.items.changed()) }
        update(Keys.lately) { it.changed() }
    }

    /** It is out, and at the top of the lists it was written from, which stay as far as they went. */
    suspend fun published(thread: ThreadDetail) {
        for (query in listOf(ThreadQuery(), ThreadQuery(board = thread.board.slug))) if (store.get(Keys.threads(query)) != null) refresh(query, reading = Int.MAX_VALUE)
    }

    suspend fun edit(post: Post, markdown: String) {
        store.take(ask = { forum.write("PATCH", "/posts/${post.id}", json("content" to json("markdown" to markdown))) }) { answer ->
            val new = ApiJson.decodeFromString<Post>(answer)
            change(post) { new.copy(reactions = it.reactions, my_reaction = it.my_reaction, like_count = it.like_count, my_boost = it.my_boost) }
        }
    }

    /** What the forum would make of [markdown]. */
    suspend fun preview(markdown: String): String = ApiJson.decodeFromString<Rendered>(forum.write("POST", "/preview", json("markdown" to markdown))).html

    suspend fun markdownOf(post: Post): String = forum.get<Source>("/posts/${post.id}", "body" to "markdown").body

    suspend fun delete(post: Post) {
        store.take(ask = { forum.write("DELETE", if (post.floor == 1) "/threads/${post.thread_id}" else "/posts/${post.id}") }) {
            change(post) { it.copy(deleted = true, html = null) }
            if (post.floor == 1) relist(post.thread_id) { null }
        }
    }

    suspend fun report(post: Post, reason: String) {
        forum.write("POST", "/posts/${post.id}/report", json("reason" to reason))
    }

    suspend fun flagArchive(post: Post, wrong: Boolean) {
        store.take(ask = { forum.write(if (wrong) "PUT" else "DELETE", "/posts/${post.id}/archive-flag") }) { change(post) { it.copy(my_archive_flag = wrong) } }
    }
}

/** What is told of reading a thread: stretches of floors, both ends in. */
@Serializable
private data class ReadReport(val floors: List<List<Int>> = emptyList(), val seconds: Int = 0)

private val REPLY = Regex("/threads/(\\d+)/posts")

/** What a reply says. */
fun Write.markdown(): String = body?.jsonObject?.get("content")?.jsonObject?.get("markdown")?.jsonPrimitive?.content.orEmpty()

fun replyOf(threadId: Int, body: String, replyTo: Int?, anonymous: Boolean?) = Write(
    method = "POST", path = "/threads/$threadId/posts",
    body = json(*listOfNotNull("content" to json("markdown" to body), replyTo?.let { "reply_to_id" to it }, anonymous?.let { "anonymous" to it }).toTypedArray()),
)

/** The thread this is a reply in, if it is one. */
fun Write.repliesTo(): Int? = if (method == "POST") REPLY.matchEntire(path)?.groupValues?.get(1)?.toInt() else null

@Serializable
private data class Source(val body: String)

@Serializable
private data class Rendered(val html: String)

fun Post.reacted(emoji: String?): Post {
    if (emoji == my_reaction) return this
    val counts = reactions.toMutableMap()
    my_reaction?.let { old -> counts[old] = (counts[old] ?: 1) - 1 }
    emoji?.let { new -> counts[new] = (counts[new] ?: 0) + 1 }
    val delta = (if (emoji != null) 1 else 0) - (if (my_reaction != null) 1 else 0)
    return copy(reactions = counts.filterValues { it > 0 }, my_reaction = emoji, like_count = like_count + delta)
}

/** Floors read, as stretches with both ends in, with those that touch made one. */
fun joined(some: List<List<Int>>, others: List<List<Int>>): List<List<Int>> =
    merge((some + others).map { it[0] to it[1] }).map { listOf(it.first, it.second) }

/** Ranges, both ends in, with those that touch made one. */
fun merge(ranges: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val merged = mutableListOf<Pair<Int, Int>>()
    for ((from, to) in ranges.sortedBy { it.first }) {
        val last = merged.lastOrNull()
        if (last != null && from <= last.second + 1) merged[merged.size - 1] = last.first to maxOf(last.second, to)
        else merged += from to to
    }
    return merged
}

/** Whether there is something in it this person hasn't read, as the list marks it. */
fun Thread.unreadCount(seen: Map<Int, Int>): Int {
    val read = maxOf(last_read_floor ?: return 0, seen[id] ?: 0)
    return if (read == 0) 0 else (floor_count - read).coerceAtLeast(0)
}

private const val FRESH_SECONDS = 7 * 86_400

/** New, and not opened yet. */
fun Thread.isFresh(seen: Map<Int, Int>): Boolean =
    last_read_floor == 0 && id !in seen && created_at > now() - FRESH_SECONDS

fun Thread.isRead(seen: Map<Int, Int>): Boolean = last_read_floor != null && maxOf(last_read_floor, seen[id] ?: 0) >= floor_count
