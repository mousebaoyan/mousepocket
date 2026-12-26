package cn.mousebaoyan.mousepocket.core

import java.net.Proxy
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SiteTest {
    private val server = MockWebServer()
    private lateinit var site: Site

    @Before
    fun start() {
        server.start()
        site = Site(server.url("/").toString().trimEnd('/'), "讨论", OkHttpClient())
    }

    @After
    fun stop() = server.close()

    private fun answer(code: Int, body: String, vararg headers: Pair<String, String>) =
        server.enqueue(MockResponse.Builder().code(code).body(body).apply { headers.forEach { (n, v) -> addHeader(n, v) } }.build())

    @Test
    fun `fields the app doesn't know are left alone, null means the default, and each of several is said`() = runTest {
        answer(200, """{"items":[{"id":1,"name":"套磁","kind":"topic","thread_count":3,"new":true}],"next_cursor":null}""")
        assertEquals(listOf(Tag(1, "套磁", "topic", 3)), site.get<Page<Tag>>("/tags", "q" to "a b", "none" to null, "tag" to listOf("a", "b"), "no" to emptyList<String>()).items)
        assertEquals("/api/v1/tags?q=a%20b&tag=a&tag=b", server.takeRequest().target)
    }

    @Test
    fun `a write says where it comes from, and what makes it happen once`() = runTest {
        answer(204, "")
        site.write("PUT", "/threads/7/bookmark", key = "k1")
        val request = server.takeRequest()
        assertEquals(site.origin, request.headers["Origin"])
        assertEquals("k1", request.headers["Idempotency-Key"])
    }

    @Test
    fun `the end of a link the bot sent goes with what is asked of its thread, and what is fetched ahead says so`() = runTest {
        site.passes[7] = "ab12cd34"
        for (path in listOf("/threads/7", "/threads/7/posts", "/threads/70")) {
            answer(200, """{"items":[]}""")
            site.get<Items<Tag>>(path, ahead = path == "/threads/70")
        }
        val asked = List(3) { server.takeRequest().headers }
        assertEquals(listOf("7.ab12cd34", "7.ab12cd34", null), asked.map { it["X-Pass"] })
        assertEquals(listOf(null, null, "prefetch"), asked.map { it["Sec-Purpose"] })
    }

    @Test
    fun `what the app fetches while it isn't on the screen says that nobody looks, and what someone does there doesn't`() = runTest {
        var visible = false
        val site = Site(site.origin, "讨论", OkHttpClient.Builder().addInterceptor(outOfSight { visible }).build())
        repeat(3) { answer(200, """{"items":[]}""") }
        site.get<Items<Tag>>("/notifications")
        site.write("POST", "/threads/7/posts")
        visible = true
        site.get<Items<Tag>>("/notifications")
        assertEquals(listOf("prefetch", null, null), List(3) { server.takeRequest().headers["Sec-Purpose"] })
    }

    @Test
    fun `an error says why in the site's words`() = runTest {
        answer(429, """{"error":{"code":"rate_limited","message":"慢一点"}}""", "Retry-After" to "30")
        val error = runCatching { site.get<Page<Tag>>("/tags") }.exceptionOrNull() as ApiException
        assertEquals(listOf(429, "rate_limited", "慢一点", 30L), listOf(error.status, error.code, error.message, error.retryAfterSeconds))
    }

    @Test
    fun `one site being down doesn't stop what is asked of others`() = runTest {
        answer(502, "<html>")
        var other = false
        val error = runCatching { together({ site.get<Page<Tag>>("/tags") }, { other = true }) }.exceptionOrNull()
        assertEquals("讨论", (error as Unreachable).site.holds)
        assertTrue(other)
    }

    @Test
    fun `an answer this version can't read leaves the site out of reach and no more`() = runTest {
        for (body in listOf("""{"items":[{"id":1,"name":null,"kind":"topic"}],"next_cursor":null}""", "<!DOCTYPE html>")) {
            answer(200, body)
            val error = runCatching { site.get<Page<Tag>>("/tags") }.exceptionOrNull()
            assertEquals("讨论", (error as Unreachable).site.holds)
        }
    }

    @Test
    fun `what hasn't changed isn't sent again`() = runTest {
        answer(200, "{}", "ETag" to "\"1\"")
        assertEquals("{}" to "\"1\"", site.getUnlessSame("/programs", null))
        answer(304, "")
        assertNull(site.getUnlessSame("/programs", "\"1\""))
        assertThrows(IllegalStateException::class.java) { json("a" to Any()) }
    }

    /** Android says so with a SecurityException where a name is looked up, which nobody who asks for a page expects. */
    @Test
    fun `a phone that keeps the app off the network leaves the site out of reach and no more`() = runTest {
        val client = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).dns(PhoneDns { throw SecurityException("Permission denied (missing INTERNET permission?)") }).build()
        val site = Site("https://bbs.example.com", "讨论", client)
        val error = runCatching { site.getText(site.url("/healthz")) }.exceptionOrNull()
        assertTrue("$error", error is Unreachable)
        assertTrue(generateSequence(error) { it.cause }.any { it is Forbidden })
    }
}
