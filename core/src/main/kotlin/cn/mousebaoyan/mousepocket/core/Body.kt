package cn.mousebaoyan.mousepocket.core

// What a floor or a college's notice says, as blocks the app draws itself. Both sites let through only
// tags of an allowlist (鼠洞's server/platform/markdown.ts, 鼠钟's server/modules/programs/sanitize.ts):
// these are they, and one not known here keeps its text.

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
fun parseBody(html: String, origin: String): List<Block> = Reader(origin).blocks(parseHtml(html).nodes)

private val INLINE = setOf("a", "b", "br", "code", "em", "i", "mark", "s", "span", "strong", "sub", "sup", "u", "img", "math", "input")
private val MENTION = Regex(""".*/u/(\d+)""")

private class Reader(private val origin: String) {
    fun blocks(nodes: List<Node>): List<Block> {
        val blocks = mutableListOf<Block>()
        val run = mutableListOf<Node>()
        fun flush() {
            if (run.isNotEmpty()) blocks += paragraphs(run)
            run.clear()
        }
        for (node in nodes) {
            if (node is Element && node.name !in INLINE) {
                flush()
                blocks += block(node)
            } else run += node
        }
        flush()
        return blocks
    }

    private fun block(element: Element): List<Block> = when (val name = element.name) {
        "p" -> paragraphs(element.nodes)
        "h1", "h2", "h3", "h4", "h5", "h6" -> listOf(Block.Heading(name[1].digitToInt(), inline(element.nodes)))
        "ul" -> listOf(Block.Items(element.elements.map(::item), null))
        "ol" -> listOf(Block.Items(element.elements.map(::item), element["start"]?.toIntOrNull() ?: 1))
        "blockquote" -> listOf(Block.Quote(blocks(element.nodes)))
        "hr" -> listOf(Block.Rule)
        "pre" -> listOf(Block.Code(null, inline(element.nodes, pre = true)))
        "table" -> listOf(Block.Table(element.all("tr").map { row -> row.elements.map { inline(it.nodes).trimmed() } }))
        "details" -> listOf(callout(element, element.elements.find { it.name == "summary" }, folds = true))
        "div" -> when {
            "callout" in element.classes -> listOf(callout(element, element.elements.find { "callout-title" in it.classes }, folds = false))
            "code" in element.classes -> listOf(code(element))
            "math" in element.classes -> listOf(Block.Formula(element.html, element.text))
            else -> blocks(element.nodes)
        }
        "button" -> emptyList()
        else -> blocks(element.nodes)
    }

    private fun callout(element: Element, title: Element?, folds: Boolean): Block.Callout {
        val kind = element.classes.find { it.startsWith("callout-") }?.removePrefix("callout-")
        return Block.Callout(kind ?: "note", title?.let { inline(it.nodes) } ?: Rich(""), blocks(element.nodes.filter { it !== title }), folds, element["open"] != null)
    }

    private fun code(element: Element): Block.Code {
        val code = inline(element.first("code")?.nodes.orEmpty(), pre = true)
        val end = code.text.trimEnd('\n').length
        return Block.Code(
            element["data-lang"]?.ifEmpty { null },
            Rich(code.text.substring(0, end), code.spans.map { it.copy(end = minOf(it.end, end)) }.filter { it.start < it.end }),
        )
    }

    private fun item(element: Element): Item {
        // The item's own, which the forum marks, and not one of a list inside it.
        val box = if ("task" in element.classes) element.first("input") else null
        return Item(blocks(element.nodes), box?.let { it["checked"] != null })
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
            val image = (node as? Element)?.picture
            if (image == null) {
                run += node
            } else {
                flush()
                val src = absolute(origin, image["src"].orEmpty())
                val link = if (node.name == "a") node else node.first("a")
                blocks += Block.Image(
                    src = src,
                    large = link?.get("href")?.let { absolute(origin, it) } ?: src,
                    alt = image["alt"].orEmpty(),
                    width = image["width"]?.toIntOrNull() ?: 0,
                    height = image["height"]?.toIntOrNull() ?: 0,
                    long = link != null && "long" in link.classes,
                )
            }
        }
        flush()
        return blocks
    }

    private val Element.picture: Element? get() = if (name == "img") this else first("img")

    /** Bold or hidden words with pictures among them, piece by piece: each keeps what it was in, and has one picture or none. */
    private fun apart(node: Node): List<Node> =
        if (node !is Element || node.name == "img" || node.picture == null) listOf(node)
        else node.nodes.flatMap(::apart).map { node.with(listOf(it)) }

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

    private fun inline(nodes: List<Node>, pre: Boolean = false): Rich {
        val text = StringBuilder()
        val spans = mutableListOf<Span>()
        fun add(node: Node) {
            when (node) {
                // The forum writes a line break as <br>, then the newline HTML would fold to a space.
                is Words -> text.append(if (pre) node.text else node.text.replace("\n", ""))
                // From a footnote back to where it was called for, which a page that isn't one has no way to go.
                is Element if ("footnote-backref" in node.classes) -> Unit
                is Element -> {
                    val start = text.length
                    when (node.name) {
                        "br" -> text.append('\n')
                        "math" -> text.append(node.first("annotation")?.text ?: node.text)
                        else -> node.nodes.forEach(::add)
                    }
                    val style = style(node, pre)
                    if (style != null && text.length > start) spans += Span(start, text.length, style)
                }
            }
        }
        nodes.forEach(::add)
        return Rich(text.toString(), spans)
    }

    private fun style(element: Element, pre: Boolean): Style? = when (element.name) {
        "strong", "b" -> Style.Bold
        "em", "i" -> Style.Italic
        "s" -> Style.Strike
        "mark" -> Style.Mark
        "code", "math" -> if (pre) null else Style.Code
        "sup" -> Style.Raised
        "a" -> link(element)
        "span" -> if ("spoiler" in element.classes) Style.Spoiler else element.classes.find { it.startsWith("hljs-") }?.let { Style.Token(it.removePrefix("hljs-")) }
        else -> null
    }

    private fun link(element: Element): Style? {
        // One to a place on the same page, as a footnote's, has nowhere to go here.
        val address = element["href"]?.takeUnless { it.startsWith("#") } ?: return null
        val url = absolute(origin, address).ifEmpty { return null }
        if ("mention" in element.classes) MENTION.matchEntire(url)?.groupValues?.get(1)?.toIntOrNull()?.let { return Style.Mention(it) }
        return Style.Link(url)
    }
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
