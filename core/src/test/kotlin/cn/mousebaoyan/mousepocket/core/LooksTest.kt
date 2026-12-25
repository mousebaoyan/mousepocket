package cn.mousebaoyan.mousepocket.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What of the app's looks can be told from its code (docs/experience.md §14). */
class LooksTest {
    private val sources = File(File(System.getProperty("user.dir")).parentFile, "app/src/main/kotlin").walk().filter { it.extension == "kt" }.toList()

    /** A press lights up what is pressed: a whole row, or the shape of what isn't one. Without either it is a square with nothing around it. */
    @Test
    fun `what can be pressed is a row or has a shape`() {
        val press = Regex("""\.(?:clickable|combinedClickable|toggleable|selectable)\s*[({]""")
        // Where they are made there is nothing yet to go on.
        val bare = sources.filter { it.name != "Press.kt" }.flatMap { file ->
            val code = file.readText()
            press.findAll(code).filter { found ->
                // Its line, with those before it that it goes on from.
                var from = code.lastIndexOf('\n', found.range.first)
                while (code.substring(from + 1).trimStart().startsWith(".")) from = code.lastIndexOf('\n', from - 1)
                val chain = code.substring(from, found.range.first)
                val arguments = code.substring(found.range.last, minOf(found.range.last + 90, code.length))
                val quiet = "shows = false" in arguments || "shade = shade" in arguments
                !quiet && listOf("clip(", "fillMaxWidth()", "fillMaxSize()", "weight(1f)", "matchParentSize()").none(chain::contains)
            }.map { "${file.name}:${code.substring(0, it.range.first).count { c -> c == '\n' } + 1}" }
        }
        // Clipped where what they go on comes from.
        assertEquals(listOf("ThreadPage.kt", "ThreadPage.kt", "UserCard.kt"), bare.map { it.substringBefore(':') }.sorted())
    }

    /** Compose's own shows a press late and for long, so all go through ui/Press.kt. */
    @Test
    fun `every press is answered the same way`() {
        val own = Regex("""import androidx\.compose\.(?:foundation\.(?:clickable|combinedClickable|selection\.\w+)|material3\.(?:ripple|\w*Button))\b""")
        assertEquals(listOf("Press.kt"), sources.filter { own.containsMatchIn(it.readText()) }.map { it.name })
    }

    /** On a small screen or with large letters a sheet holds more than fits, and what doesn't scroll can't be reached (docs/experience.md §14). */
    @Test
    fun `whatever a sheet holds scrolls`() {
        assertEquals(listOf("Sheet.kt"), sources.filter { Regex("""\b(?:ModalBottomSheet|(?:Basic)?AlertDialog)\(""").containsMatchIn(it.readText()) }.map { it.name })
        val sheet = Regex("""(?<![\w.]|fun )Sheet\(""")
        val list = Regex("""\bLazy(?:Column|VerticalGrid)\b|\bSchoolPicks\(""")
        val sheets = sources.filter { it.name != "Sheet.kt" }.flatMap { file ->
            val code = file.readText()
            sheet.findAll(code).map { found ->
                val settled = code.closing(found.range.last)
                Triple("${file.name}:${code.substring(0, found.range.first).count { it == '\n' } + 1}", code.substring(found.range.last, settled), code.substring(settled, code.closing(code.indexOf('{', settled))))
            }
        }
        assertTrue(sheets.size > 30)
        // The list scrolls by itself, and in a sheet that scrolls as well it would stop the app.
        assertEquals(emptyList<String>(), sheets.filter { (_, settled, held) -> ("lazy = " in settled) != list.containsMatchIn(held) }.map { it.first })
    }

    /** Past what closes the bracket at [from]. */
    private fun String.closing(from: Int): Int {
        var open = 0
        for (i in from until length) when (this[i]) {
            '(', '{' -> open++
            ')', '}' -> if (--open == 0) return i + 1
        }
        error("no end")
    }

    /** Android 16 puts a notification without a group in one of its own making, and lets it make no sound (docs/reminders.md §2). */
    @Test
    fun `every notification that may make a sound is in a group`() {
        val made = Regex("""NotificationCompat\.Builder\(context, (?:Kind\.\w+|kind)\.id\)""")
        val chains = sources.flatMap { file -> file.readText().let { code -> made.findAll(code).map { code.substring(it.range.first).substringBefore(".build()") } } }
        assertEquals(4, chains.size)
        assertEquals(emptyList<String>(), chains.filter { "setGroup(" !in it && "setSilent(true)" !in it })
    }
}
