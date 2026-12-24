package cn.mousebaoyan.mousepocket.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What people read is written one way (AGENTS.md「文案」, docs/experience.md §17.1). */
class CopyTest {
    private val root = File(System.getProperty("user.dir")).parentFile
    private val comment = Regex("""/\*.*?\*/|(?<=^|\s)//[^\n]*""", RegexOption.DOT_MATCHES_ALL)

    @Test
    fun `no text has a word the rules leave out, an exclamation mark, or a full stop at its end`() {
        val words = listOf("AGENTS.md", "docs/experience.md").flatMap { file ->
            File(root, file).readText().substringAfter("| 写成 | 不写 |\n").substringBefore("\n\n").lines().drop(1)
        }.flatMap { row -> row.split("|")[2].split("、") }.map { it.trim() }
        assertTrue("both tables were found", words.containsAll(listOf("没", "上岸")))
        val ruledOut = Regex(words.joinToString("|", transform = Regex::escape) + """|\p{IsHan}(！|。(?=["<]))""")
        val wrong = listOf("app/src/main/kotlin", "app/src/main/res/values", "core/src/main/kotlin", "releases.json").flatMap { File(root, it).walk().filter(File::isFile) }.flatMap { file ->
            // Outside its comments the code has Chinese only in what it says.
            val said = comment.replace(file.readText()) { it.value.filter { c -> c == '\n' } }
            said.lines().mapIndexedNotNull { i, line -> ruledOut.find(line)?.let { "${file.name}:${i + 1} ${it.value}" } }
        }
        assertEquals(emptyList<String>(), wrong)
    }
}
