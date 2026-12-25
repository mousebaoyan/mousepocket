package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

private fun at(text: String) = LocalDateTime.parse(text).unix()

private val NOW = at("2027-06-20T10:00")

private fun day(date: String, time: String? = null, mark: String? = null) = TimeValue(date = date, time = time, mark = mark)

private var ids = 0

private fun planned(
    stage: Stage,
    end: TimeValue? = null,
    start: TimeValue? = null,
    fields: Map<String, String> = emptyMap(),
): Planned {
    val id = ++ids
    val school = ProgramSchool("北辰大学")
    val college = ProgramCollege(id, "计算机学院")
    val notice = NoticeRef("https://college.example/$id")
    val program = Program(
        id, school, college, "summer_camp", "夏令营",
        apply = Apply(start, end), apply_deadline = end?.deadline(), closes_at = end?.deadline() ?: 0, notice = notice,
    )
    val detail = ProgramDetail(
        id, school, college, 2028, "summer_camp", "夏令营", closes_at = program.closes_at, notice = notice,
        fields = buildList {
            end?.let { add(ProgramField("apply:end", "报名截止", ApiJson.encodeToJsonElement(TimeValue.serializer(), it))) }
            fields.forEach { (key, value) ->
                add(ProgramField(key, key.removePrefix("dates:"), ApiJson.decodeFromString<JsonElement>(value)))
            }
        },
    )
    return Planned(program, stage.key, detail = detail)
}

private fun event(start: String, end: String) =
    mapOf("event:start" to """{"date":"$start"}""", "event:end" to """{"date":"$end"}""")

class PlanTest {
    @Test
    fun `a deadline rings three days before, on the day and three hours before`() {
        val alarms = alarmsFor(planned(Stage.WANT, day("2027-06-30", "17:00")), NOW, Rings())
        assertEquals(
            listOf(at("2027-06-27T09:00"), at("2027-06-30T09:00"), at("2027-06-30T14:00")),
            alarms.map { it.at },
        )
    }

    @Test
    fun `three hours before at night becomes the evening before`() {
        fun last(end: TimeValue) = alarmsFor(planned(Stage.WANT, end), NOW, Rings()).last().at
        // 7:00 is too early.
        assertEquals(listOf(at("2027-06-27T09:00"), at("2027-06-30T09:00"), at("2027-06-29T20:00")), alarmsFor(planned(Stage.WANT, day("2027-06-30", "10:00")), NOW, Rings()).map { it.at })
        // 23:00 the day before.
        assertEquals(at("2027-06-29T20:00"), last(day("2027-06-30", "02:00")))
        // To the end of the day: 21:00 is fine.
        assertEquals(at("2027-06-30T21:00"), last(day("2027-06-30")))
        assertEquals(at("2027-06-30T21:00"), last(day("2027-06-30", "24:00")))
    }

    @Test
    fun `「前」 counts from the day before, and what has passed is left out`() {
        val alarms = alarmsFor(planned(Stage.WANT, day("2027-06-22", mark = "before")), NOW, Rings())
        assertEquals(listOf(at("2027-06-21T09:00"), at("2027-06-21T21:00")), alarms.map { it.at })
        assertEquals(emptyList<Alarm>(), alarmsFor(planned(Stage.WANT, day("2027-06-19")), NOW, Rings()))
        assertEquals(emptyList<Alarm>(), alarmsFor(planned(Stage.WANT), NOW, Rings()))
    }

