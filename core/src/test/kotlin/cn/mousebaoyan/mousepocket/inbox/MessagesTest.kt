package cn.mousebaoyan.mousepocket.inbox

import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Entry
import cn.mousebaoyan.mousepocket.core.FloorRef
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Notification
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.ThreadRef
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.refused
import cn.mousebaoyan.mousepocket.login.Account
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun reply(id: Long, count: Int = 1, read: Boolean = false) =
    Notification(id, "reply", Writer(2, "小满"), count, ThreadRef(5, "能去吗"), FloorRef(id.toInt(), id.toInt()), read = read, created_at = id)

class MessagesTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = Store(MemoryDb(), always)
    @Volatile private var there = listOf<Notification>()
    @Volatile private var takes = true
    private val forum = FakeSite("讨论") { what, _ ->
        if (what.startsWith("GET /notifications")) 200 to ApiJson.encodeToString(Page(there)) else if (takes) 204 to "" else refused(500, "internal")
    }
    private val stay = Stay(always)
    private val account = Account(store, {}, forum.site, forum.site, stay, always)
    private val sync = Sync(store, forum.site, forum.site, stay, onClock = { it() }, later = {})
    private val messages = Messages(store, forum.site, forum.site, account, sync, stay)
    private val told = mutableListOf<List<Long>>()

    @After
    fun stop() = forum.close()

    private fun test(work: suspend () -> Unit) = runBlocking {
        messages.onNews = { news -> told += news.map { it.id } }
        store.put(Keys.me, Me(1, "阿岚"))
        withTimeout(10_000) { work() }
    }

    @Test
    fun `what is new is told of once, and again when it has grown`() = test {
        there = listOf(reply(1))
        messages.refreshForum()
        assertTrue("What was there before this phone isn't news", told.isEmpty())
        there = listOf(reply(2), reply(1))
        messages.refreshForum()
        messages.refreshForum()
        there = listOf(reply(2, count = 2), reply(1))
        messages.refreshForum()
        assertEquals(listOf(listOf(2L), listOf(2L)), told)
    }

    @Test
    fun `read here, it stays read while the forum hasn't heard`() = test {
        there = listOf(reply(1))
        messages.refreshForum()
        takes = false
        messages.markRead(Entry.OfThread(store.get(Keys.notifications)!!.value))
        messages.refreshForum()
        assertTrue(store.get(Keys.notifications)!!.value.single().read)
        there = listOf(reply(1, count = 2))
        messages.refreshForum()
        assertEquals(listOf(listOf(1L)), told)
    }
}
