package cn.mousebaoyan.mousepocket.forum

import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.BoardRef
import cn.mousebaoyan.mousepocket.core.Draft
import cn.mousebaoyan.mousepocket.core.DraftBrief
import cn.mousebaoyan.mousepocket.core.HERE
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.ThreadRef
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.core.toSave
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.SURE
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.quiet
import cn.mousebaoyan.mousepocket.data.refused
import cn.mousebaoyan.mousepocket.data.switch
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val QA = BoardRef("qa", "保研问答", "#000")

class DraftsTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = Store(MemoryDb(), always)

    /** The drafts the forum has, by its names for them. */
    private val there = ConcurrentHashMap<String, Draft>()

    /** Said instead of what the forum would, with null for an answer that gets lost. */
    private var instead: (String) -> Pair<Boolean, Pair<Int, String>?> = { false to null }
    private val forum = FakeSite("讨论") { what, body ->
        val (other, answer) = instead(what)
        val name = what.substringAfter("/me/drafts/", "")
        when {
            other -> answer
            what.startsWith("PUT /me/drafts/") -> 204 to "".also { there[name] = ApiJson.decodeFromString<Draft>(body).copy(thread_id = name.toIntOrNull(), updated_at = 9) }
            what.startsWith("GET /me/drafts/") -> there[name]?.let { 200 to ApiJson.encodeToString(it) } ?: refused(404, "draft_not_found")
            what.startsWith("DELETE /me/drafts/") -> if (there.remove(name) != null) 204 to "" else refused(404, "draft_not_found")
            what == "GET /me/drafts" -> 200 to ApiJson.encodeToString(Items(there.values.map { DraftBrief(it.thread_id?.let { id -> ThreadRef(id, "") }, it.title, it.body, it.updated_at) }))
            what == "POST /threads" -> 201 to ApiJson.encodeToString(ThreadDetail(7, QA, title = "能去吗", author = Writer(1, "阿岚"), url = "/t/7")).also { there.remove("new") }
            // It ends the draft there.
            what.startsWith("POST /threads/") -> 204 to "".also { there.remove(what.split("/")[2]) }
            else -> 204 to ""
        }
    }
    private val stay = Stay(always)
    private val sync = Sync(store, forum.site, forum.site, stay, onClock = { it() }, later = {})
    private var drafts = Drafts(store, forum.site, sync)

    init {
        sync.onSend = { write -> write.also { drafts.ready(it) } }
        sync.onSent = { write, _, latest -> with(drafts) { sent(write, latest) } }
    }

    @After
    fun stop() = forum.close()

    private fun test(work: suspend () -> Unit) = runBlocking {
        store.put(Keys.me, Me(1, "阿岚"))
        withTimeout(10_000) { work() }
    }

    private val thread: suspend () -> JsonObject = { json("title" to "能去吗") }

    /** Written here with a network, so that both have it. */
    private suspend fun both(threadId: Int?, draft: Draft) {
        drafts.keep(threadId, draft)
        stay.quiet()
    }

    private suspend fun offline(work: suspend () -> Unit) {
        instead = { true to null }
        work()
        stay.quiet()
        instead = { false to null }
    }

    private fun elsewhere(name: String, change: Draft.() -> Draft) {
        there[name] = there.getValue(name).change()
    }

    @Test
    fun `gone on with on another device, that is what is here as well`() = test {
        both(5, Draft(5, body = "a"))
        elsewhere("5") { copy(body = "ab", author_anonymous = true) }
        drafts.look(5)
        assertEquals("ab" to true, drafts.here(5)?.let { it.body to it.author_anonymous })
        there.clear()
        drafts.look(5)
        assertNull(drafts.here(5))
    }

    @Test
    fun `gone on with on both, the words of both are there on both`() = test {
        both(5, Draft(5, body = "a"))
        elsewhere("5") { copy(body = "a from the computer", author_anonymous = true) }
        offline { drafts.keep(5, Draft(5, body = "a from the phone")) }
        // The first the phone does with a network again, here with the app opened anew.
        drafts = Drafts(store, forum.site, sync)
        sync.resume()
        stay.quiet()
        for (draft in listOf(drafts.here(5), there["5"])) assertEquals("a from the computer\n\na from the phone" to true, draft?.let { it.body to it.author_anonymous })
    }

    @Test
    fun `changed in one way here and in another there, it is changed in both`() = test {
        both(5, Draft(5, body = "rk3，有国奖"))
        elsewhere("5") { copy(author_anonymous = true) }
        offline { drafts.keep(5, Draft(5, body = "rk3/60，有国奖")) }
        drafts.look(5)
        assertEquals("rk3/60，有国奖" to true, drafts.here(5)?.let { it.body to it.author_anonymous })
    }

    @Test
    fun `thrown away there, what was typed here since stays`() = test {
        both(5, Draft(5, body = "a"))
        there.clear()
        offline { drafts.keep(5, Draft(5, body = "ab")) }
        drafts.look(5)
        stay.quiet()
        for (draft in listOf(drafts.here(5), there["5"])) assertEquals("ab", draft?.body)
    }

    @Test
    fun `sent or thrown away here, what another device wrote since stays`() = test {
        for (end in listOf<suspend () -> Unit>({ drafts.reply(5, "abc", null, null) }, { drafts.drop(5) })) {
            both(5, Draft(5, body = "abc"))
            elsewhere("5") { copy(body = "from the computer") }
            offline { end() }
            drafts = Drafts(store, forum.site, sync)
            sync.resume()
            stay.quiet()
            for (draft in listOf(drafts.here(5), there["5"])) assertEquals("from the computer", draft?.body)
        }
        assertEquals(1, forum.heard.count { it == "POST /threads/5/posts" } - 1)
    }

    @Test
    fun `written here before it was known that there is one, neither is lost`() = test {
        there["5"] = Draft(5, body = "from the computer", updated_at = 1)
        both(5, Draft(5, body = "from the phone"))
        assertEquals("from the computer\n\nfrom the phone", there["5"]?.body)
    }

    @Test
    fun `while it is typed the forum isn't asked each time`() = test {
        for (words in listOf("a", "ab", "abc")) both(5, Draft(5, body = words))
        assertEquals("abc", there["5"]?.body)
        assertEquals(1, forum.heard.count { it == "GET /me/drafts/5" })
    }

    @Test
    fun `replaced while it was being sent, it isn't taken for another device's`() = test {
        both(5, Draft(5, body = "a"))
        // Typed on just as the forum hears of what was there before.
        val kept = mutableListOf<String?>()
        instead = { what ->
            if (what.startsWith("PUT")) {
                kept += store.peek(Keys.draft(5))?.value?.body
                if (kept.size == 1) runBlocking { store.turn { put(Keys.draft(5), Draft(5, body = "abc")); send(switch("/me/drafts/5", true, Draft(5, body = "abc").toSave())) } }
            }
            false to null
        }
        both(5, Draft(5, body = "ab"))
        assertEquals(listOf("ab", "abc"), kept)
        drafts.look(5)
        assertEquals("abc", drafts.here(5)?.body)
        assertEquals("abc", there["5"]?.body)
    }

    @Test
    fun `what the forum wouldn't take stays here`() = test {
        both(5, Draft(5, body = "old"))
        instead = { it.startsWith("PUT") to refused(400, "invalid_request") }
        both(5, Draft(5, body = "too long"))
        drafts.look(5)
        assertEquals("too long", drafts.here(5)?.body)
        there["6"] = Draft(6, body = "[@小满](/u/7) from the computer\n\n![](/uploads/1.we", updated_at = 1)
        there.remove("5")
        drafts.refresh()
        assertEquals(listOf(5 to "too long", 6 to "@小满 from the computer [图片]"), store.get(Keys.drafts)?.value?.map { it.thread?.id to it.excerpt })
    }

    @Test
    fun `sent without an answer that said so, it isn't taken for another device's`() = test {
        both(5, Draft(5, body = "abc"))
        instead = { what -> what.startsWith("PUT") to null.also { if (what.startsWith("PUT")) there["5"] = Draft(5, body = "abcd", updated_at = 9) } }
        both(5, Draft(5, body = "abcd"))
        // The next doesn't get there, which looks the same from here.
        instead = { it.startsWith("PUT") to null }
        both(5, Draft(5, body = "abXd"))
        assertEquals("abXd", drafts.here(5)?.body)
        instead = { false to null }
        drafts = Drafts(store, forum.site, sync)
        both(5, Draft(5, body = "abXde"))
        for (draft in listOf(drafts.here(5), there["5"])) assertEquals("abXde", draft?.body)
    }

    @Test
    fun `thrown away while the forum is being asked, it stays so`() = test {
        both(5, Draft(5, body = "abc"))
        val (ending, asked) = CountDownLatch(1) to CountDownLatch(1)
        instead = { what ->
            if (what.startsWith("DELETE")) {
                ending.countDown()
                asked.await(5, TimeUnit.SECONDS)
            }
            // Said before the end came, and heard after that.
            if (what.startsWith("GET") && asked.count > 0) {
                asked.countDown()
                for (i in 1..500) if (store.peek(Keys.heard(5)) != null) Thread.sleep(5)
                true to (200 to ApiJson.encodeToString(Draft(5, body = "abc", updated_at = 9)))
            } else false to null
        }
        drafts.drop(5)
        withContext(Dispatchers.IO) { ending.await(5, TimeUnit.SECONDS) }
        drafts.look(5)
        assertNull(drafts.here(5))
        assertNull(there["5"])
    }

    @Test
    fun `with its pictures there a draft is the same everywhere, and without one it is this one`() = test {
        val body = "看图\n\n![](${HERE}1)"
        for ((left, right) in listOf("${HERE}1" to "/uploads/1.webp", "\\n\\n![](${HERE}1)" to "")) {
            sync.onSend = { write -> write.copy(body = write.body?.let { ApiJson.parseToJsonElement(it.toString().replace(left, right)) }) }
            both(5, Draft(5, body = body))
            drafts.look(5)
            assertEquals(if (right.isEmpty()) body else "看图\n\n![](/uploads/1.webp)", drafts.here(5)?.body)
        }
        assertEquals("看图", there["5"]?.body)
    }

    @Test
    fun `a page that has it open keeps what is on it first, and hears what came of it`() = test {
        both(5, Draft(5, body = "a"))
        elsewhere("5") { copy(body = "ab") }
        val heard = mutableListOf<String?>()
        drafts.onLook = { drafts.keep(5, Draft(5, body = "ac")) }
        drafts.onNews = { _, became -> heard += became?.body }
        drafts.look(5)
        assertEquals(listOf<String?>("ab\n\nac"), heard)
    }

    @Test
    fun `what was written in a thread goes on where it was merged into`() = test {
        there["6"] = Draft(6, body = "from the computer", updated_at = 1)
        offline {
            drafts.keep(5, Draft(5, body = "from the phone"))
            store.turn { send(replyOf(5, "a reply", null, null)) }
        }
        drafts.move(5, 6)
        assertEquals(6 to "from the computer\n\nfrom the phone", drafts.here(6)?.let { it.thread_id to it.body })
        assertNull(drafts.here(5))
        stay.quiet()
        assertTrue("POST /threads/6/posts" in forum.heard)
        assertEquals("from the computer\n\nfrom the phone", there["6"]?.body)
    }

    @Test
    fun `what is typed until the thread is left goes along`() = test {
        offline { drafts.keep(5, Draft(5, body = "ab")) }
        var typed = false
        drafts.onLook = {
            if (it == 5 && !typed) drafts.keep(5, Draft(5, body = "abc"))
            typed = typed || it == 5
        }
        drafts.move(5, 6)
        assertEquals("abc", drafts.here(6)?.body)
        assertNull(drafts.here(5))
        // Also while the other is being asked for.
        drafts.onLook = { if (it == 7) drafts.keep(6, Draft(6, body = "abcd")) }
        drafts.move(6, 7)
        assertEquals("abcd", drafts.here(7)?.body)
    }

    @Test
    fun `written in both threads before they were one, both go on`() = test {
        both(5, Draft(5, body = "in the one"))
        both(6, Draft(6, body = "in the other"))
        // The forum keeps only that of the thread that stays.
        there.remove("5")
        drafts.move(5, 6)
        stay.quiet()
        assertEquals("in the other\n\nin the one", there["6"]?.body)
        assertEquals("in the other\n\nin the one", drafts.here(6)?.body)
        assertNull(drafts.here(5))
    }

    @Test
    fun `that the forum has it no more, as is heard while it moves, doesn't end it`() = test {
        both(5, Draft(5, body = "in the one"))
        there.remove("5")
        val held = CountDownLatch(1)
        instead = { if (it == "GET /me/drafts/5") held.await(); false to null }
        val asked = always.launch { drafts.look(5) }
        while ("GET /me/drafts/5" !in forum.heard) delay(5)
        val moved = always.launch { drafts.move(5, 6) }
        while (drafts.here(5)?.updated_at != 0L) delay(5)
        held.countDown()
        joinAll(asked, moved)
        assertEquals("in the one", drafts.here(6)?.body)
    }

    @Test
    fun `moved by the forum itself, what was changed here since is changed there`() = test {
        both(5, Draft(5, body = "rk3，有国奖"))
        there["6"] = there.remove("5")!!.copy(thread_id = 6)
        offline { drafts.keep(5, Draft(5, body = "rk3/60，有国奖")) }
        drafts.move(5, 6)
        assertEquals("rk3/60，有国奖", drafts.here(6)?.body)
        // Nothing was: it is there once all the same.
        stay.quiet()
        there["7"] = there.remove("6")!!.copy(thread_id = 7)
        drafts.move(6, 7)
        assertEquals("rk3/60，有国奖", drafts.here(7)?.body)
    }

    @Test
    fun `what another device writes while it is being published is seen first`() = test {
        val draft = Draft(title = "能去吗", body = "rk3")
        both(null, draft)
        val sent = runCatching {
            drafts.publish(draft) {
                stay.quiet()
                elsewhere("new") { copy(body = "rk3，有国奖") }
                drafts.look(null)
                thread()
            }
        }
        assertTrue(sent.exceptionOrNull() is Drafts.Changed)
        assertEquals("rk3，有国奖", drafts.here(null)?.body)
        assertEquals(0, forum.keys.size)
        assertEquals(7, drafts.publish(drafts.here(null)!!, thread).id)
    }

    @Test
    fun `right before it is published the forum is asked once more`() = test {
        both(null, Draft(title = "能去吗"))
        elsewhere("new") { copy(body = "有国奖") }
        // The app was opened anew, and nothing but the thread itself gets out.
        drafts = Drafts(store, forum.site, sync)
        sync.onSend = { throw IOException() }
        assertTrue(runCatching { drafts.publish(Draft(title = "能去吗"), thread) }.exceptionOrNull() is Drafts.Changed)
        assertEquals("有国奖", drafts.here(null)?.body)
    }

    @Test
    fun `sent again after an answer that got lost, it is the same thread`() = test {
        val draft = Draft(title = "能去吗", kind = "question")
        both(null, draft)
        // It got there, where that ends the draft; only the answer didn't come back.
        instead = { if (it == "POST /threads") true to null.also { there.remove("new") } else false to null }
        assertTrue(runCatching { drafts.publish(draft, thread) }.exceptionOrNull() is IOException)
        stay.quiet()
        instead = { false to null }
        there.remove("new")
        drafts.look(null)
        assertEquals("能去吗", drafts.here(null)?.title)
        assertEquals(7, drafts.publish(draft, thread).id)
        assertEquals(1, forum.keys.toSet().size)
        assertNull(drafts.here(null))
    }

    @Test
    fun `changed or long ago after an answer that got lost, its author decides`() = test {
        val draft = Draft(title = "能去吗")
        for (again in listOf(draft.copy(body = "补充") to 0L, draft to SURE + 1)) {
            instead = { (it == "POST /threads") to null }
            assertTrue(runCatching { drafts.publish(draft, thread) }.exceptionOrNull() is IOException)
            instead = { false to null }
            store.update(Keys.attempt) { it.copy(at = it.at - again.second) }
            assertTrue(runCatching { drafts.publish(again.first, thread) }.exceptionOrNull() is Drafts.Unsure)
            assertEquals(again.first.body, drafts.here(null)?.body)
            // Told so, they send it all the same.
            assertEquals(7, drafts.publish(again.first, thread).id)
            assertNotEquals(forum.keys[forum.keys.size - 2], forum.keys.last())
        }
    }

    @Test
    fun `turned away the second time, it still isn't sent twice`() = test {
        val draft = Draft(title = "能去吗")
        for (answer in listOf(null, refused(401, "unauthorized"))) {
            instead = { (it == "POST /threads") to answer }
            assertTrue(runCatching { drafts.publish(draft, thread) }.isFailure)
        }
        instead = { false to null }
        assertEquals(7, drafts.publish(draft, thread).id)
        assertEquals(1, forum.keys.toSet().size)
    }

    @Test
    fun `turned down, it is sent anew`() = test {
        instead = { (it == "POST /threads") to refused(400, "invalid_request") }
        assertTrue(runCatching { drafts.publish(Draft(title = "短"), thread) }.isFailure)
        instead = { false to null }
        drafts.publish(Draft(title = "能去吗"), thread)
        assertEquals(2, forum.keys.toSet().size)
    }
}