    @Test
    fun `once applied it rings for what follows instead`() {
        val applied = planned(
            Stage.APPLIED, day("2027-06-30", "17:00"),
            fields = event("2027-07-10", "2027-07-12") + mapOf(
                "dates:资格审核" to """{"start":{"date":"2027-07-01"},"end":{"date":"2027-07-03"}}""",
                "dates:公布名单" to """{"end":{"month":"2027-07","part":"early"}}""",
                "dates:报名时间" to """{"start":{"date":"2027-06-10"},"end":{"date":"2027-06-30"}}""",
                "dates:推免服务系统报名" to """{"start":{"date":"2027-09-28"}}""",
            ),
        )
        assertEquals(
            listOf(
                "活动开始" to at("2027-07-09T20:00"), "资格审核开始" to at("2027-06-30T20:00"), "资格审核结束" to at("2027-07-02T20:00"),
                "推免服务系统报名" to at("2027-09-27T20:00"),
            ),
            alarmsFor(applied, NOW, Rings()).map { it.moment?.label to it.at },
        )
        assertEquals("资格审核开始", applied.next(NOW)?.label)
        assertEquals("报名截止", applied.copy(stageKey = "want").next(NOW)?.label)
        assertNull(applied.copy(stageKey = "gave_up").next(NOW))
    }

    @Test
    fun `it rings as long ahead as was chosen`() {
        val want = planned(Stage.WANT, day("2027-06-30", "17:00"))
        assertEquals(
            listOf(at("2027-06-23T09:00"), at("2027-06-29T09:00"), at("2027-06-30T16:00")),
            alarmsFor(want, NOW, Rings(deadline = setOf(Ahead.LAST, Ahead.WEEK, Ahead.EVE))).map { it.at },
        )
        assertEquals("nothing was chosen", emptyList<Alarm>(), alarmsFor(want, NOW, Rings(deadline = emptySet())))
        val applied = planned(Stage.APPLIED, fields = event("2027-07-10", "2027-07-12"))
        assertEquals(
            listOf("event:start:3d" to at("2027-07-07T20:00"), "event:start" to at("2027-07-09T20:00"), "event:start:day" to at("2027-07-10T08:00")),
            alarmsFor(applied, NOW, Rings(event = Rings.EVENT.toSet())).map { it.key.substringAfter(':') to it.at },
        )
    }

    @Test
    fun `it can be put off to a time before it is over`() {
        assertEquals(listOf("15 分钟后", "30 分钟后", "1 小时后", "3 小时后", "今晚 20:00", "明天 9:00"), laters(NOW, null).map { it.first })
        assertEquals("closes at noon", listOf("15 分钟后", "30 分钟后", "1 小时后"), laters(NOW, at("2027-06-20T12:00")).map { it.first })
        assertEquals("in the evening the evening is past", listOf("15 分钟后", "30 分钟后", "1 小时后", "3 小时后", "明天 9:00"), laters(at("2027-06-20T20:00"), null).map { it.first })
        assertEquals("too late", emptyList<Any>(), laters(NOW, NOW + 900))
    }

    @Test
    fun `a deadline nobody saw to rings again, three times at most`() {
        var (due, left) = echoed(emptyList(), setOf(7), NOW, every = 10)
        assertEquals(emptyList<Int>() to listOf(Echo(7, NOW + 600, 3)), due to left)
        assertEquals("not yet", emptyList<Int>() to left, echoed(left, emptySet(), NOW + 599, 10))
        val rang = generateSequence(NOW + 600) { it + 600 }.take(5).count { now ->
            echoed(left, emptySet(), now, 10).also { left = it.second }.first == listOf(7)
        }
        assertEquals(3, rang)
        assertEquals("rung by its next alarm it starts anew", listOf(Echo(7, NOW + 600, 3)), echoed(listOf(Echo(7, NOW, 1)), setOf(7), NOW, 10).second)
        assertEquals("turned off meanwhile", emptyList<Int>() to emptyList<Echo>(), echoed(listOf(Echo(7, NOW, 1)), setOf(8), NOW, 0))
    }

