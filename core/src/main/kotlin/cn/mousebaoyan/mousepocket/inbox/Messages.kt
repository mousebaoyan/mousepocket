package cn.mousebaoyan.mousepocket.inbox

import cn.mousebaoyan.mousepocket.core.ClockMessage
import cn.mousebaoyan.mousepocket.core.ClockMessages
import cn.mousebaoyan.mousepocket.core.Entry
import cn.mousebaoyan.mousepocket.core.Notification
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.inbox
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.login.Account
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

private const val KEPT = 300
/** As many as the forum takes in one go. */
private const val AT_ONCE = 100

/** 消息: what the forum and 鼠钟 have to tell someone, in one list. */
class Messages(
    private val store: Store,
    private val forum: Site,
    private val clock: Site,
    private val account: Account,
    private val sync: Sync,
    private val scope: CoroutineScope,
) {
    val entries: StateFlow<List<Entry>> by store.held(
        combine(store.watch(Keys.notifications), store.watch(Keys.messages), store.watch(Keys.plan)) { notifications, messages, plan ->
            inbox(notifications?.value.orEmpty(), messages?.value.orEmpty(), plan?.value.orEmpty().associate { it.program.id to it.program })
        }.flowOn(Dispatchers.Default),
    )

    /** How many haven't been seen, those in one line counted each. */
    val unread: StateFlow<Int> by store.held(
        combine(store.watch(Keys.notifications), store.watch(Keys.messages)) { notifications, messages ->
            notifications?.value.orEmpty().count { !it.read } + messages?.value.orEmpty().count { !it.seen }
        },
    )

    /** Told of those that weren't here before or have grown since, whoever asked for them. */
    var onNews: suspend (List<Notification>) -> Unit = {}
    var onClockNews: suspend (List<ClockMessage>) -> Unit = {}

    /** Goes on to its end even when the page that asked is left, as what is new is only new once. */
    suspend fun refreshForum() = scope.async {
        var news = emptyList<Notification>()
        store.take(ask = { forum.get<Page<Notification>>("/notifications").items }) { page ->
            val before = get(Keys.notifications)?.value
            val had = before.orEmpty().associateBy { it.id }
            // Read here and not told yet is still read, unless it has grown.
            val now = page.map { new -> new.copy(read = new.read || had[new.id]?.let { it.read && it.count == new.count } == true) }
            val ids = now.mapTo(HashSet()) { it.id }
            put(Keys.notifications, (now + before.orEmpty().filter { it.id !in ids }).sortedByDescending { it.created_at }.take(KEPT))
            // The first time everything is new to the phone, though not to its owner.
            if (before != null) news = now.filter { !it.read && (had[it.id]?.count ?: 0) < it.count }
        }
        if (news.isNotEmpty()) onNews(news)
    }.await()

    suspend fun refreshClock() = scope.async {
        var news = emptyList<ClockMessage>()
        store.take(ask = { account.onClock { clock.get<ClockMessages>("/messages").items } }) { page ->
            val before = get(Keys.messages)?.value
            val had = before.orEmpty().associateBy { it.id }
            val now = page.map { it.copy(seen = it.seen || had[it.id]?.seen == true) }
            val ids = now.mapTo(HashSet()) { it.id }
            put(Keys.messages, (now + before.orEmpty().filter { it.id !in ids }).sortedByDescending { it.id }.take(KEPT))
            if (before != null) news = now.filter { !it.seen && it.id !in had }
        }
        if (news.isNotEmpty()) onClockNews(news)
    }.await()

    suspend fun more() {
        val oldest = store.get(Keys.notifications)?.value?.lastOrNull() ?: return
        // The site's cursor is a time in microseconds and an ID; here times are to the second, so from its end.
        store.take(ask = { forum.get<Page<Notification>>("/notifications", "cursor" to "${(oldest.created_at + 1) * 1_000_000}_0").items }) { page ->
            update(Keys.notifications) { all ->
                val known = all.mapTo(HashSet()) { it.id }
                (all + page.filter { it.id !in known }).sortedByDescending { it.created_at }
            }
        }
    }

    suspend fun markRead(entry: Entry) {
        if (!entry.unread) return
        when (entry) {
            is Entry.OfThread -> sync.act {
                val ids = entry.items.filter { !it.read }.map { it.id }.toSet()
                update(Keys.notifications) { all -> all.map { if (it.id in ids) it.copy(read = true) else it } }
                for (some in ids.chunked(AT_ONCE)) send(Write(method = "POST", path = "/notifications/read", body = json("ids" to some), slot = "read $some"))
            }
            is Entry.OfClock -> sync.act {
                val id = entry.message.id
                update(Keys.messages) { all -> all.map { if (it.id == id) it.copy(seen = true) else it } }
                send(Write(toClock = true, method = "POST", path = "/messages/seen", body = json("ids" to listOf(id)), slot = "seen $id"))
            }
        }
    }

    /** Liked or answered from the shade, so seen. */
    suspend fun readThread(id: Int) {
        val mine = store.get(Keys.notifications)?.value.orEmpty().filter { it.thread?.id == id }
        if (mine.isNotEmpty()) markRead(Entry.OfThread(mine))
    }

    suspend fun seen(message: Int) {
        store.get(Keys.messages)?.value?.find { it.id == message }?.let { markRead(Entry.OfClock(it)) }
    }

    suspend fun markAllRead() = sync.act {
        update(Keys.notifications) { all -> all.map { it.copy(read = true) } }
        send(Write(method = "POST", path = "/notifications/read", body = json("all" to true), slot = "read-all"))
        val last = get(Keys.messages)?.value?.maxOfOrNull { it.id } ?: return@act
        update(Keys.messages) { all -> all.map { it.copy(seen = true) } }
        send(Write(toClock = true, method = "POST", path = "/messages/seen", body = json("up_to" to last), slot = "seen-all"))
    }

    /** Read in the thread itself: the site marks these as well. */
    fun Store.Turn.readIn(threadId: Int, floors: List<Pair<Int, Int>>) = update(Keys.notifications) { all ->
        all.map { n ->
            val floor = n.post?.floor
            val seen = floor != null && n.type in TOLD_BY_READING && n.thread?.id == threadId && floors.any { floor in it.first..it.second }
            if (seen) n.copy(read = true) else n
        }
    }

    private companion object {
        val TOLD_BY_READING = setOf("reply", "thread_reply", "mention", "watching", "following")
    }
}
