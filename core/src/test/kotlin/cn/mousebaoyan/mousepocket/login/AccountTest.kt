package cn.mousebaoyan.mousepocket.login

import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Draft
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Proof
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.refused
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = Store(MemoryDb(), always)
    private val stay = Stay(always)

    /** Whose session the forum has; nobody's when there is none. */
    @Volatile private var who: Int? = 1
    @Volatile private var proof: () -> String = { """{"genuine":true,"refused":null}""" }
    private val forum = FakeSite("讨论") { what, _ ->
        when (what) {
            "GET /me" -> who?.let { 200 to ApiJson.encodeToString(Me(it, "鼠$it")) } ?: refused(401, "unauthorized")
            "PUT /me/phone/proof" -> 200 to proof()
            else -> 204 to ""
        }
    }
    private val clock = FakeSite("院校") { _, _ -> 200 to """{"id":1,"display_name":"鼠","frozen":false}""" }
    private var forgotten = 0
    private val account = Account(store, { forgotten++ }, forum.site, clock.site, stay, always)
    private var left = 0

    @After
    fun stop() {
        forum.close()
        clock.close()
    }

    /** With 1 signed in, a draft and a reply not sent yet, and then their session ended. */
    private fun test(work: suspend () -> Unit) = runBlocking {
        withTimeout(10_000) {
            account.onLeft = { left++ }
            account.verifyEmail(10001, "123456")
            store.put(Keys.draft(5), Draft(5, body = "half"))
            store.put(Keys.tags, emptyList())
            store.turn { send(Write(method = "POST", path = "/threads/5/posts")) }
            val lapsed = CompletableDeferred<Unit>()
            account.onLapsed = { lapsed.complete(Unit) }
            who = null
            account.refresh()
            lapsed.await()
            work()
        }
    }

    @Test
    fun `back after their session ended, someone finds what they wrote`() = test {
        assertNull(store.get(Keys.me))
        who = 1
        account.verifyEmail(10001, "123456")
        assertEquals("half", store.get(Keys.draft(5))?.value?.body)
        assertEquals(1, store.waiting.value.size)
        assertEquals(0, left)
    }

    @Test
    fun `someone else finds nothing of them, but what is anyone's`() = test {
        who = 2
        account.verifyEmail(10002, "123456")
        assertEquals(2, store.get(Keys.me)?.value?.id)
        assertNull(store.get(Keys.draft(5)))
        assertEquals(0, store.waiting.value.size)
        assertEquals(emptyList<Any>(), store.get(Keys.tags)?.value)
        assertEquals(1, left)
    }

    @Test
    fun `asked of 鼠钟 while signing in opens it, it is opened once`() = runBlocking {
        // Two at once spoil each other there, and neither gets in.
        val rounds = AtomicInteger()
        val turnedAway = CountDownLatch(1)
        var open = false
        val clock = FakeSite("院校") { what, _ ->
            when {
                what.startsWith("GET /login") -> {
                    rounds.incrementAndGet()
                    turnedAway.await(5, TimeUnit.SECONDS)
                    // Long enough for another to come.
                    Thread.sleep(200)
                    open = true
                    200 to ""
                }
                !open -> refused(401, "unauthorized").also { turnedAway.countDown() }
                what == "GET /me" -> 200 to """{"id":1,"display_name":"鼠","frozen":false}"""
                else -> 200 to "[]"
            }
        }
        val account = Account(store, {}, forum.site, clock.site, stay, always)
        withTimeout(10_000) {
            val asked = stay.async {
                store.watch(Keys.me).first { it != null }
                account.onClock { clock.site.getText(clock.site.url("/api/v1/messages")) }
            }
            account.verifyEmail(10001, "123456")
            assertEquals("[]", asked.await())
        }
        assertEquals(1, rounds.get())
        clock.close()
    }

    @Test
    fun `whether this is the app itself is known of the login it was asked for alone, and an answer that can't be read ends nothing`() = runBlocking {
        withTimeout(10_000) {
            account.verifyEmail(10001, "123456")
            assertEquals(Proof(true), account.prove(listOf("certificate")))
            assertEquals(true, store.get(Keys.proof)?.value)
            // Another login has yet to be proven.
            who = 2
            account.signOut().join()
            account.verifyEmail(10002, "123456")
            assertNull(store.get(Keys.proof))
            proof = { "<html>" }
            assertThrows(Unreachable::class.java) { runBlocking { account.prove(listOf("certificate")) } }
            assertNull(store.get(Keys.proof))

            val asked = CountDownLatch(1)
            val answered = CountDownLatch(1)
            proof = {
                asked.countDown()
                answered.await(5, TimeUnit.SECONDS)
                """{"genuine":true,"refused":null}"""
            }
            val late = async(Dispatchers.Default) { account.prove(listOf("certificate")) }
            asked.await(5, TimeUnit.SECONDS)
            who = 3
            account.signOut().join()
            account.verifyEmail(10003, "123456")
            answered.countDown()
            assertNull(late.await())
            assertNull(store.get(Keys.proof))
        }
    }

    @Test
    fun `what was going on for them ends before their things go`() = test {
        who = 1
        account.verifyEmail(10001, "123456")
        val begun = CompletableDeferred<Unit>()
        var there: Draft? = null
        stay.launch {
            try {
                begun.complete(Unit)
                awaitCancellation()
            } finally {
                there = store.peek(Keys.draft(5))?.value
            }
        }
        begun.await()
        // What a page still holds is let go of in between: nobody can keep it any more, and nothing is gone yet.
        var letGo = false
        account.onLeaving = {
            letGo = true
            assertEquals("half", there?.body)
            assertEquals("half", store.get(Keys.draft(5))?.value?.body)
            stay.launch { store.put(Keys.draft(6), Draft(6, body = "late")) }.join()
        }
        account.signOut().join()
        assertTrue(letGo)
        assertNull(store.get(Keys.draft(6)))
        assertNull(store.get(Keys.draft(5)))
        assertEquals(1, left)
        assertEquals(2, forgotten)
        // What anyone does next begins a stay of its own.
        val after = CompletableDeferred<Unit>()
        stay.launch { after.complete(Unit) }
        after.await()
    }
}
