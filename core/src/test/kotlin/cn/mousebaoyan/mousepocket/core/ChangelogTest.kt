package cn.mousebaoyan.mousepocket.core

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {
    private val root = File(System.getProperty("user.dir")).parentFile
    private val text = root.resolve("CHANGELOG.md").readText()

    @Test
    fun `what isn't released yet is left out, and several versions are told as one`() {
        val versions = changelog(
            """
            ## 未发布
            ### 新功能
            #### 提醒
            - 还没有发布的
            ## 0.2.0 · 2027-01-02
            ### 修复
            #### 讨论
            - 修复甲
            ### 新功能
            #### 提醒
            - 新增乙
            ## 0.1.9 · 2027-01-01
            ### 新功能
            #### 今天
            - 新增丙
            """.trimIndent(),
        )
        assertEquals(listOf("0.2.0" to LocalDate.of(2027, 1, 2), "0.1.9" to LocalDate.of(2027, 1, 1)), versions.map { it.name to it.day })
        val told = versions.together().map { (change, parts) -> change.label to parts.map { (about, notes) -> about to notes.map { "${it.first.text} ${it.second.name}" } } }
        assertEquals(listOf("新功能" to listOf("今天" to listOf("新增丙 0.1.9"), "提醒" to listOf("新增乙 0.2.0")), "修复" to listOf("讨论" to listOf("修复甲 0.2.0"))), told)
    }

    @Test
    fun `the changelog is one the app can tell`() {
        val versions = changelog(text)
        val gradle = root.resolve("app/build.gradle.kts").readText()
        // The app counts versions back from its own by their place in the list.
        assertEquals("one section for each version", Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt(), versions.size)
        assertEquals("the newest is the one being built", Regex("versionName = \"(.+)\"").find(gradle)!!.groupValues[1], versions.first().name)
        assertEquals(versions.sortedByDescending { it.day }.map { it.name }, versions.map { it.name })
        for (version in versions) {
            assertTrue("${version.name} says nothing", version.notes.isNotEmpty())
            assertEquals("parts of ${version.name} the app has no such name for", emptyList<String>(), version.notes.map { it.about }.filter { it !in AREAS })
            assertEquals("ends without a mark in ${version.name}", emptyList<String>(), version.notes.map { it.text }.filter { it.last() in "。.！" })
            assertTrue("what was mended in ${version.name} says so", version.notes.filter { it.change == Change.FIXED }.all { it.text.startsWith("修复") })
        }
    }
}
