package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeriodTest {
    private val today = LocalDate.of(2026, 12, 25)

    @Test
    fun `the last days count today, and go on to now`() {
        val week = Period(last = 7).on(today)
        assertEquals(Between(LocalDate.of(2026, 12, 19).unix(), null), week)
        assertEquals(today.unix(), Period(last = 1).on(today).since)
        assertTrue(LocalDate.of(2026, 12, 19).unix() in week)
        assertFalse(LocalDate.of(2026, 12, 19).unix() - 1 in week)
        assertNotEquals("what is asked for changes with the day", week, Period(last = 7).on(today.plusDays(1)))
    }

    @Test
    fun `days of one's own have both ends in`() {
        val some = Period(from = "2026-12-01", to = "2026-12-10")
        assertEquals(Between(LocalDate.of(2026, 12, 1).unix(), LocalDate.of(2026, 12, 11).unix()), some.on(today))
        assertTrue(LocalDate.of(2026, 12, 10).atTime(23, 59).unix() in some.on(today))
        assertFalse(LocalDate.of(2026, 12, 11).unix() in some.on(today))
        assertEquals("12月1日 至 12月10日", some.label(2026))
        assertEquals("2026年12月1日", Period(from = "2026-12-01", to = "2026-12-01").label(2027))
    }

    @Test
    fun `without either it is all there are`() {
        assertEquals(Between.ALL, Period.ALL.on(today))
        assertEquals(listOf("全部时间", "今天", "最近 7 天", "最近 30 天"), Period.USUAL.map { it.label(2026) })
    }
}
