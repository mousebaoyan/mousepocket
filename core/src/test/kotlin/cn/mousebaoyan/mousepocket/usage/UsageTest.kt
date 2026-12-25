package cn.mousebaoyan.mousepocket.usage

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.data.refused
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UsageTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { folder.root.resolve("usage.json") }
    private var wanted = true
    private val told = CopyOnWriteArrayList<Pair<String, JsonElement>>()
    private var answer: (String) -> Pair<Int, String>? = { 204 to "" }
    private val forum = FakeSite("讨论") { what, body ->
        told += what to ApiJson.parseToJsonElement(body.ifEmpty { "{}" })
        answer(what)
    }

    @After fun close() = forum.close()

    private fun usage(version: String = "0.2.0") = Usage(file, version, CoroutineScope(Dispatchers.Default)) { wanted }

    private val today = now().beijingDay()

    /** As the app left it on another day. */
    private fun before(vararg days: Long, toldAt: Long = 0) = file.writeText(
        """{"tallies":[${days.joinToString { """{"day":"${today.minusDays(it)}","version":"0.1.9","counts":{"opened":$it}}""" }}],"toldAt":$toldAt}""",
    )

    private fun body(version: String, counts: String, times: String = "{}", switches: String = "[]", crashes: String = "[]") =
        ApiJson.parseToJsonElement("""{"version":"$version","counts":$counts,"times":$times,"switches":$switches,"crashes":$crashes}""")

    @Test
    fun `a day adds up, over restarts and by version, and is told whole`() = runBlocking {
        usage("0.1.9").count("opened").join()
        usage().run {
            count("opened", "page.thread").join()
            add("page.thread", 2).join()
            took("start", 812).join()
            took("start", 640).join()
        }
        usage().tell(forum.site, listOf("battery"))
        assertEquals(
            listOf(
                "PUT /me/phone/days/$today" to body("0.1.9", """{"opened":1}""", switches = """["battery"]"""),
                "PUT /me/phone/days/$today" to body("0.2.0", """{"opened":1,"page.thread":3}""", """{"start":[812,640]}""", """["battery"]"""),
            ),
            told.toList(),
        )
    }

    @Test
    fun `it is told every six hours, days gone by the once, and of a crash the next time`() = runBlocking {
        before(1, 0)
        val usage = usage()
        usage.tell(forum.site, emptyList())
        usage.tell(forum.site, emptyList())
        assertEquals(listOf(today.minusDays(1), today).map { "PUT /me/phone/days/$it" }, told.map { it.first })
        told.clear()
        usage.crashed(Crash(now() - 86_400, frozen = true, "at a.b(SourceFile:1)"), "0.1.9").join()
        usage.tell(forum.site, emptyList())
        assertEquals(listOf(today, today.minusDays(1)).map { "PUT /me/phone/days/$it" }, told.map { it.first })
        assertEquals(body("0.1.9", "{}", crashes = """[{"at":${now() - 86_400},"frozen":true,"trace":"at a.b(SourceFile:1)"}]"""), told.last().second)
    }

    @Test
    fun `what the forum won't take is dropped, and what it can't take now waits, but not for ever`() = runBlocking {
        before(20, 3, 2)
        usage().count("opened").join()
        answer = { refused(503, "down") }
        usage().tell(forum.site, emptyList())
        answer = { null }
        usage().tell(forum.site, emptyList())
        assertEquals(List(2) { "PUT /me/phone/days/${today.minusDays(3)}" }, told.map { it.first })
        told.clear()
        answer = { if ("${today.minusDays(3)}" in it) refused(400, "invalid_request") else 204 to "" }
        usage().tell(forum.site, emptyList())
        before(toldAt = 0)
        usage().tell(forum.site, emptyList())
        assertEquals(listOf(3L, 2L, 0L).map { "PUT /me/phone/days/${today.minusDays(it)}" }, told.map { it.first })
    }

    @Test
    fun `not wanted any more, it stops where it is, and is forgotten only then`() = runBlocking {
        before(3, 2, 1)
        val usage = usage()
        val asked = CompletableDeferred<Unit>()
        val on = CompletableDeferred<Unit>()
        answer = { runBlocking { asked.complete(Unit); on.await() }; 204 to "" }
        val telling = launch(Dispatchers.Default) { usage.tell(forum.site, emptyList()) }
        asked.await()
        wanted = false
        val forgetting = launch(Dispatchers.Default) { usage.forget() }
        on.complete(Unit)
        joinAll(telling, forgetting)
        assertEquals(listOf("PUT /me/phone/days/${today.minusDays(3)}"), told.map { it.first })
        assertEquals("{}", file.readText())
    }

    @Test
    fun `a crash found out about while the rest is being told goes the next time`() = runBlocking {
        before(0)
        val usage = usage()
        answer = { usage.crashed(Crash(now(), frozen = false, "at a.b(SourceFile:1)")).let { runBlocking { it.join() } }; 204 to "" }
        usage.tell(forum.site, emptyList())
        answer = { 204 to "" }
        usage.tell(forum.site, emptyList())
        usage.tell(forum.site, emptyList())
        // The day's row of the version before, then the same with the crash's beside it.
        assertEquals(listOf("0.1.9", "0.1.9", "0.2.0"), told.map { (_, body) -> body.jsonObject.getValue("version").jsonPrimitive.content })
    }

    @Test
    fun `nothing is counted unless wanted, and nothing stays of someone who left`() = runBlocking {
        before(1)
        usage().forget()
        wanted = false
        usage().count("opened").join()
        wanted = true
        usage().tell(forum.site, emptyList())
        assertEquals(emptyList<Any>(), told.toList())
    }

    @Test
    fun `what someone does on the sites is counted, and what goes wrong on the way while there is a network`() = runBlocking {
        val usage = usage()
        var online = true
        val seen = usage.watching(mapOf(forum.site.origin to "forum")) { online }
        val site = Site(forum.site.origin, "讨论", OkHttpClient.Builder().addInterceptor(seen).retryOnConnectionFailure(false).build())
        site.write("PUT", "/posts/7/reaction")
        site.write("PUT", "/colleges/3/tags/北辰")
        site.write("POST", "/threads/7/read")
        for (wrong in listOf(refused(429, "rate_limited"), refused(500, "internal"), refused(404, "not_found"), null)) {
            answer = { wrong }
            try {
                site.write("PUT", "/posts/7/reaction")
            } catch (_: ApiException) {
            } catch (_: Unreachable) {
            }
        }
        online = false
        try {
            site.write("PUT", "/posts/7/reaction")
        } catch (_: Unreachable) {
        }
        answer = { 204 to "" }
        told.clear()
        usage.tell(forum.site, emptyList())
        assertEquals(body("0.2.0", """{"use.like":1,"use.tag":1,"failed.forum.limited":1,"failed.forum.down":1,"failed.forum.broken":1}"""), told.single().second)
    }
}
