package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

private fun at(text: String) = LocalDateTime.parse(text).unix()

class TimesTest {
    @Test
    fun `a deadline errs early, as 鼠钟 has it`() {
        assertEquals(at("2027-06-30T17:00"), TimeValue("2027-06-30", "17:00").deadline())
        assertEquals(at("2027-07-01T00:00"), TimeValue("2027-06-30", "24:00").deadline())
        assertEquals(at("2027-07-01T00:00"), TimeValue("2027-06-30").deadline())
        assertEquals(at("2027-06-30T00:00"), TimeValue("2027-06-30", mark = "before").deadline())
        assertEquals(at("2027-06-21T00:00"), TimeValue(month = "2027-06", part = "late").deadline())
        assertEquals(LocalDate.parse("2027-06-29"), TimeValue("2027-06-30", mark = "about").deadlineDay)
        assertEquals(LocalDate.parse("2027-06-30"), TimeValue("2027-06-30", "24:00").deadlineDay)
    }

    @Test
    fun `times read as the notice wrote them`() {
        assertEquals("6月30日 17:00", TimeValue("2027-06-30", "17:00").text(2027))
        assertEquals("2028年1月5日前", TimeValue("2028-01-05", mark = "before").text(2027))
        assertEquals("7月上旬", TimeValue(month = "2027-07", part = "early").text(2027))
        assertEquals("7月10日 至 7月12日", Window(TimeValue("2027-07-10"), TimeValue("2027-07-12")).text(2027))
        assertEquals("2026年7月10日 至 7月12日", Window(TimeValue("2026-07-10"), TimeValue("2026-07-12")).text(2027))
        assertEquals("2026年12月30日 至 2027年1月2日", Window(TimeValue("2026-12-30"), TimeValue("2027-01-02")).text(2027))
        assertEquals("7月10日 15:10 至 16:50", Window(TimeValue("2027-07-10", "15:10"), TimeValue("2027-07-10", "16:50")).text(2027))
        assertEquals("7月10日 15:10 至 7月10日", Window(TimeValue("2027-07-10", "15:10"), TimeValue("2027-07-10")).text(2027))
    }

    @Test
    fun `part of a month ends where the next starts`() {
        assertEquals(LocalDate.parse("2027-07-10"), TimeValue(month = "2027-07", part = "early").lastDay)
        assertEquals(LocalDate.parse("2027-02-28"), TimeValue(month = "2027-02", part = "late").lastDay)
    }

    @Test
    fun `how long ago and how long until`() {
        val now = at("2027-06-27T09:12")
        assertEquals("9:05", ago(at("2027-06-27T09:05"), now + 3600))
        assertEquals("7 分钟前", ago(at("2027-06-27T09:05"), now))
        assertEquals("昨天", ago(at("2027-06-26T23:59"), now))
        assertEquals("昨天 23:05", moment(at("2027-06-26T23:05"), now))
        assertEquals("7 小时 48 分", timeLeft(at("2027-06-27T17:00"), now))
        assertEquals("1 天 22 小时", timeLeft(at("2027-06-29T07:30"), now))
        assertEquals("3 天", timeLeft(at("2027-06-30T17:00"), now))
        assertEquals("25 天", timeLeft(at("2027-07-22T08:00"), now))
        assertEquals("今天 17:00", TimeValue("2027-06-27", "17:00").near(now.beijingDay()))
        assertEquals("明天", TimeValue("2027-06-28").near(now.beijingDay()))
        assertEquals("6月30日", TimeValue("2027-06-30").near(now.beijingDay()))
        assertEquals("还有 3 天", daysAway(LocalDate.parse("2027-06-30"), LocalDate.parse("2027-06-27")))
    }

    @Test
    fun `November starts the next cohort`() {
        assertEquals(2027, currentCohort(at("2026-10-31T23:59")))
        assertEquals(2028, currentCohort(at("2026-11-01T00:00")))
    }

    @Test
    fun `the calendar's phase runs until the next`() {
        val phases = listOf("start" to "01-01", "camp" to "05-01", "next" to "10-21").map { (id, start) -> Phase(id, id, start, "", "") }
        val home = HomeContent(phases, listOf(Milestone("2026-09-18", "推免系统开放注册")))
        assertEquals("camp", home.phaseOn(LocalDate.parse("2026-10-20"))?.id)
        assertEquals("next", home.phaseOn(LocalDate.parse("2026-12-23"))?.id)
        assertEquals("推免系统开放注册", home.nextMilestone(LocalDate.parse("2026-09-10"))?.label)
        assertEquals(null, home.nextMilestone(LocalDate.parse("2026-09-19")))
    }
}
