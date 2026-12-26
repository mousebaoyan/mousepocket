package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CoinsTest {
    private fun entry(day: Int, reason: String, amount: Int = 2, thread: Int? = null) = CoinEntry(amount, reason, "2026-12-%02d".format(day), day * 100L, thread?.let { ThreadRef(it, "帖子") })

    private fun told(lines: List<CoinLine>) = lines.map { line -> listOfNotNull(line.day.takeLast(2), line.since?.takeLast(2), line.entries.joinToString("+") { it.reason }, "${line.amount}").joinToString(" ") }

    @Test
    fun `a day's routine is one line, and what was done with it another`() {
        val lines = coinLines(listOf(entry(12, "question", -1, thread = 7), entry(12, "liked", 3), entry(12, "check_in")))
        assertEquals(listOf("12 check_in+liked 5", "12 question -1"), told(lines))
        assertEquals(listOf(true, false), lines.map { it.first })
    }

    @Test
    fun `two of a second are told apart by their threads`() {
        assertEquals(2, coinLines(listOf(entry(12, "question", -1, thread = 7), entry(12, "question", -1, thread = 8))).map { it.key }.distinct().size)
    }

    @Test
    fun `days one only came by on are one line, up to a day with more`() {
        val all = listOf(entry(9, "check_in"), entry(8, "check_in"), entry(6, "check_in"), entry(5, "liked", 1), entry(5, "check_in"), entry(4, "check_in"), entry(3, "check_in"), entry(3, "accepted", 10))
        assertEquals(listOf("09 06 check_in+check_in+check_in 6", "05 check_in+liked 3", "04 check_in 2", "03 check_in 2", "03 accepted 10"), told(coinLines(all)))
        assertEquals("looked at by themselves they are a line each", 3, coinLines(all.take(3), together = false).size)
    }
}
