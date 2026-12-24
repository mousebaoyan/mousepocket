package cn.mousebaoyan.mousepocket.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** What of the app's looks can be told from its code (docs/experience.md §14). */
class LooksTest {
    private val sources = File(File(System.getProperty("user.dir")).parentFile, "app/src/main/kotlin").walk().filter { it.extension == "kt" }.toList()

    /** A press lights up what is pressed: a whole row, or the shape of what isn't one. Without either it is a square with nothing around it. */
    @Test
    fun `what can be pressed is a row or has a shape`() {
        val press = Regex("""\.(?:clickable|combinedClickable|toggleable|selectable)\s*[({]""")
        val bare = sources.flatMap { file ->
            val code = file.readText()
            press.findAll(code).filter { found ->
                // Its line, with those before it that it goes on from.
                var from = code.lastIndexOf('\n', found.range.first)
                while (code.substring(from + 1).trimStart().startsWith(".")) from = code.lastIndexOf('\n', from - 1)
                val chain = code.substring(from, found.range.first)
                val arguments = code.substring(found.range.last, minOf(found.range.last + 90, code.length))
                val quiet = arguments.startsWith("(null, null") || "ripple(bounded = false" in arguments || "(source, null" in arguments
                !quiet && listOf("clip(", "fillMaxWidth()", "fillMaxSize()", "weight(1f)", "matchParentSize()").none(chain::contains)
            }.map { "${file.name}:${code.substring(0, it.range.first).count { c -> c == '\n' } + 1}" }
        }
        // Clipped where what they go on comes from.
        assertEquals(listOf("ThreadPage.kt", "ThreadPage.kt", "UserCard.kt"), bare.map { it.substringBefore(':') }.sorted())
    }
}