    @Test
    fun `once its time has come and gone it is asked how it went`() {
        assertNull(planned(Stage.WANT, day("2027-06-20", "17:00")).unsettled(NOW))
        assertNull("no deadline was given", planned(Stage.WANT).unsettled(NOW))
        assertEquals(Unsettled.APPLYING, planned(Stage.WANT, day("2027-06-20", "09:00")).unsettled(NOW))
        val fields = event("2027-06-19", "2027-06-21")
        assertEquals(Unsettled.COMING, planned(Stage.APPLIED, day("2027-06-01"), fields = fields).unsettled(NOW))
        assertNull("still going on", planned(Stage.ADMITTED, fields = fields).unsettled(NOW))
        assertEquals(Unsettled.RESULT, planned(Stage.ADMITTED, fields = fields).unsettled(at("2027-06-22T00:00")))
        assertNull(planned(Stage.EXCELLENT, fields = fields).unsettled(at("2027-06-30T00:00")))
    }

    @Test
    fun `a time added by hand rings while what it is about still matters`() {
        val wanted = planned(Stage.WANT, day("2027-06-30", "17:00"), fields = event("2027-07-10", "2027-07-12") + mapOf("apply:start" to """{"date":"2027-06-25"}"""))
        val id = wanted.program.id
        val extra = listOf(
            ExtraAlarm(id, at("2027-06-24T10:00"), OPENING), ExtraAlarm(id, at("2027-06-25T10:00"), DEADLINE), ExtraAlarm(id, at("2027-06-26T10:00"), "event:start"),
            ExtraAlarm(id, at("2027-06-27T10:00"), "dates:取消了的:start"), ExtraAlarm(id, at("2027-06-28T10:00")), ExtraAlarm(id + 1, at("2027-06-28T10:00")),
        )
        fun labels(planned: Planned) = extrasFor(planned, extra, NOW).map { it.moment?.label }
        assertEquals(listOf("报名开始", "报名截止", "活动开始", null), labels(wanted))
        assertEquals(listOf("活动开始", null), labels(wanted.copy(stageKey = "applied")))
        assertEquals(emptyList<String?>(), labels(wanted.copy(stageKey = "gave_up")))
        // Nothing has a time yet: still to be told of the deadline, whenever that is.
        val bare = planned(Stage.WANT)
        assertEquals(listOf<String?>(null), extrasFor(bare, listOf(ExtraAlarm(bare.program.id, at("2027-06-25T10:00"), DEADLINE)), NOW).map { it.moment?.label })
    }

    @Test
    fun `what is over within a day is one thing`() {
        val camp = planned(Stage.APPLIED, fields = mapOf("event:start" to """{"date":"2027-07-10","time":"09:30"}""", "event:end" to """{"date":"2027-07-10","time":"17:00"}"""))
        assertEquals(listOf("活动" to at("2027-07-10T09:30")), camp.dates.map { it.label to it.at })
    }

    @Test
    fun `a day without an hour lasts till it is over`() {
        val camp = planned(Stage.APPLIED, fields = mapOf("event:start" to """{"date":"2027-07-10"}"""))
        assertEquals("活动", camp.next(at("2027-07-10T09:00"))?.label)
        assertNull(camp.next(at("2027-07-11T00:00")))
    }

    @Test
    fun `events on the same days clash, once applied to`() {
        val one = planned(Stage.ADMITTED, fields = event("2027-07-10", "2027-07-12"))
        val two = planned(Stage.APPLIED, fields = event("2027-07-11", "2027-07-15"))
        val vague = planned(Stage.APPLIED, fields = mapOf("event:start" to """{"month":"2027-07","part":"mid"}"""))
        val wanted = planned(Stage.WANT, fields = event("2027-07-10", "2027-07-12"))
        val found = clashes(listOf(one, two, vague, wanted))
        assertEquals(listOf(Clash(two.program, 2, maybe = false), Clash(vague.program, 2, maybe = true)), found[one.program.id])
        assertNull(found[wanted.program.id])
    }

    @Test
    fun `the plan goes by what comes next, what is over last`() {
        val soon = planned(Stage.WANT, day("2027-06-21"))
        val later = planned(Stage.WANT, day("2027-06-25"))
        val open = planned(Stage.APPLIED)
        val over = planned(Stage.FAILED, day("2027-06-20"))
        assertEquals(listOf(soon, later, open, over), listOf(over, open, later, soon).inOrder(NOW))
    }
}
