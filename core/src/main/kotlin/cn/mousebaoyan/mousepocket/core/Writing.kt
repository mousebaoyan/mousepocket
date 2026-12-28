package cn.mousebaoyan.mousepocket.core

import java.text.BreakIterator

/** What is being written, and what of it is selected: nothing where [from] and [to] are the same, which is then where the cursor is. */
data class Written(val text: String, val from: Int, val to: Int = from) {
    val picked get() = text.substring(from, to)

    /** From where the first line of it begins to where the last ends, which is before the line break where that is selected too. */
    val lines: IntRange
        get() = text.lastIndexOf('\n', from - 1) + 1..<(text.indexOf('\n', if (picked.endsWith('\n')) to - 1 else to).takeIf { it >= 0 } ?: text.length)

    /** With [words] in place of what is selected, or where the cursor is. */
    fun put(words: String) = Written(text.replaceRange(from, to, words), from + words.length)

    /** Without what is selected, or else what is before the cursor: an emoji is one, however many pieces it is written with. */
    fun erased(): Written {
        val start = if (from < to || from == 0) from else BreakIterator.getCharacterInstance().also { it.setText(text) }.preceding(from)
        return Written(text.removeRange(start, to), start)
    }
}

/** What can be done with what is selected, as 鼠洞's own editor does it (its app/components/markdown-editor.tsx). The first few are the most common. */
enum class Format(val label: String, private val act: Written.() -> Written) {
    BOLD("粗体", { around("**") }),
    HEADING("标题", { eachLine { "## " } }),
    BULLETS("列表", { eachLine { "- " } }),
    QUOTE("引用", { eachLine { "> " } }),
    LINK("链接", { linked() }),
    ITALIC("斜体", { around("*") }),
    STRIKE("删除线", { around("~~") }),
    MARK("高亮", { around("==") }),
    SPOILER("剧透", { around("||") }),
    NUMBERS("编号列表", { eachLine { "${it + 1}. " } }),
    TASKS("待办列表", { eachLine { "- [ ] " } }),
    CODE("代码", { if ('\n' in picked) around("```\n", "\n```") else around("`") }),
    RULE("分割线", { ruled() }),
    TIP("提示框", { boxed("[!TIP]") }),
    FOLD("折叠", { boxed("[!FOLD] 标题") }),
    FORMULA("公式", { around("$") }),
    ;

    operator fun invoke(to: Written) = to.act()
}

/** Marks what is selected, or takes the marks off where it has them. */
private fun Written.around(before: String, after: String = before): Written {
    val marks = before.length + after.length
    // With its marks, or with a space at its end, where Markdown takes them for words.
    val inside = if (picked.length >= marks && picked.startsWith(before) && picked.endsWith(after)) copy(from = from + before.length, to = to - after.length)
    else if (picked.isBlank()) this
    else copy(from = from + picked.indexOfFirst { !it.isWhitespace() }, to = from + picked.indexOfLast { !it.isWhitespace() } + 1)
    val (all, start, end) = inside
    // One star is italic, two are bold, and three are both.
    val marked = all.startsWith(before, start - before.length) && all.startsWith(after, end) && (before != "*" || all.substring(0, start).takeLastWhile { it == '*' }.length % 2 == 1)
    return if (marked) Written(all.removeRange(end, end + after.length).removeRange(start - before.length, start), start - before.length, end - before.length)
    else Written(all.substring(0, start) + before + inside.picked + after + all.substring(end), start + before.length, end + before.length)
}

/** Longer numbers are none of a list's, for Markdown. */
private const val NUMBER = """\d{1,9}"""
private val MARKER = Regex("""^(?:[-*+] \[[ xX]] |[-*+] |$NUMBER[.)] |> |#{1,6} )""")
private val String.marker get() = MARKER.find(this)?.value.orEmpty()
/** The same for every number, and for what is ticked off. */
private val String.kind get() = replace(Regex("""\d+[.)]"""), "1.").replace(Regex("""\[[xX]]"""), "[ ]")

