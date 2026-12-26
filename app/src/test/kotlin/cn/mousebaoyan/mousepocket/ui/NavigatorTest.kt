package cn.mousebaoyan.mousepocket.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import cn.mousebaoyan.mousepocket.me.Part
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A page is put together by what tells it from the others, and two of them at once end the app. */
class NavigatorTest {
    private val stacks = Tab.entries.associateWith { mutableStateListOf(it.root) }
    private val navigator = Navigator(stacks, mutableStateOf(Tab.TODAY))
    private fun open() = navigator.stack.map { it.page }

    @Test
    fun `whatever someone does, a page is there once and the four are never over another`() {
        val screens = Tab.entries.map { it.root } + (1..3).flatMap { listOf(Screen.Thread(it), Screen.Thread(it, floor = 3), Screen.User(it), Screen.User(it, Part.REPLIES, asked = it + 5L)) } + listOf(Screen.Write(), Screen.Inbox, Screen.Search(), Screen.Settings())
        val random = Random(1)
        val beside = navigator.besideWhatItOpens()
        repeat(20_000) {
            val some = screens.random(random)
            when (random.nextInt(9)) {
                0, 1, 2 -> navigator.open(some)
                3 -> beside.open(some)
                4 -> navigator.back()
                5 -> navigator.pick(Tab.entries.random(random))
                6 -> navigator.arrive(some)
                7 -> navigator.replace(some, Screen.Thread(random.nextInt(1, 4), floor = 3))
                8 -> navigator.published(Screen.Thread(random.nextInt(1, 4)))
            }
            for ((tab, pages) in stacks) {
                assertEquals(tab.root, pages[0])
                assertEquals(pages.map { it.page }, pages.map { it.page }.distinct())
                assertTrue(pages.drop(1).none { page -> Tab.entries.any { it.root == page } })
            }
        }
    }

    @Test
    fun `a link to the forum itself leads to its list`() {
        navigator.pick(Tab.FORUM)
        navigator.open(Screen.Thread(1))
        navigator.open(Screen.Forum)
        assertEquals(Tab.FORUM to listOf(Screen.Forum), navigator.tab to navigator.stack.toList())
    }

    @Test
    fun `what comes of a page that was left changes no other`() {
        navigator.open(Screen.Write())
        navigator.back()
        assertFalse(navigator.published(Screen.Thread(7)))
        navigator.open(Screen.Thread(1))
        navigator.back()
        navigator.replace(Screen.Thread(1), Screen.Thread(2, floor = 3))
        assertEquals(listOf(Screen.Today), navigator.stack.toList())
    }

    @Test
    fun `a merged thread leads to the page it is on that is open already`() {
        navigator.open(Screen.Thread(1, floor = 3))
        navigator.open(Screen.Thread(2))
        navigator.replace(Screen.Thread(2), Screen.Thread(1, floor = 3))
        assertEquals(listOf(Screen.Today, "thread 1 3"), open())
    }

    @Test
    fun `someone's page comes up at the part it was left at, or at the one asked for`() {
        val replies = Screen.User(5, Part.REPLIES, asked = 1)
        navigator.open(replies)
        navigator.open(Screen.Thread(8))
        navigator.open(Screen.User(5))
        assertEquals(listOf(Screen.Today, Screen.Thread(8), replies), navigator.stack.toList())
        navigator.open(Screen.Thread(9))
        navigator.open(Screen.User(5, Part.THREADS, asked = 2))
        assertEquals(Screen.User(5, Part.THREADS, asked = 2), navigator.here)
        assertEquals(4, navigator.stack.size)
    }

    @Test
    fun `beside one's card each figure shows its part`() {
        val card = navigator.besideWhatItOpens()
        card.open(Screen.User(5, Part.THREADS, asked = 1))
        card.open(Screen.User(5, Part.REPLIES, asked = 2))
        assertEquals(Screen.User(5, Part.REPLIES, asked = 2), navigator.here)
    }
}
