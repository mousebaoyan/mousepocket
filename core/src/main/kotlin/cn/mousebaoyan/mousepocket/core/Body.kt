package cn.mousebaoyan.mousepocket.core

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

// What a floor says, as blocks the app draws itself. The forum renders and sanitizes Markdown
// (its server/platform/markdown.ts); these are the tags its allowlist lets through, and one not
// known here keeps its text.

sealed interface Style {
    data object Bold : Style
    data object Italic : Style
    data object Strike : Style
    data object Mark : Style
    data object Code : Style
    data object Spoiler : Style
    data object Raised : Style
    data class Link(val url: String) : Style
    data class Mention(val userId: Int) : Style
    /** What highlight.js took a piece of code for: keyword, string. */
    data class Token(val kind: String) : Style
}

data class Span(val start: Int, val end: Int, val style: Style)

data class Rich(val text: String, val spans: List<Span> = emptyList()) {
    val isBlank get() = text.isBlank()
}

data class Item(val blocks: List<Block>, val checked: Boolean? = null)

sealed interface Block {
    data class Paragraph(val text: Rich) : Block
    data class Heading(val level: Int, val text: Rich) : Block
    /** [first] numbers an ordered list; null has bullets. */
    data class Items(val items: List<Item>, val first: Int?) : Block
    data class Quote(val blocks: List<Block>) : Block
    data class Callout(val kind: String, val title: Rich, val blocks: List<Block>, val folds: Boolean, val open: Boolean) : Block
    data class Code(val language: String?, val text: Rich) : Block
    data class Table(val rows: List<List<Rich>>) : Block
    /** [long]: [src] is only the top of a long screenshot, [large] all of it. */
    data class Image(val src: String, val large: String, val alt: String, val width: Int, val height: Int, val long: Boolean = false) : Block
    data object Rule : Block
    /** Formulas, which only a browser lays out. */
    data class Formula(val html: String, val text: String) : Block
}

/** [origin] is the forum's, for the addresses it writes without it. */
fun parseBody(html: String, origin: String): List<Block> {
    val body = Jsoup.parseBodyFragment(html, origin).body()
    body.select("sup.footnote-ref a, a.footnote-backref").forEach { it.removeAttr("href") }
    body.select("a.footnote-backref").remove()
    return blocksOf(body)
}

private val INLINE = setOf("a", "br", "code", "em", "mark", "s", "span", "strong", "sup", "img", "math", "input")

private fun blocksOf(parent: Element): List<Block> {
    val blocks = mutableListOf<Block>()
    val run = mutableListOf<Node>()
    fun flush() {
        if (run.isNotEmpty()) blocks += paragraphs(run)
        run.clear()
    }
    for (node in parent.childNodes()) {
        if (node is TextNode || node is Element && node.normalName() in INLINE) {
            run += node
        } else if (node is Element) {
            flush()
            blocks += blockOf(node)
        }
    }
    flush()
    return blocks
}

private fun blockOf(element: Element): List<Block> = when (val name = element.normalName()) {
    "p" -> paragraphs(element.childNodes())
    "h1", "h2", "h3", "h4", "h5", "h6" -> listOf(Block.Heading(name[1].digitToInt(), inline(element.childNodes())))
    "ul" -> listOf(Block.Items(element.children().map(::itemOf), null))
    "ol" -> listOf(Block.Items(element.children().map(::itemOf), element.attr("start").toIntOrNull() ?: 1))
    "blockquote" -> listOf(Block.Quote(blocksOf(element)))
    "hr" -> listOf(Block.Rule)
    "pre" -> listOf(Block.Code(null, inline(element.childNodes(), pre = true)))
    "table" -> listOf(Block.Table(element.select("tr").map { row -> row.children().map { inline(it.childNodes()) } }))
    "details" -> listOf(callout(element, element.selectFirst("> summary"), folds = true))
    "div" -> when {
        element.hasClass("callout") -> listOf(callout(element, element.selectFirst("> p.callout-title"), folds = false))
        element.hasClass("code") -> listOf(codeOf(element))
        element.hasClass("math") -> listOf(Block.Formula(element.outerHtml(), element.text()))
        else -> blocksOf(element)
    }
    "button" -> emptyList()
    else -> blocksOf(element)
}

private fun callout(element: Element, title: Element?, folds: Boolean): Block.Callout {
    val text = title?.let { inline(it.childNodes()) } ?: Rich("")
    title?.remove()
    val kind = element.classNames().firstNotNullOfOrNull { it.removePrefix("callout-").takeIf { kind -> kind != it } }
    return Block.Callout(kind ?: "note", text, blocksOf(element), folds, element.hasAttr("open"))
}

private fun codeOf(element: Element): Block.Code {
    val code = inline(element.selectFirst("code")?.childNodes().orEmpty(), pre = true)
    val end = code.text.trimEnd('\n').length
    return Block.Code(
        element.attr("data-lang").ifEmpty { null },
        Rich(code.text.substring(0, end), code.spans.map { it.copy(end = minOf(it.end, end)) }.filter { it.start < it.end }),
    )
}

