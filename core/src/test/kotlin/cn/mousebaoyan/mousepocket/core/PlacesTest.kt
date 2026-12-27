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
    fun `a short name two schools have is neither's own, though either may be meant by it`() {
        val east = school("东岭大学", "岭大", "ELU")
        val west = school("西岭大学", "岭大", "西大", "WLU")
        val both = places(listOf(east, west), emptyList())
        assertEquals(listOf("东岭", "西大"), both.map { both.brief(it.name) })
        assertEquals(emptyList<Experience>(), both[0].experiences(listOf(Experience("/a", "a", "", "", target = "岭大软件学院"))))
        assertEquals(both, both.mentioned("岭大夏令营"))
    }

    @Test
    fun `a school is told from another whose name has its own inside`() {
        val hill = school("山岭大学", "山大")
        val ridge = school("岭南理工大学", "岭大", "NEU")
        val tech = school("理工大学", "理工")
        val some = places(listOf(ridge, tech, hill), emptyList())
        fun named(title: String) = some.mentioned(title).map { it.name }
        assertEquals(listOf("山岭大学"), named("山岭大学软件学院夏令营"))
        assertEquals(listOf("岭南理工大学"), named("岭南理工大学怎么样"))
        assertEquals(listOf("山岭大学", "理工大学", "岭南理工大学"), named("山大、理工和岭大怎么选"))
        assertEquals(listOf("岭南理工大学"), named("想去 neu 做 neural network"))
        assertEquals(emptyList<String>(), named("Neural network 方向"))
    }

    @Test
    fun `a name begun or written short brings up whole ones, but not one that is whole already`() {
        assertEquals(listOf("北辰大学", "北辰理工大学"), all.meant("北辰"))
        assertEquals(listOf("北辰大学"), all.meant("ncu"))
        assertEquals(emptyList<String>(), all.meant("云麓大学"))
        assertEquals(emptyList<String>(), all.meant(" "))
        assertEquals("中国科学院大\u2060学", unbroken("中国科学院大学"))
    }

    @Test
    fun `what the forum calls a school counts too`() {
        val known = listOf(tag("北辰大学").copy(short_names = listOf("贝壳", "ncu")), tag("云麓大学").copy(short_names = listOf("云麓", "YLU")))
        val some = places(listOf(river), known)
        assertEquals(listOf("北辰大学", "北辰", "NCU", "贝壳"), some[0].names)
        assertEquals(listOf("北辰大学", "北辰", "NCU"), some[0].own)
        assertEquals(listOf("云麓大学", "北辰大学"), some.mentioned("ylu 和贝壳怎么选").map { it.name })
        assertEquals(listOf("云麓大学"), known.filter { it.goesBy("ylu") }.map { it.name })
        assertEquals(listOf("云麓大学"), known.filter { it.goesBy("麓大") }.map { it.name })
    }

    @Test
    fun `what was looked for is marked, a Latin word only where it stands by itself`() {
        fun marked(text: String, vararg words: String) = text.marks(words.toList()).map { text.substring(it) }
        assertEquals(listOf("北辰大学", "北辰", "NCU"), marked("北辰大学（北辰，NCU）", "北辰大学", "ncu", "北辰"))
        assertEquals(listOf("hit"), marked("white 和hit的", "hit"))
        assertEquals(listOf("C++"), marked("用 C++ 写", "c++"))
        assertEquals(emptyList<String>(), marked("北辰大学"))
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
