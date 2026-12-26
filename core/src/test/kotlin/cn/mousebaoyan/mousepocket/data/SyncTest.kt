package cn.mousebaoyan.mousepocket.data

import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val STARRED = key<Set<Int>>("starred")

class SyncTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db = MemoryDb()
    private val store = Store(db, always)
    private val stay = Stay(always)

    /** What the forum answers to a request: by default that all is well. */
    private var says: (String) -> Pair<Int, String>? = { 200 to "{}" }
    private var clockSays: () -> Pair<Int, String>? = { 200 to "{}" }
    private val forum = FakeSite("讨论") { what, _ -> says(what) }
    private val clock = FakeSite("院校") { _, _ -> clockSays() }
    private val sync = Sync(store, forum.site, clock.site, stay, onClock = { it() }, later = {})

    @After
    fun stop() {
        forum.close()
        clock.close()
    }

    private fun test(work: suspend () -> Unit) = runBlocking {
        store.put(Keys.me, Me(1, "阿岚"))
        withTimeout(10_000) { work() }
    }

    /** Stars it here, and has the forum hear of it. */
    private suspend fun star(id: Int, on: Boolean) = store.turn {
        update(STARRED, emptySet()) { if (on) it + id else it - id }
        send(switch("/threads/$id/bookmark", on), STARRED)
    }

    private suspend fun reply(thread: Int, words: String) = store.turn { send(Write(method = "POST", path = "/threads/$thread/posts", body = json("content" to words))) }

    @Test
    fun `what was done without a network goes out in order, each once`() = test {
        says = { null }
        reply(1, "a")
        reply(1, "b")
        assertFalse(sync.flush())
        forum.heard.clear()
        forum.keys.clear()
        says = { 201 to "{}" }
        assertTrue(sync.flush())
        assertEquals(listOf("POST /threads/1/posts", "POST /threads/1/posts"), forum.heard)
        assertEquals(2, forum.keys.toSet().size)
        assertTrue(store.waiting.value.isEmpty())
    }

    @Test
    fun `starred and taken back is only taken back`() = test {
        star(1, true)
        star(1, false)
        sync.flush()
        assertEquals(listOf("DELETE /threads/1/bookmark"), forum.heard)
    }

    @Test
    fun `what the site stumbles over holds up only its own line`() = test {
        says = { if ("/threads/1/" in it) refused(500, "internal") else 201 to "{}" }
        reply(1, "a")
        reply(1, "b")
        reply(2, "c")
        assertFalse(sync.flush())
        assertEquals(listOf("POST /threads/1/posts", "POST /threads/2/posts"), forum.heard)
        assertEquals(2, store.waiting.value.size)
    }

    @Test
    fun `told to wait, it asks no more until then, and goes on by itself`() = test {
        clockSays = { refused(429, "rate_limited") }
        store.turn { for (id in 1..3) send(switch("/programs/$id/application", true, toClock = true)) }
        repeat(3) { assertFalse(sync.flush()) }
        assertEquals(listOf("PUT /programs/1/application"), clock.heard)
        clockSays = { 204 to "" }
        store.waiting.first { it.isEmpty() }
        assertEquals(4, clock.heard.size)
    }

    @Test
    fun `too much of one kind in the forum leaves room for the others`() = test {
        says = { if (it.endsWith("/posts")) refused(429, "rate_limited") else 200 to "{}" }
        reply(1, "a")
        star(2, true)
        repeat(2) { assertFalse(sync.flush()) }
        assertEquals(listOf("POST /threads/1/posts", "PUT /threads/2/bookmark"), forum.heard)
    }

    @Test
    fun `something of any length is kept and read again`() = test {
        val long = "长".repeat(3_000_000)
        store.put(key<String>("draft:1"), long)
        store.turn { send(Write(method = "PUT", path = "/me/drafts/1", body = json("body" to long), slot = "draft")) }
        val again = Store(db, always)
        assertEquals(long, again.get(key<String>("draft:1"))?.value)
        assertEquals(json("body" to long), again.waiting.value.single().write.body)
        assertEquals(2, again.written().size)
    }

    @Test
    fun `one site out of reach doesn't hold up the other`() = test {
        says = { null }
        reply(1, "a")
        store.turn { send(switch("/programs/1/subscription", true, toClock = true)) }
        assertFalse(sync.flush())
        assertEquals(listOf("PUT /programs/1/subscription"), clock.heard)
    }

    @Test
    fun `turned down, something written waits with the reason, and a switch is let go`() = test {
        says = { refused(403, "muted") }
        reply(1, "a")
        star(2, true)
        assertTrue(sync.flush())
        assertEquals("不行：muted", store.waiting.value.single().error)
        sync.flush()
        assertEquals(2, forum.heard.size)
    }

    @Test
    fun `an answer that doesn't know of what waits isn't taken`() = test {
        store.put(STARRED, setOf(1))
        says = { if ("bookmark" in it) refused(500, "internal") else 200 to "{}" }
        star(2, true)
        val failure = runCatching { sync.fetch(false, STARRED, ask = { setOf(1) }) { put(STARRED, it) } }.exceptionOrNull()
        assertTrue(failure is Unreachable)
        assertEquals(setOf(1, 2), store.get(STARRED)?.value)
        says = { 200 to "{}" }
        sync.fetch(false, STARRED, ask = { setOf(1, 2, 3) }) { put(STARRED, it) }
        assertEquals(setOf(1, 2, 3), store.get(STARRED)?.value)
    }

    @Test
    fun `an answer is asked for again when there was a change meanwhile`() = test {
        store.put(STARRED, setOf(1))
        var asked = 0
        sync.fetch(false, STARRED, ask = {
            if (asked++ == 0) star(2, true)
            if (asked == 1) setOf(1) else setOf(1, 2)
        }) { put(STARRED, it) }
        assertEquals(2, asked)
        assertEquals(setOf(1, 2), store.get(STARRED)?.value)
    }

    @Test
    fun `written days ago, its author decides`() = test {
        reply(1, "a")
        db.run("UPDATE outbox SET at = ?", now() - 6 * 86_400L - 1)
        val old = Store(db, always)
        Sync(old, forum.site, clock.site, stay, onClock = { it() }, later = {}).flush()
        assertTrue(forum.heard.isEmpty())
        assertTrue(old.waiting.value.single().error != null)
    }

    @Test
    fun `nothing of someone who left goes out, even what was being got ready`() = test {
        val begun = CompletableDeferred<Unit>()
        val ready = CompletableDeferred<Unit>()
        sync.onSend = { write ->
            begun.complete(Unit)
            ready.await()
            write
        }
        reply(1, "a")
        stay.launch { sync.flush() }
        begun.await()
        stay.end { store.turn { forgetMine() } }
        ready.complete(Unit)
        store.put(Keys.me, Me(2, "小满"))
        sync.flush()
        assertTrue(forum.heard.isEmpty())
        assertTrue(store.waiting.value.isEmpty())
    }

    @Test
    fun `an answer to someone who left is nobody's`() = test {
        store.take(ask = {
            store.turn { forgetMine() }
            setOf(1)
        }) { put(STARRED, it) }
        assertEquals(null, store.get(STARRED))
    }
}
