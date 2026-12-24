package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private var ids = 0

private fun school(name: String, vararg short: String, colleges: List<String> = listOf("计算机学院")) =
    School(++ids, name, short.toList(), colleges = colleges.map { College(++ids, it) })

private fun tag(name: String, threads: Int = 1, kind: String = "school") = Tag(++ids, name, kind, threads)

private fun program(school: School, kind: String, closes: Long) = Program(
    ++ids, ProgramSchool(school.name, school.short_names), school.colleges[0].let { ProgramCollege(it.id, it.name) },
    kind, "关于举办活动的通知", closes_at = closes, notice = NoticeRef("https://college.example"),
)

class PlacesTest {
    private val river = school("北辰大学", "北辰", "NCU")
    private val lake = school("北辰理工大学", "北理")
    private val institutes = school("中国科学院大学", "国科大", colleges = listOf("信息工程研究所"))
    private val tags = listOf(
        tag("北辰大学", 5), tag("北辰大学软件学院", 9), tag("北辰理工大学"),
        tag("中国科学院信息工程研究所"), tag("中国科学院大学"), tag("云麓大学"), tag("套磁", kind = "topic"),
    )
    private val all = places(listOf(river, lake, institutes), tags)

    @Test
    fun `a school has the tags for its parts, and those only the forum knows stand by themselves`() {
        assertEquals(listOf("北辰大学", "北辰大学软件学院"), all[0].tags.map { it.name })
        assertEquals("软件学院", all[0].partOf(all[0].tags[1]))
        assertEquals(listOf("北辰理工大学"), all[1].tags.map { it.name })
        assertEquals("中国科学院大学", all[2].tag?.name)
        assertEquals("信息工程研究所", all[2].partOf(all[2].tags[1]))
        assertEquals("云麓大学", all[3].name)
        assertNull(all[3].school)
    }

    @Test
    fun `experiences go by where people went, short names too`() {
        val went = listOf("北辰大学软件学院", "国科大信工所", "北理计算机").map { Experience("/$it", it, "", "", target = it) }
        assertEquals(listOf("北辰大学软件学院"), all[0].experiences(went).map { it.title })
        assertEquals(listOf("国科大信工所"), all[2].experiences(went).map { it.title })
    }

    @Test
    fun `every word is found somewhere, the closest first and what is over last`() {
        val over = program(river, "summer_camp", 10)
        val open = program(river, "summer_camp", 200)
        val other = program(river, "winter_camp", 150)
        fun search(query: String) = find(query, all, listOf(over, open, other), tags, emptyList(), now = 100)
        assertEquals(listOf(open, over), search("北辰 夏令营").programs)
        assertEquals(emptyList<Place>(), search("北辰 夏令营").places)
        assertEquals(listOf("北辰大学", "北辰理工大学"), search("北辰").places.map { it.name })
        assertEquals("信息工程研究所", search("信息工程").colleges.single().second.name)
        assertEquals(listOf("套磁"), search("套磁").tags.map { it.name })
    }
}
