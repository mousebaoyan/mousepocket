package cn.mousebaoyan.mousepocket.library

import cn.mousebaoyan.mousepocket.core.HomeContent
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.data.FakeSite
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MemoryDb
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.now
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ONE = "/experiences/one/"
private const val TWO = "/experiences/two/"

class LibraryTest {
    private val always = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = Store(MemoryDb(), always)
    private fun list(vararg urls: String) = urls.joinToString(",", """{"experiences":[""", "]}") { """{"url":"$it","title":"经验","author":"阿岚","date":"2026-10-17"}""" }
    private fun story(title: String) = """{"title":"$title","author":"阿岚","date":"2026-10-17","html":"<p>正文</p>"}"""

    /** The second was written after the app was built. */
    private val home = FakeSite("保研资料") { what, _ ->
        when (what) {
            "GET /app.json" -> 200 to list(TWO, ONE)
            "GET /experiences/one.json", "GET /experiences/two.json" -> 200 to story("网站上的")
            else -> 404 to ""
        }
    }
    private val packed = mapOf("/app.json" to list(ONE), "/experiences/one.json" to story("安装包里的"))
    private val library = Library(store, home.site, packed::get)
    private suspend fun title(path: String) = library.reading(Keys.story(path), path).first()?.title

    @After
    fun close() = home.close()

    @Test
    fun `all there was as the app was built can be read before the site is reached`() = runBlocking {
        assertEquals(listOf(ONE), library.content.value.experiences.map { it.url })
        assertEquals("安装包里的", title(ONE))
        assertNull(title(TWO))
        assertEquals(emptyList<String>(), home.heard)
    }

    @Test
    fun `what is new comes ahead of being opened, and the rest is looked at again once it is`() = runBlocking {
        // Whoever asks while it is on its way waits for the same.
        coroutineScope { repeat(3) { launch { library.refresh() } } }
        assertEquals(listOf(TWO, ONE), library.content.first { it.experiences.size > 1 }.experiences.map { it.url })
        library.fetchAhead()
        assertEquals("网站上的", title(TWO))
        assertEquals("安装包里的", title(ONE))
        assertEquals(listOf("GET /app.json", "GET /experiences/two.json"), home.heard)
        // It changes too rarely to be asked each time.
        repeat(2) { library.open(Keys.story(ONE), ONE) }
        assertEquals("网站上的", title(ONE))
        assertEquals(3, home.heard.size)
    }

    @Test
    fun `a calendar with a day that is none isn't taken in`() = runBlocking {
        val mistaken = FakeSite("保研资料") { _, _ -> 200 to """{"phases":[{"id":"camp","name":"夏令营","start":"5-1","range":"5–7 月","goal":"提交申请"}]}""" }
        val library = Library(store, mistaken.site, packed::get)
        assertTrue(runCatching { library.refresh() }.exceptionOrNull() is Unreachable)
        assertEquals(listOf(ONE), library.content.value.experiences.map { it.url })
        mistaken.close()
    }

    @Test
    fun `what an earlier version of the app kept gives way to what came with this one`() = runBlocking {
        val db = MemoryDb()
        Store(db, always).turn { put(Keys.home, HomeContent(), at = now() - 60) }
        val updated = Store(db, always, since = now() - 30)
        val library = Library(updated, home.site, packed::get)
        assertEquals(listOf(ONE), library.content.value.experiences.map { it.url })
        library.refresh()
        assertEquals(2, updated.get(Keys.home)!!.value.experiences.size)
    }
}