/** Has each line of it begin so, in place of what else it began with; where all do already, none does any more. */
private fun Written.eachLine(mark: (Int) -> String): Written {
    val old = text.substring(lines).split('\n')
    // An empty line among others only parts them, but in a quote, which it would end.
    val meant = if (old.size == 1 || mark(0) == "> ") old else old.filter { it.isNotBlank() }
    val off = meant.all { it.marker.kind == mark(0).kind }
    var count = 0
    val new = old.map { line -> if (meant.size < old.size && line.isBlank()) line else (if (off) "" else mark(count++)) + line.removePrefix(line.marker) }
    val gap = if (off) gapAt(lines.first) else ""
    val start = lines.first + gap.length
    val all = text.replaceRange(lines, gap + new.joinToString("\n"))
    val longer = all.length - text.length
    return if (from == to) Written(all, (from + longer).coerceAtLeast(start)) else Written(all, start, lines.last + 1 + longer)
}

/** The address is selected, to be pasted over; what is one already is asked for its words. */
private fun Written.linked(): Written {
    val address = picked.takeIf { Regex("""https?://\S+""").matches(it) }
    val words = if (address != null || picked.isEmpty()) "链接文字" else picked
    val all = text.replaceRange(from, to, "[$words](${address ?: "https://"})")
    return if (address != null) Written(all, from + 1, from + 1 + words.length) else (from + words.length + 3).let { Written(all, it, it + "https://".length) }
}

/** With an empty line before it, or it would make what is over it a heading. */
private fun Written.ruled(): Written {
    val head = text.substring(0, to).trimEnd('\n').let { if (it.isEmpty()) it else it + "\n\n" } + "---\n\n"
    return Written(head + text.substring(to).trimStart('\n'), head.length)
}

private const val INSIDE = "内容"
private val HEAD = Regex("""> \[!\w+].*""")

/** Its lines in a box under [head], to go on with. Where all of them are in one already, that gets this head, or is none any more if it had it. */
private fun Written.boxed(head: String): Written {
    val all = text.split('\n')
    fun lineOf(at: Int) = text.substring(0, at).count { it == '\n' }
    val top = (lineOf(from) downTo 0).takeWhile { all[it].startsWith(">") }.find { HEAD.matches(all[it]) }
    if (top != null && (top..lineOf(lines.last + 1)).all { all[it].startsWith(">") }) {
        val start = all.take(top).sumOf { it.length + 1 }
        val end = start + all[top].length
        if (!all[top].startsWith("> " + head.substringBefore(' '))) {
            val new = text.replaceRange(start, end, "> $head")
            // From the old head to what is under the new one, or it would be among its marks.
            fun moved(at: Int) = if (at > end) at + new.length - text.length else minOf(start + "> $head\n> ".length, new.length)
            return Written(new, moved(from), moved(to))
        }
        val quoted = all.drop(top + 1).takeWhile { it.startsWith(">") }
        val words = quoted.joinToString("\n") { it.removePrefix(">").removePrefix(" ") }.takeIf { it != INSIDE }.orEmpty()
        return Written((all.take(top) + words + all.drop(top + 1 + quoted.size)).joinToString("\n"), start, start + words.length)
    }
    val inside = text.substring(lines).ifBlank { INSIDE }.replace("\n", "\n> ")
    val start = "> $head\n> "
    // What came right below would be taken for more of it.
    val rest = text.substring(lines.last + 1).let { if (it.startsWith("\n") && it.length > 1 && it[1] != '\n') "\n$it" else it }
    val at = lines.first + start.length
    return Written(text.substring(0, lines.first) + start + inside + rest, at, at + inside.length)
}

private val ITEM = Regex("""^(\s*)([-*+] \[[ xX]] |[-*+] |($NUMBER)([.)]) |> )(.*)$""")

/** What parts a line of its own at [at] from an item right above it, which would take it in. */
private fun Written.gapAt(at: Int) = if (at > 0 && ITEM.matches(text.substring(text.lastIndexOf('\n', at - 2) + 1, at - 1))) "\n" else ""

/** What becomes of a line just broken where the cursor is: a list goes on by itself, and ends where nothing was written in its last item. Null where it is neither. */
fun Written.wentOn(): Written? {
    val start = text.lastIndexOf('\n', from - 2) + 1
    val (space, mark, number, dot, words) = ITEM.matchEntire(text.substring(start, from - 1))?.destructured ?: return null
    if (words.isBlank()) return gapAt(start).let { Written(text.replaceRange(start, from, it), start + it.length) }
    val next = space + if (number.isEmpty()) mark.kind else "${number.toLong() + 1}$dot "
    return Written(text.replaceRange(from, from, next), from + next.length)
}
