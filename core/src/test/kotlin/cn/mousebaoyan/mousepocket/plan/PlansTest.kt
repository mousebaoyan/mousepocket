package cn.mousebaoyan.mousepocket.plan

import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Application
import cn.mousebaoyan.mousepocket.core.Applications
import cn.mousebaoyan.mousepocket.core.Apply
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.NoticeRef
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.ProgramCollege
import cn.mousebaoyan.mousepocket.core.ProgramSchool
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.Subscriptions
import cn.mousebaoyan.mousepocket.core.TimeValue
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.data.refused
import cn.mousebaoyan.mousepocket.login.Account
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun program(id: Int, closes: String = "2027-06-30") = Program(
    id, ProgramSchool("北辰大学"), ProgramCollege(id, "计算机学院"), "summer_camp", "夏令营", Apply(end = TimeValue(closes)), closes_at = now() + 86_400L * id, notice = NoticeRef("https://college.example/$id"),
)

class PlansTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = Store(MemoryDb(), always)
    @Volatile private var applied = listOf<Application>()
    @Volatile private var subscribed = Subscriptions(limit = 2, programs = emptyList())
    @Volatile private var takes: (String) -> Boolean = { true }
    private val clock = FakeSite("院校") { what, _ ->
        when {
            what == "GET /me/applications" -> 200 to ApiJson.encodeToString(Applications(applied))
            what == "GET /me/subscriptions" -> 200 to ApiJson.encodeToString(subscribed)
            what.startsWith("GET") -> refused(404, "not_found")
            else -> if (takes(what)) 204 to "" else refused(500, "internal")
        }
    }
    private val stay = Stay(always)
    private val account = Account(store, {}, clock.site, clock.site, stay, always)
    private val sync = Sync(store, clock.site, clock.site, stay, onClock = { it() }, later = {})
    private val plans = Plans(store, clock.site, account, sync, stay)
    private val moved = mutableListOf<Pair<Int, String?>>()

    @After
    fun stop() = clock.close()

    private fun test(work: suspend () -> Unit) = runBlocking {
        plans.onMoved = { planned, old -> moved += planned.program.id to old.date }
        store.put(Keys.me, Me(1, "阿岚"))
        withTimeout(10_000) { work() }
    }

    private suspend fun stages() = store.get(Keys.plan)?.value.orEmpty().associate { it.program.id to it.stage }

    @Test
    fun `a deadline that moved is told of where 鼠钟 doesn't tell of it`() = test {
        applied = listOf(Application(program(1), "want"), Application(program(2), "want"), Application(program(3), "applied"))
        subscribed = Subscriptions(2, listOf(program(1)))
        plans.refresh()
        applied = applied.map { it.copy(program = program(it.program.id, "2027-07-05")) }
        plans.refresh()
        plans.refresh()
        assertEquals(listOf(2 to "2027-06-30"), moved)
    }

    @Test
    fun `what was done here isn't undone by what 鼠钟 had before`() = test {
        applied = listOf(Application(program(1), "want"))
        plans.refresh()
        takes = { false }
        assertNull(plans.set(program(1), Stage.APPLIED))
        assertEquals("院校", runCatching { plans.refresh() }.exceptionOrNull()?.let { (it as Unreachable).site.holds })
        assertEquals(mapOf(1 to Stage.APPLIED), stages())
    }

    @Test
    fun `with no room for another subscription, one no longer needed goes first`() = test {
        applied = listOf(Application(program(1), "applied"), Application(program(2), "want"))
        subscribed = Subscriptions(2, listOf(program(1), program(2)))
        plans.refresh()
        clock.heard.clear()
        assertEquals("订阅数量已达上限，已取消订阅 北辰大学 计算机学院", plans.set(program(3), Stage.WANT))
        sync.flush()
        assertEquals(listOf("DELETE /programs/1/subscription", "PUT /programs/3/subscription"), clock.heard.filter { it.endsWith("/subscription") })
        assertEquals(setOf(2, 3), store.get(Keys.subscriptions)!!.value.programs.mapTo(HashSet()) { it.id })
        // None can go: the phone alone reminds.
        assertEquals("鼠钟最多订阅 2 个项目，该项目仅在本机提醒", plans.set(program(4), Stage.WANT))
    }

    @Test
    fun `it isn't asked for before there is room`() = test {
        applied = listOf(Application(program(1), "applied"), Application(program(2), "want"))
        subscribed = Subscriptions(2, listOf(program(1), program(2)))
        plans.refresh()
        takes = { !it.startsWith("DELETE") }
        clock.heard.clear()
        plans.set(program(3), Stage.WANT)
        sync.flush()
        assertEquals(0, clock.heard.count { it == "PUT /programs/3/subscription" })
        takes = { true }
        sync.flush()
        assertEquals(1, clock.heard.count { it == "PUT /programs/3/subscription" })
    }
}