private fun itemOf(element: Element): Item {
    // The item's own, which the forum marks, and not one of a list inside it.
    val box = if (element.hasClass("task")) element.selectFirst("input") else null
    val checked = box?.hasAttr("checked")
    box?.remove()
    return Item(blocksOf(element), checked)
}

/** A paragraph's text, and its images on lines of their own. */
private fun paragraphs(nodes: List<Node>): List<Block> {
    val blocks = mutableListOf<Block>()
    val run = mutableListOf<Node>()
    fun flush() {
        if (run.isNotEmpty()) inline(run).trimmed().takeUnless { it.isBlank }?.let { blocks += Block.Paragraph(it) }
        run.clear()
    }
    for (node in nodes.flatMap(::apart)) {
        val image = (node as? Element)?.selectFirst("img")
        if (image == null) {
            run += node
        } else {
            flush()
            blocks += Block.Image(
                src = image.absUrl("src"),
                large = node.selectFirst("a")?.absUrl("href") ?: image.absUrl("src"),
                alt = image.attr("alt"),
                width = image.attr("width").toIntOrNull() ?: 0,
                height = image.attr("height").toIntOrNull() ?: 0,
                long = node.selectFirst("a.long") != null,
            )
        }
    }
    flush()
    return blocks
}

/** Bold or hidden words with pictures among them, piece by piece: each keeps what it was in, and has one picture or none. */
private fun apart(node: Node): List<Node> =
    if (node !is Element || node.normalName() == "img" || node.selectFirst("img") == null) listOf(node)
    else node.childNodes().toList().flatMap(::apart).map { node.shallowClone().appendChild(it) }

private fun Rich.trimmed(): Rich {
    val from = text.indexOfFirst { !it.isWhitespace() }
    if (from < 0) return Rich("")
    val to = text.indexOfLast { !it.isWhitespace() } + 1
    if (from == 0 && to == text.length) return this
    return Rich(
        text.substring(from, to),
        spans.map { it.copy(start = maxOf(it.start, from) - from, end = minOf(it.end, to) - from) }.filter { it.start < it.end },
    )
}

private val MENTION = Regex(""".*/u/(\d+)""")

private fun inline(nodes: List<Node>, pre: Boolean = false): Rich {
    val text = StringBuilder()
    val spans = mutableListOf<Span>()
    fun add(node: Node) {
        if (node is TextNode) {
            val words = node.wholeText
            // The forum writes a line break as <br>, then the newline HTML would fold to a space.
            text.append(if (pre) words else words.replace("\n", ""))
            return
        }
        if (node !is Element) return
        if (node.normalName() == "br") {
            text.append('\n')
            return
        }
        val start = text.length
        if (node.normalName() == "math") text.append(node.selectFirst("annotation")?.text() ?: node.text())
        else node.childNodes().forEach(::add)
        val style = when (node.normalName()) {
            "strong" -> Style.Bold
            "em" -> Style.Italic
            "s" -> Style.Strike
            "mark" -> Style.Mark
            "code", "math" -> if (pre) null else Style.Code
            "sup" -> Style.Raised
            "a" -> linkOf(node)
            "span" -> when {
                node.hasClass("spoiler") -> Style.Spoiler
                else -> node.classNames().find { it.startsWith("hljs-") }?.let { Style.Token(it.removePrefix("hljs-")) }
            }
            else -> null
        }
        if (style != null && text.length > start) spans += Span(start, text.length, style)
    }
    nodes.forEach(::add)
    return Rich(text.toString(), spans)
}

private fun linkOf(element: Element): Style? {
    val url = element.absUrl("href")
    if (url.isEmpty()) return null
    if (element.hasClass("mention")) MENTION.matchEntire(url)?.let { return Style.Mention(it.groupValues[1].toInt()) }
    return Style.Link(url)
}

/** A few words with nothing laid out, which go in a bubble; longer ones and lists fill the width. */
fun List<Block>.isShort(): Boolean =
    all { it is Block.Paragraph || it is Block.Image } && sumOf { (it as? Block.Paragraph)?.text?.text?.length ?: 0 } <= 120

/** The text alone, for quoting, copying and search. */
fun List<Block>.plain(): String = joinToString("\n") { block ->
    when (block) {
        is Block.Paragraph -> block.text.text
        is Block.Heading -> block.text.text
        is Block.Items -> block.items.withIndex().joinToString("\n") { (i, item) ->
            (block.first?.let { "${it + i}. " } ?: "• ") + item.blocks.plain()
        }
        is Block.Quote -> block.blocks.plain()
        is Block.Callout -> block.title.text + "\n" + block.blocks.plain()
        is Block.Code -> block.text.text
        is Block.Table -> block.rows.joinToString("\n") { row -> row.joinToString("  ") { it.text } }
        is Block.Image -> "[图片]"
        is Block.Rule -> ""
        is Block.Formula -> block.text
    }
}.trim()
