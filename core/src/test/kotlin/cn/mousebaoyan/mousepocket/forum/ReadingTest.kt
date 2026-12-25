package cn.mousebaoyan.mousepocket.forum

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingTest {
    private val told = mutableListOf<Pair<List<Pair<Int, Int>>, Int>>()
    private val reading = Reading { floors, seconds -> told += floors to seconds }
    private var now = 1_000_000L

    /** Looked at for so long, every half second, and some more, as a phone is never on time. */
    private fun look(seconds: Int, inSight: List<Int>, doing: Any = "still", late: Long = 0) {
        val until = now + seconds * 1000L
        while (now < until) {
            now += 500 + late
            reading.look(now, inSight, doing)
        }
    }

    @Test
    fun `a floor is read after two seconds in sight, together or not, and told once`() {
        reading.start(now)
        look(1, listOf(1, 2, 7))
        look(1, listOf(2, 3))
        look(1, listOf(3, 7))
        reading.stop(now)
        assertEquals(listOf(listOf(2 to 3, 7 to 7) to 3), told)
        // Still in sight a minute later, there is only the time to tell.
        reading.start(now)
        look(60, listOf(2, 3, 7))
        assertEquals(listOf(emptyList<Pair<Int, Int>>() to 60), told.drop(1))
    }

    @Test
    fun `the time counts as it passes, for three minutes after the last thing done`() {
        reading.start(now)
        look(600, listOf(1), late = 17)
        assertEquals(180.0, told.sumOf { it.second }.toDouble(), 1.0)
        val before = told.size
        // Nothing is told while nothing is done, and all goes on with the next scroll or word typed.
        look(600, listOf(1))
        assertEquals(before, told.size)
        look(120, listOf(1), doing = "scrolled")
        reading.stop(now)
        assertEquals(120.0, told.drop(before).sumOf { it.second }.toDouble(), 1.0)
    }

    @Test
    fun `what was away in between doesn't count, and coming back is doing something`() {
        reading.start(now)
        look(30, listOf(1))
        reading.stop(now)
        now += 3_600_000
        reading.start(now)
        look(30, listOf(1))
        reading.stop(now)
        assertEquals(60, told.sumOf { it.second })
    }
}
