package cn.mousebaoyan.mousepocket.core

import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumTest {
    @Test
    fun `moderators and up aren't held by levels`() {
        assertEquals(listOf(true, false, true), listOf(Me(1, "阿岚", role = "admin"), Me(1, "阿岚", level = 1), Me(1, "阿岚", level = 2)).map { it.reaches(2) })
    }

    @Test
    fun `a name turns nothing round that comes after it`() {
        val writer = ApiJson.decodeFromString<Writer>("""{"display_name": "小满\u2067(\u202E"}""")
        assertEquals("小满(", writer.display_name)
    }

    @Test
    fun `a poll half written is sent whole`() {
        val poll = Draft(kind = "poll", poll = DraftPoll(options = listOf("A", ""), multiple = true)).toSave()["poll"]!!.jsonObject
        assertEquals(setOf("options", "multiple", "max_choices", "anonymous", "results", "days", "closes_at"), poll.keys)
        assertEquals(JsonNull, poll["max_choices"])
        assertEquals(JsonPrimitive(false), poll["anonymous"])
    }

    @Test
    fun `a reply has nothing of a thread`() {
        val reply = Draft(thread_id = 5, body = "不卡", reply_to = DraftReplyTo(9, 3, "阿岚")).toSave()
        assertEquals(JsonObject(mapOf("body" to JsonPrimitive("不卡"), "author_anonymous" to JsonPrimitive(false), "reply_to_id" to JsonPrimitive(9))), reply)
    }

    @Test
    fun `of two versions neither loses anything, nor its anonymity`() {
        val phone = Draft(title = "能去吗", body = "rk3")
        val computer = Draft(title = "北辰大学能去吗", body = "有国奖", kind = "poll", poll = DraftPoll(options = listOf("能", "不能")), author_anonymous = true)
        val both = phone.with(computer, before = null)
        assertEquals("能去吗" to "北辰大学能去吗\n\n有国奖\n\nrk3", both.title to both.body)
        assertEquals("poll" to listOf("能", "不能"), both.kind to both.poll?.options)
        assertTrue(both.author_anonymous)
        assertEquals("rk3，有国奖", Draft(body = "rk3").with(Draft(body = "rk3，有国奖"), before = null).body)
    }

    @Test
    fun `what only one of them changed is as that one has it`() {
        val before = Draft(title = "能去吗", board = "qa", body = "rk3，有国奖", tags = listOf("定位"), author_anonymous = true)
        val phone = before.copy(title = "北辰大学能去吗", body = "rk3/60，有国奖", author_anonymous = false)
        val computer = before.copy(board = "experience", tags = emptyList(), kind = "poll", poll = DraftPoll(options = listOf("能", "不能")))
        assertEquals(computer.copy(title = "北辰大学能去吗", body = "rk3/60，有国奖", author_anonymous = false), phone.with(computer, before.toSave()))
        assertEquals("rk3，有国奖，过六级\n\nrk3/60，有国奖", phone.with(computer.copy(body = "rk3，有国奖，过六级"), before.toSave()).body)
    }

    @Test
    fun `of what has parts each is as whoever changed it has it, and what both changed stays twice`() {
        val before = Draft(kind = "poll", poll = DraftPoll(options = listOf("能", "不能"), days = 3))
        fun of(vararg options: String, multiple: Boolean = false) = before.copy(poll = DraftPoll(options = options.toList(), multiple = multiple, days = 3))
        assertEquals(of("能去", "难", multiple = true), of("能去", "不能").with(of("能", "难", multiple = true), before.toSave()))
        assertEquals(listOf("能", "不去", "也许"), of("能", "不能", "也许").with(of("能", "不去"), before.toSave()).poll?.options)
        assertEquals(listOf("能去"), of("能去", "不能").with(of("能"), before.toSave()).poll?.options)
        assertEquals(listOf("能吧", "不能", "能去"), of("能去", "不能").with(of("能吧", "不能"), before.toSave()).poll?.options)
        assertEquals(listOf("能", "难", "不能"), of("能", "不能").with(of("能", "难"), before = null).poll?.options)
        fun asked(vararg fields: Pair<String, String>) = Draft(positioning = DraftPositioning(mapOf(*fields)))
        assertEquals(mapOf("rank" to "3/120", "english" to "六级"), asked("rank" to "3/120").with(asked("rank" to "", "english" to "六级"), before = null).positioning?.fields)
    }

    @Test
    fun `a background alone is something written`() {
        assertTrue(Draft(kind = "positioning", positioning = DraftPositioning(mapOf("school" to ""))).isEmpty)
        assertFalse(Draft(kind = "positioning", positioning = DraftPositioning(mapOf("school" to "北辰大学"))).isEmpty)
    }

    @Test
    fun `a picture is sent no larger than the forum keeps it`() {
        fun sent(width: Int, height: Int) = keptScale(width, height).let { listOf((width * it).roundToInt(), (height * it).roundToInt()) }
        assertEquals(listOf(1080, 2400), sent(1080, 2400))
        assertEquals(listOf(2048, 1536), sent(4000, 3000))
        assertEquals(listOf(1080, 8000), sent(1440, 10667))
        assertEquals(listOf(885, 16383), sent(1080, 20000))
    }

    @Test
    fun `a day with nothing new yet goes on with the one before`() {
        fun begun(id: Int, day: Int, hour: Int, replies: Int = 0, vararg tags: String) =
            Thread(id, BoardRef("ask", "保研问答", "#2B7A6B"), title = "帖子 $id", tags = tags.toList(), reply_count = replies, created_at = LocalDate.of(2026, 7, day).unix() + hour * 3600)
        fun List<Thread>.since(day: Int, hour: Int) = newest(LocalDate.of(2026, 7, day).unix() + hour * 3600, setOf("北辰大学")).map { it.id }
        val before = listOf(begun(1, 7, 9, 30), begun(2, 8, 10, 4), begun(3, 8, 12, 9), begun(4, 8, 15, 1, "北辰大学"), begun(5, 8, 20), begun(6, 8, 22, 2))
        assertEquals("nothing today", listOf(4, 3, 2, 6, 5), before.since(8, 23))
        assertEquals("the day comes before how much goes on", listOf(7, 4, 3, 2, 6, 5), (before + begun(7, 9, 8)).since(8, 23))
        val busy = before + (7..11).map { begun(it, 9, 8, it) }
        assertEquals("enough today, and what came since the last time", listOf(11, 10, 9, 8, 7, 6), busy.since(8, 21))
        assertEquals("away for days, nothing is missed", listOf(11, 10, 9, 8, 7, 4, 3, 2, 6, 5, 1), busy.since(7, 0))
        assertEquals("few in a day, on to the one before that", listOf(5, 2, 1), listOf(begun(1, 6, 9), begun(2, 6, 10, 3), begun(5, 8, 9)).since(8, 23))
    }
}
