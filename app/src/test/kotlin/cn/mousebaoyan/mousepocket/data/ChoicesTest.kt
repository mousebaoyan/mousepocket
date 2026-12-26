package cn.mousebaoyan.mousepocket.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 今天 says that the phone keeps ending the live connection only where that is so, and once. */
class ChoicesTest {
    private fun Choices.found(ended: Boolean, times: Int = 1) = (1..times).fold(this) { choices, _ -> choices.looked(ended) }
    private fun Choices.opened() = countAnew()

    @Test
    fun `swiping the app away many times a day is not the phone's doing`() {
        // As on a phone that leaves it closed then: opened, swiped away, and found ended a quarter of an hour later.
        val day = (1..10).fold(Choices()) { choices, _ -> choices.opened().found(ended = true) }
        assertFalse(day.cutOften)
    }

    @Test
    fun `ended now and then over months it is nothing to tell of`() {
        val months = (1..100).fold(Choices()) { choices, _ -> choices.found(ended = true, times = 2).found(ended = false, times = 50) }
        assertFalse(months.cutOften)
    }

    @Test
    fun `a night of it is told of until someone answers, and never again`() {
        val morning = Choices().found(ended = true, times = 30).found(ended = false).opened()
        assertTrue(morning.cutOften)
        val answered = morning.copy(offeredGuide = true)
        assertFalse(answered.cutOften)
        assertFalse(answered.found(ended = true, times = 30).opened().cutOften)
    }
}
