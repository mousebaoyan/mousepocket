package cn.mousebaoyan.mousepocket.schools

import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.College
import cn.mousebaoyan.mousepocket.core.Follows
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.School
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.login.Account
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolsTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = Store(MemoryDb(), always)
    private val told = CopyOnWriteArrayList<String>()
    @Volatile private var there = true
    private val clock = FakeSite("院校") { what, body ->
        when {
            !there -> null
            what.startsWith("GET /me/follows") -> 200 to ApiJson.encodeToString(Follows(emptyList()))
            else -> (204 to "").also { told += "$what $body" }
        }
    }
    private val stay = Stay(always)
    private val account = Account(store, {}, clock.site, clock.site, stay, always)
    private val sync = Sync(store, clock.site, clock.site, stay, onClock = { it() }, later = {})
    private val schools = Schools(store, clock.site, account, sync)
    private val south = School(1, "南辰大学", colleges = (1..40).map { College(it, "学院 $it") })
    private val north = School(2, "北辰大学", colleges = listOf(College(51, "计算机学院", directions = listOf("计算机")), College(52, "数学学院", directions = listOf("数学"))))

    @After
    fun stop() = clock.close()

    private fun test(work: suspend () -> Unit) = runBlocking {
        store.put(Keys.me, Me(1, "阿岚"))
        store.put(Keys.schools, listOf(south, north))
        withTimeout(10_000) { work() }
    }

    private suspend fun followed() = store.get(Keys.follows)?.value.orEmpty().map { it.college.id }

    @Test
    fun `the colleges of the schools someone picks are followed with one write`() = test {
        schools.follow(setOf("南辰大学", "北辰大学"), emptySet())
        assertTrue(sync.flush())
        assertEquals((1..40) + listOf(51, 52), followed())
        assertEquals(listOf("""PATCH /me/follows {"follow":[${((1..40) + listOf(51, 52)).joinToString(",")}],"unfollow":[]}"""), told)
    }

    @Test
    fun `those of one's direction alone`() = test {
        schools.follow(setOf("北辰大学"), setOf("计算机"))
        assertTrue(sync.flush())
        assertEquals(listOf(51), followed())
    }

    @Test
    fun `changed without a network, 鼠钟 hears of how it is in the end`() = test {
        there = false
        schools.follow(listOf(north), mapOf(51 to true, 52 to true))
        schools.follow(listOf(north), mapOf(52 to false))
        schools.follow(listOf(south), mapOf(7 to true))
        sync.flush()
        assertEquals(listOf(51, 7), followed())
        there = true
        assertTrue(sync.flush())
        assertEquals(listOf("""PATCH /me/follows {"follow":[51,7],"unfollow":[52]}"""), told)
    }
}
