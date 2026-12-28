package cn.mousebaoyan.mousepocket.forum

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.BoardRef
import cn.mousebaoyan.mousepocket.core.Boost
import cn.mousebaoyan.mousepocket.core.Frequent
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Suggestion
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.nobody
import cn.mousebaoyan.mousepocket.core.ref
import cn.mousebaoyan.mousepocket.data.FREQUENT
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.ThreadList
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.data.quiet
import cn.mousebaoyan.mousepocket.data.switch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val THREAD = 5

class ThreadsTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = Store(MemoryDb(), always)

    /** How many floors the forum has, of which this one can't be seen. */
    private var floors = 250
    private var hidden = 60
    /** Happens as floors are asked for the next time, before they are given. */
    private var meanwhile: (() -> Unit)? = null
    private var writer = Writer(1, "阿岚")
    private fun post(floor: Int, body: String = "") = Post(1000 + floor, THREAD, floor, writer, html = "<p>$floor$body</p>", created_at = floor.toLong())
    private val detail get() = ThreadDetail(THREAD, BoardRef("qa", "保研问答", "#000"), title = "能去吗", author = Writer(1, "阿岚"), url = "/t/5", floor_count = floors, reply_count = floors - 1)
    private var changed: (String) -> ThreadDetail = { if ("hidden" in it) detail.copy(status = "hidden") else detail.copy(title = "还能去吗") }
    private var closed = false
    private var listed = Page<Thread>(emptyList(), null)
    /** The forum has moved on from what the app knows of a floor. */
    private var ahead = false
    private val forum = FakeSite("讨论") { what, body ->
        when {
            closed -> 401 to """{"error":{"code":"login_required","message":"仅成员可查看，请先登录"}}"""
            what == "GET /threads/$THREAD" -> 200 to ApiJson.encodeToString(detail)
            what == "PATCH /threads/$THREAD" -> 200 to ApiJson.encodeToString(changed(body))
            what == "POST /threads/$THREAD/merge" -> 200 to """{"thread_id":6,"floor":4}"""
            what.startsWith("GET /threads?") -> 200 to ApiJson.encodeToString(listed)
            what == "GET /threads/frequent" -> 200 to ApiJson.encodeToString(Page(listOf(Frequent(Thread(THREAD, detail.board, title = detail.title), 4, "先看名额")), null))
            what.startsWith("GET /threads/$THREAD/posts") -> {
                meanwhile?.also { meanwhile = null }?.invoke()
                val (after, limit) = Regex("after=(\\d+)&limit=(\\d+)").find(what)!!.destructured
                200 to ApiJson.encodeToString(Items((after.toInt() + 1..floors).filter { it != hidden }.take(limit.toInt()).map(::post)))
            }
            what == "POST /threads/$THREAD/posts" -> 201 to if (ahead) """{"id":"new"}""" else ApiJson.encodeToString(post(++floors, "我"))
            else -> 204 to ""
        }
    }
    private val stay = Stay(always)
    private val sync = Sync(store, forum.site, forum.site, stay, onClock = { it() }, later = {})
    private val threads = Threads(store, forum.site, sync, stay)
    private suspend fun kept(part: Int) = store.get(Keys.posts(THREAD, part))?.value?.map { it.floor }
    private val asked get() = forum.heard.filter { "/posts" in it }.map { it.substringAfter("/posts") }

    init {
        sync.onSent = { write, answer, _ -> with(threads) { sent(write, answer) } }
    }

    @After
    fun close() = forum.close()

    private fun test(work: suspend () -> Unit) = runBlocking {
        store.put(Keys.me, Me(1, "阿岚"))
        work()
    }

    @Test
    fun `of a long thread only the parts looked at are asked for`() = test {
        threads.open(THREAD)
        assertEquals(listOf("?after=0&limit=100"), asked)
        // One can't be seen, and the one from the next part that came in its place isn't kept here.
        assertEquals((1..100) - hidden, kept(0))
        threads.refreshFloors(THREAD, 2)
        assertEquals((201..250).toList(), kept(2))
        assertNull(kept(1))
    }

    @Test
    fun `lists narrowed to other tags are kept apart`() {
        val narrowed = listOf(emptyList(), listOf("夏令营"), listOf("夏令营", "导师"), listOf("夏令营+导师")).map { ThreadQuery(tags = it) }
        assertEquals(narrowed.size, narrowed.map { Keys.threads(it).name }.toSet().size)
        assertEquals(narrowed.size, narrowed.map { Keys.narrowings(it).name }.toSet().size)
    }

    @Test
    fun `a new title is there wherever the thread is listed and changes nothing else of it, and deleted it is off the lists`() = test {
        val mine = detail.copy(read_floors = listOf(listOf(1, 9)), floor_count = 300, reply_count = 299)
        store.put(Keys.thread(THREAD), mine)
        val lists = listOf(ThreadQuery(), ThreadQuery("hot", board = "qa")).map(Keys::threads)
        for (list in lists) store.put(list, ThreadList(listOf(Thread(THREAD, mine.board, title = mine.title), Thread(6, mine.board, title = "另一个")), null))
        threads.change(THREAD, "title" to "还能去吗", "tags" to emptyList<String>())
        assertEquals(mine.copy(title = "还能去吗"), store.get(Keys.thread(THREAD))!!.value)
        for (list in lists) assertEquals(listOf("还能去吗", "另一个"), store.get(list)!!.value.items.map { it.title })
        threads.delete(post(1))
        for (list in lists) assertEquals(listOf("另一个"), store.get(list)!!.value.items.map { it.title })
    }

    @Test
    fun `moved, a thread is off the lists it has no place in any more, and those it leads are fetched anew`() = test {
        val chat = BoardRef("chat", "日常闲聊", "#111")
        val (all, board, tag, both) = listOf(ThreadQuery(), ThreadQuery(board = "qa"), ThreadQuery(tags = listOf("夏令营")), ThreadQuery("hot", "qa", listOf("导师")))
        val was = Thread(THREAD, detail.board, title = detail.title, tags = listOf("夏令营", "导师"))
        for (query in listOf(all, board, tag, both)) store.put(Keys.threads(query), ThreadList(listOf(was, Thread(6, detail.board, title = "另一个")), null, query))
        store.put(Keys.thread(THREAD), detail)
        suspend fun shown(query: ThreadQuery) = store.get(Keys.threads(query))!!.value.items.map { it.id }
        changed = { detail.copy(tags = listOf("导师")) }
        threads.change(THREAD, "tags" to listOf("导师"))
        assertEquals(listOf(listOf(THREAD, 6), listOf(THREAD, 6), listOf(6), listOf(THREAD, 6)), listOf(all, board, tag, both).map { shown(it) })
        assertEquals(emptyList<String>(), forum.heard.filter { "/threads?" in it })
        changed = { detail.copy(board = chat) }
        listed = Page(listOf(Thread(7, chat, title = "新的")), null)
        threads.change(THREAD, "board" to "chat")
        assertEquals(listOf(listOf(6), listOf(6)), listOf(board, both).map { shown(it) })
        stay.quiet()
        // The board it went to was never looked at.
        assertEquals(1, forum.heard.count { "/threads?" in it })
        assertEquals(listOf(7), shown(all))
    }

    @Test
    fun `what the forum says of a thread as it is changed is the latest, but for what it wasn't told of yet`() = test {
        store.put(Keys.thread(THREAD), detail.copy(read_floors = listOf(listOf(1, 2)), notify_level = "normal"))
        changed = { detail.copy(read_floors = listOf(listOf(2, 10)), bookmarked = true, notify_level = "watching") }
        threads.change(THREAD, "locked" to true)
        store.get(Keys.thread(THREAD))!!.value.run { assertEquals(Triple(listOf(listOf(1, 10)), true, "watching"), Triple(read_floors, bookmarked, notify_level)) }
        store.turn { send(switch("/threads/$THREAD/bookmark", false), Keys.thread(THREAD)); update(Keys.thread(THREAD)) { it.copy(bookmarked = false) } }
        threads.change(THREAD, "locked" to true)
        assertEquals(false, store.get(Keys.thread(THREAD))!!.value.bookmarked)
    }

    @Test
    fun `merged into another, nothing is kept of either under its old numbers`() = test {
        threads.open(THREAD)
        threads.refreshFloors(THREAD, 1)
        // Of the other only what comes after what was read elsewhere is here.
        store.put(Keys.posts(6, 1), listOf(post(101)))
        store.put(Keys.threads(ThreadQuery()), ThreadList(listOf(Thread(THREAD, detail.board, title = detail.title)), null))
        assertEquals(MergedInto(6, 4), threads.merge(THREAD, 6, "能去吗", "qa", emptyList(), "discussion"))
        assertEquals(emptyList<Thread>(), store.get(Keys.threads(ThreadQuery()))!!.value.items)
        assertEquals(listOf(null, null, null, null), listOf(Keys.thread(THREAD), Keys.posts(THREAD, 0), Keys.posts(THREAD, 1), Keys.posts(6, 1)).map { store.get(it) })
    }

    @Test
    fun `someone's remark is gone also where an admin sees who that was`() = test {
        val (one, other) = listOf(3, 4).map { Boost(it, nobody(it), "同意") }
        store.put(Keys.posts(THREAD), listOf(post(1).copy(boosts = listOf(one, other), boost_count = 2)))
        threads.removeBoost(THREAD, post(1).ref, one.id)
        assertEquals(listOf(other) to 1, store.get(Keys.posts(THREAD))!!.value.single().run { boosts to boost_count })
    }

    @Test
    fun `under a new first page stay the ones after it, without those gone since`() = test {
        fun some(ids: IntRange, pinned: Int = 0) = ids.map { Thread(it, detail.board, title = "$it", pinned = pinned, last_post_at = 1000L - it) }
        suspend fun shown() = store.get(Keys.threads(ThreadQuery()))!!.value.items.map { it.id }
        store.put(Keys.threads(ThreadQuery()), ThreadList(some(1..1, pinned = 1) + some(10..20), "next"))
        // The eleventh was taken away, and the ninth is new.
        listed = Page(some(1..1, pinned = 1) + some(9..10) + some(12..13), "second")
        threads.refresh(ThreadQuery(), reading = Int.MAX_VALUE)
        assertEquals(listOf(1, 9, 10) + (12..20), shown())
        // Nothing in common but what is always at the top: there may be others between them.
        listed = Page(some(1..1, pinned = 1) + some(2..5), "second")
        threads.refresh(ThreadQuery(), reading = Int.MAX_VALUE)
        assertEquals(listOf(1) + (2..5), shown())
        // All there are.
        store.put(Keys.threads(ThreadQuery()), ThreadList(some(2..8), null))
        listed = Page(some(2..6), null)
        threads.refresh(ThreadQuery(), reading = Int.MAX_VALUE)
        assertEquals((2..6).toList(), shown())
    }

    @Test
    fun `the questions asked again and again are a list like any other, which says how many asked`() = test {
        val query = ThreadQuery(FREQUENT)
        threads.refresh(query)
        assertEquals(listOf("4 人问过，先看名额"), store.get(Keys.threads(query))!!.value.items.map { it.line?.text })
    }

    @Test
    fun `what the forum gives this person no more isn't kept either`() = test {
        threads.open(THREAD)
        threads.refreshFloors(THREAD, 2)
        closed = true
        for (ask in listOf<suspend () -> Unit>({ threads.open(THREAD) }, { threads.refreshFloors(THREAD, 2) })) {
            assertEquals(401, (runCatching { ask() }.exceptionOrNull() as ApiException).status)
        }
        assertNull(store.get(Keys.thread(THREAD)))
        assertEquals(listOf(null, null), listOf(kept(0), kept(2)))
    }

    @Test
    fun `what is written while it is open is asked for by itself`() = test {
        threads.open(THREAD)
        threads.refreshFloors(THREAD, 2)
        forum.heard.clear()
        floors = 252
        threads.refreshThese(THREAD, setOf(251, 252))
        assertEquals(listOf("?after=250&limit=100"), asked)
        assertEquals((201..252).toList(), kept(2))
        assertEquals(252 to 251, store.get(Keys.thread(THREAD))!!.value.let { it.floor_count to it.reply_count })
        // One that was changed comes with its part, and a part nobody looked at waits until someone does.
        threads.refreshThese(THREAD, setOf(3, 150))
        assertEquals(listOf("?after=250&limit=100", "?after=0&limit=100"), asked)
        assertNull(kept(1))
    }

    @Test
    fun `the last of a part can be one that isn't to be seen, with more after it`() = test {
        floors = 99
        threads.open(THREAD)
        hidden = 100
        floors = 101
        threads.refreshFloors(THREAD, 0)
        assertEquals((1..99).toList(), kept(0))
        assertEquals(101, store.get(Keys.thread(THREAD))!!.value.floor_count)
    }

    @Test
    fun `one's own reply can come in while another's is asked for`() = test {
        threads.open(THREAD)
        threads.refreshFloors(THREAD, 2)
        floors = 252
        meanwhile = { runBlocking { store.turn { with(threads) { sent(replyOf(THREAD, "同问", null, null), ApiJson.encodeToString(post(252, "我"))) } } } }
        threads.refreshThese(THREAD, setOf(251))
        assertEquals((201..252).toList(), kept(2))
    }

    @Test
    fun `the first anonymous reply brings the number one has there, which one under one's name doesn't change`() = test {
        store.put(Keys.thread(THREAD), detail)
        for (who in listOf(nobody(3), Writer(1, "阿岚"))) {
            writer = who
            threads.reply(THREAD, "我也想问", null, who.anonymous)
            stay.quiet()
            assertEquals(3, store.get(Keys.thread(THREAD))!!.value.my_alias)
        }
    }

    @Test
    fun `one's own reply isn't taken for all of a part that wasn't fetched`() = test {
        threads.open(THREAD)
        threads.reply(THREAD, "同问", null, null)
        stay.quiet()
        assertNull(kept(2))
        assertEquals(251, store.get(Keys.thread(THREAD))!!.value.floor_count)
        threads.refreshFloors(THREAD, 2)
        threads.reply(THREAD, "谢谢", null, null)
        stay.quiet()
        assertEquals((201..252).toList(), kept(2))
    }

    private val thread = Thread(THREAD, BoardRef("qa", "保研问答", "#000"), title = "能去吗", author = Writer(1, "阿岚"), floor_count = floors, last_post_at = now())

    @Test
    fun `a reply is sent also when what comes back to it can't be read`() = test {
        ahead = true
        threads.reply(THREAD, "我也想问", null, null)
        assertTrue(sync.flush())
        assertEquals(emptyList<Any>(), store.waiting.value)
        assertEquals(1, forum.heard.count { it.startsWith("POST") })
    }

    @Test
    fun `ahead of being opened comes the part it will open at`() = test {
        threads.prefetch(listOf(thread.copy(last_read_floor = 130)))
        stay.quiet()
        assertEquals((101..200).toList(), kept(1))
        // Read to its end or never opened, it opens at the top.
        threads.prefetch(listOf(thread.copy(last_read_floor = 250)))
        stay.quiet()
        assertEquals((1..100) - hidden, kept(0))
    }

    @Test
    fun `what someone signed out can't open, and what has been quiet for a week, isn't fetched ahead`() = test {
        val quiet = thread.copy(last_post_at = now() - 8 * 86_400)
        threads.prefetch(listOf(thread.copy(author = null), quiet))
        stay.quiet()
        assertEquals(emptyList<String>(), asked)
        threads.look(quiet)
        stay.quiet()
        assertEquals(1, asked.size)
    }

    @Test
    fun `hidden, a thread is off the lists, and it and its first floor say so`() = test {
        threads.open(THREAD)
        val list = Keys.threads(ThreadQuery())
        store.put(list, ThreadList(listOf(Thread(THREAD, detail.board, title = detail.title)), null))
        threads.show(THREAD, post(1).ref, false, "重复了")
        assertEquals(emptyList<Thread>(), store.get(list)!!.value.items)
        assertEquals("hidden", store.get(Keys.thread(THREAD))!!.value.status)
        assertEquals(listOf("hidden", "visible"), store.get(Keys.posts(THREAD))!!.value.take(2).map { it.status })
    }

    @Test
    fun `what was suggested is done at once, or only gone`() = test {
        val (one, other) = listOf("换个标题", "再换一个").mapIndexed { i, title -> Suggestion(i + 1, Writer(2, "小满"), title = title, created_at = 0) }
        store.put(Keys.thread(THREAD), detail.copy(tags = listOf("夏令营"), suggestions = listOf(one, other)))
        threads.decide(THREAD, one, false)
        assertEquals(detail.title to listOf(other), store.get(Keys.thread(THREAD))!!.value.run { title to suggestions })
        threads.decide(THREAD, other, true)
        val now = store.get(Keys.thread(THREAD))!!.value
        assertEquals("再换一个" to listOf("夏令营"), now.title to now.tags)
    }

    @Test
    fun `how a reply goes out is asked where it isn't known, and not guessed`() = test {
        assertNull(threads.anonymityIn(THREAD))
        store.put(Keys.thread(THREAD), detail.copy(my_anonymity = "optional"))
        closed = true
        assertEquals("optional", threads.anonymityIn(THREAD))
        assertNull(threads.anonymityIn(6))
    }
}
