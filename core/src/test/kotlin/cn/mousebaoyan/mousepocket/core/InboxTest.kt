package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Test

private fun note(id: Long, type: String, thread: Int?, floor: Int = 1, read: Boolean = false, count: Int = 1) = Notification(
    id, type, Writer(1, "阿岚"), count, thread?.let { ThreadRef(it, "帖子 $it") }, FloorRef(id.toInt(), floor),
    read = read, created_at = id,
)

class InboxTest {
    @Test
    fun `what happened to a known program comes before its college`() {
        val moved = ClockMessage(1, "deadline_changed", "北辰大学 计算机学院「2027年夏令营通知」报名截止时间已变更", "改为 7月5日，原为 6月30日；依据通知「延期通知」", "/programs/7", listOf(7), 0, false)
        val program = Program(7, ProgramSchool("北辰大学"), ProgramCollege(3, "计算机学院"), "summer_camp", "", closes_at = 0, notice = NoticeRef("https://college.example/7"))
        assertEquals("北辰大学 报名截止时间已变更" to "计算机学院 夏令营：改为 7月5日，原为 6月30日", moved.told(program))
        assertEquals("北辰大学 计算机学院报名截止时间已变更", moved.told(null).first)
    }

    @Test
    fun `how much was left is only said on the day it came`() {
        val moved = ClockMessage(1, "deadline_changed", "", "改为 7月5日（还剩 3 天），原为 6月30日", "/programs/7", created_at = 0, seen = false)
        assertEquals("改为 7月5日（还剩 3 天），原为 6月30日", moved.told(null).second)
        assertEquals("改为 7月5日，原为 6月30日", moved.told(null, now = 86_400).second)
    }

    @Test
    fun `a thread's new ones are one line that opens at the earliest, someone asking first`() {
        val entries = inbox(
            listOf(note(9, "like", 1, floor = 3), note(8, "reply", 1, floor = 12), note(7, "watching", 1, floor = 10), note(5, "reply", 1, read = true), note(4, "level", null)),
            listOf(ClockMessage(6, "deadline_soon", "即将截止", link = "/programs/1", created_at = 6, seen = false)),
        )
        assertEquals(listOf("n9", "c6", "n5", "n4"), entries.map { it.key })
        val thread = entries[0] as Entry.OfThread
        assertEquals("reply", thread.first.type)
        assertEquals(3, thread.floor)
        assertEquals(listOf("n9", "n5"), entries.filter { it.fits(InboxFilter.ME) }.map { it.key })
        assertEquals(listOf("c6"), entries.filter { it.fits(InboxFilter.CLOCK) }.map { it.key })
        assertEquals(listOf("n4"), entries.filter { it.fits(InboxFilter.OTHER) }.map { it.key })
    }

    @Test
    fun `what happened is said to whom it happened`() {
        assertEquals("阿岚等 3 人 赞了你", note(1, "like", 1, count = 3).said())
        assertEquals("你的帖子有 2 条新回复", note(1, "thread_reply", 1, count = 2).said())
        assertEquals("阿岚 回复了你", note(1, "reply", 1).said())
    }
}
