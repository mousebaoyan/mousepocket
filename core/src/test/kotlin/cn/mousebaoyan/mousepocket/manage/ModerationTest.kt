package cn.mousebaoyan.mousepocket.manage

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ClockCan
import cn.mousebaoyan.mousepocket.core.ClockMe
import cn.mousebaoyan.mousepocket.core.Duties
import cn.mousebaoyan.mousepocket.core.Flagged
import cn.mousebaoyan.mousepocket.core.FloorRef
import cn.mousebaoyan.mousepocket.core.Held
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Report
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.quiet
import cn.mousebaoyan.mousepocket.data.refused
import cn.mousebaoyan.mousepocket.forum.Threads
import cn.mousebaoyan.mousepocket.login.Account
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

private const val WRITER = """{"id":7,"display_name":"小满"}"""
private const val THREAD = """{"id":5,"title":"能去吗"}"""

class ModerationTest {
    private val failed = CopyOnWriteArrayList<Throwable>()
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> failed += e })
    private val store = Store(MemoryDb(), always)
    private val scope = Stay(always)
    private val told = CopyOnWriteArrayList<String>()
    /** Reports someone else has settled, though not as far as this phone knows. */
    private val settled = CopyOnWriteArrayList<Int>()
    private var down = false
    private var flagged = 1
    private var refuses = false
    /** Happens as the forum is told something, before it answers. */
    private var meanwhile: () -> Unit = {}

    private fun report(id: Int, floor: Int, boost: String = "null") =
        """{"id":$id,"reason":"广告","held":false,"reporter":$WRITER,"post":{"id":${100 + floor},"floor":$floor,"thread":$THREAD,"author":$WRITER,"excerpt":"加群"},"boost":$boost,"created_at":1}"""
    private val forum = FakeSite("讨论") { what, body ->
        when {
            what == "GET /admin/reports" -> 200 to """{"items":[${listOf(1 to report(1, 3), 2 to report(2, 1)).filter { it.first !in settled }.joinToString { it.second }}],"next_cursor":"2"}"""
            what == "GET /admin/reports?cursor=2" -> 200 to """{"items":[${listOf(3, 4).joinToString { report(it, 4, """{"id":9,"body":"加群","user":$WRITER}""") }}],"next_cursor":null}"""
            what == "GET /admin/content" -> 200 to """{"items":[{"id":108,"floor":8,"thread_id":5,"title":"能去吗","author":{"anonymous":true,"number":2,"display_name":"匿名鼠 2"},"created_at":1}],"next_cursor":null}"""
            what == "GET /admin/archive-flags" -> 200 to """{"items":[{"post":{"id":105,"floor":5,"thread":$THREAD,"author":$WRITER},"count":$flagged,"flagged_at":1}]}"""
            what.startsWith("GET /admin/") -> 200 to """{"items":[]}"""
            down -> null
            refuses && what == "PATCH /posts/108" -> refused(404, "not_found")
            Regex("/reports/(\\d+)").find(what)?.let { it.groupValues[1].toInt() in settled } == true -> refused(409, "report_handled")
            else -> {
                meanwhile()
                told += "$what $body".trim()
                when (what) {
                    "PATCH /threads/5" -> 200 to """{"id":5,"board":{"slug":"qa","name":"保研问答","color":"#000"},"title":"能去吗","author":$WRITER,"url":"/t/5","status":"hidden"}"""
                    "PATCH /posts/108" -> 200 to """{"id":108,"thread_id":5,"floor":8,"author":$WRITER,"created_at":1}"""
                    else -> 204 to ""
                }
            }
        }
    }
    private val clock = FakeSite("院校") { what, _ ->
        fun some(reason: String, id: Int, page: Int = 1, total: Int = 1) =
            200 to """{"reason":"$reason","counts":{"no_deadline":1,"low_confidence":101},"items":[{"id":$id,"notice":{"title":"通知","url":"https://a.cn","snapshot_id":4},"created_at":1}],"total":$total,"page":$page,"per_page":100}"""
        when (what) {
            "GET /review-items?per_page=100" -> some("no_deadline", 21)
            "GET /review-items?reason=low_confidence&per_page=100" -> some("low_confidence", 22, total = 101)
            "GET /review-items?reason=low_confidence&page=2&per_page=100" -> some("low_confidence", 23, page = 2, total = 101)
            else -> { told += what; 204 to "" }
        }
    }
    private val account = Account(store, {}, forum.site, clock.site, scope, always)
    private val threads = Threads(store, forum.site, Sync(store, forum.site, clock.site, scope, onClock = { it() }, later = {}), scope)
    private val moderation = Moderation(store, forum.site, clock.site, account, threads, scope, always, back = 200)

    @After
    fun close() {
        forum.close()
        clock.close()
    }

    private fun test(role: String = "admin", edits: Boolean = true, work: suspend () -> Unit) = runBlocking {
        withTimeout(10_000) {
            store.put(Keys.me, Me(1, "阿岚", role = role))
            store.put(Keys.clockMe, ClockMe(1, "阿岚", can = ClockCan(edit = edits)))
            account.me.first { it != null }
            moderation.refresh()
            work()
        }
    }

    private suspend fun waiting(count: Int): Duties {
        moderation.left.first { it.count == count }
        return store.get(Keys.duties)!!.value
    }

    @Test
    fun `each is asked for only what is this person's to see to, and for all of that`() {
        test {
            val duties = waiting(9)
            assertEquals(listOf("no_deadline" to 21, "low_confidence" to 22, "low_confidence" to 23), duties.doubts.map { it.reason to it.finding.id })
            assertEquals(listOf(1, 2, 3, 4), duties.reports.map { it.id })
        }
        forum.heard.clear()
        clock.heard.clear()
        test(role = "user", edits = false) { assertEquals(emptyList<String>(), forum.heard + clock.heard) }
    }

    @Test
    fun `what was decided is off the list at once, and told a while after`() = test {
        val (floor, thread, boost) = waiting(9).reports
        moderation.decide(floor, "已驳回") { moderation.settle(floor, false) }
        waiting(8)
        assertEquals(mapOf(floor.key to Decided("已驳回")), moderation.decided.value)
        assertEquals(emptyList<String>(), told)
        scope.quiet()
        moderation.decide(thread, "已隐藏") { moderation.remove(thread) }
        moderation.decide(boost, "已删除") { moderation.remove(boost) }
        scope.quiet()
        assertEquals(
            // The reports of a remark go with it.
            setOf("""PATCH /admin/reports/1 {"status":"dismissed"}""", """PATCH /threads/5 {"status":"hidden"}""", """PATCH /admin/reports/2 {"status":"resolved"}""", "DELETE /boosts/9 {}"),
            told.toSet(),
        )
        // The thread is hidden, and with it the floor that was flagged.
        assertEquals(emptyList<Report>(), waiting(4).reports)
    }

    @Test
    fun `taken back in time it is there again, and nobody was told`() = test {
        val held = waiting(9).held.single()
        // Tapped twice, it is one decision all the same.
        repeat(2) { moderation.decide(held, "已通过") { moderation.pass(held, true) } }
        waiting(8)
        moderation.takeBack(held)
        waiting(9)
        scope.quiet()
        assertEquals(emptyList<String>(), told)
    }

    @Test
    fun `once it is being told it is too late to take it back`() = test {
        val held = waiting(9).held.single()
        meanwhile = {
            assertEquals(mapOf(held.key to Decided("已通过", open = false)), moderation.decided.value)
            moderation.takeBack(held)
        }
        moderation.decide(held, "已通过") { moderation.pass(held, true) }
        scope.quiet()
        assertEquals(emptyList<Held>(), waiting(8).held)
        assertEquals(listOf("""PATCH /posts/108 {"status":"visible"}"""), told)
    }

    @Test
    fun `what was decided on stays so when it is asked for again and has changed`() = test {
        val flag = waiting(9).flags.single()
        moderation.decide(flag, "已确认无误") { moderation.clear(flag, true) }
        flagged = 2
        moderation.refresh()
        assertEquals(2, waiting(8).flags.single().count)
        scope.quiet()
        assertEquals(emptyList<Flagged>(), waiting(8).flags)
    }

    @Test
    fun `what is done in the thread itself waits no more`() = test {
        waiting(9)
        threads.show(5, FloorRef(108, 8), true)
        assertEquals(emptyList<Held>(), waiting(8).held)
        threads.removeBoost(5, FloorRef(104, 4), 9)
        assertEquals(listOf(1, 2), waiting(6).reports.map { it.id })
        // What was said against its replies is out of sight with it.
        threads.show(5, FloorRef(101, 1), false)
        assertEquals(emptyList<Flagged>(), waiting(5).flags)
    }

    @Test
    fun `what couldn't be told waits again`() = test {
        val report = waiting(9).reports.first()
        var lost = 0
        moderation.onLost = { lost++ }
        down = true
        moderation.decide(report, "已处理") { moderation.settle(report, true) }
        waiting(8)
        scope.quiet()
        waiting(9)
        assertEquals(1, lost)
    }

    @Test
    fun `turned down, it is off the list where someone else was first, and waits again where not`() = test {
        val report = waiting(9).reports.first()
        settled += 1
        moderation.decide(report, "已处理") { moderation.settle(report, true) }
        val held = waiting(8).held.single()
        refuses = true
        moderation.decide(held, "已通过") { moderation.pass(held, true) }
        scope.quiet()
        assertEquals(listOf(held), waiting(8).held)
        assertEquals(setOf(409, 404), failed.map { (it as ApiException).status }.toSet())
    }
}
