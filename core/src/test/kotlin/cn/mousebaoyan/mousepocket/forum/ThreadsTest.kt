package cn.mousebaoyan.mousepocket.forum

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.BoardRef
import cn.mousebaoyan.mousepocket.core.Frequent
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.Writer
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
    private fun post(floor: Int, body: String = "") = Post(1000 + floor, THREAD, floor, Writer(1, "阿岚"), html = "<p>$floor$body</p>", created_at = floor.toLong())
    private val detail get() = ThreadDetail(THREAD, BoardRef("qa", "保研问答", "#000"), title = "能去吗", author = Writer(1, "阿岚"), url = "/t/5", floor_count = floors, reply_count = floors - 1)
    private var closed = false
    private var listed = Page<Thread>(emptyList(), null)
    /** The forum has moved on from what the app knows of a floor. */
    private var ahead = false
    private val forum = FakeSite("讨论") { what, _ ->
        when {
            closed -> 401 to """{"error":{"code":"login_required","message":"仅成员可查看，请先登录"}}"""
            what == "GET /threads/$THREAD" -> 200 to ApiJson.encodeToString(detail)
            what == "PATCH /threads/$THREAD" -> 200 to ApiJson.encodeToString(detail.copy(title = "还能去吗"))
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
        val mine = detail.copy(read_floors = listOf(listOf(1, 9)), bookmarked = true, floor_count = 300)
        store.put(Keys.thread(THREAD), mine)
        val lists = listOf(ThreadQuery(), ThreadQuery("hot", board = "qa")).map(Keys::threads)
        for (list in lists) store.put(list, ThreadList(listOf(Thread(THREAD, mine.board, title = mine.title), Thread(6, mine.board, title = "另一个")), null))
        threads.rename(THREAD, "还能去吗", emptyList())
        assertEquals(mine.copy(title = "还能去吗"), store.get(Keys.thread(THREAD))!!.value)
        for (list in lists) assertEquals(listOf("还能去吗", "另一个"), store.get(list)!!.value.items.map { it.title })
        threads.delete(post(1))
        for (list in lists) assertEquals(listOf("另一个"), store.get(list)!!.value.items.map { it.title })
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
    fun `one's own reply isn't taken for all of a part that wasn't fetched`() = test {
        threads.open(THREAD)
        threads.reply(THREAD, "同问", null)
        stay.quiet()
        assertNull(kept(2))
        assertEquals(251, store.get(Keys.thread(THREAD))!!.value.floor_count)
        threads.refreshFloors(THREAD, 2)
        threads.reply(THREAD, "谢谢", null)
        stay.quiet()
        assertEquals((201..252).toList(), kept(2))
    }

    private val thread = Thread(THREAD, BoardRef("qa", "保研问答", "#000"), title = "能去吗", author = Writer(1, "阿岚"), floor_count = floors, last_post_at = now())

    @Test
    fun `a reply is sent also when what comes back to it can't be read`() = test {
        ahead = true
        threads.reply(THREAD, "我也想问", null)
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
}
