package cn.mousebaoyan.mousepocket.core

import okhttp3.HttpUrl.Companion.toHttpUrl

// The HTML of the group's sites, which their own renderers write or have been over: every tag is known and most are closed.
// What a browser does beyond that for pages written by hand isn't here.

sealed interface Node

class Words(val text: String) : Node

/** Written at [place] of [page]. */
class Element(val name: String, private val attributes: Map<String, String>, val nodes: List<Node>, private val page: String, private val place: IntRange) : Node {
    /** All of it as it was written. */
    val html: String get() = page.substring(place)
    val classes: List<String> get() = this["class"]?.split(' ').orEmpty()
    val elements: List<Element> get() = nodes.filterIsInstance<Element>()

    /** Everything inside it, as it comes. */
    private val within: Sequence<Element> get() = elements.asSequence().flatMap { sequenceOf(it) + it.within }

    /** Its words in one line. */
    val text: String get() = buildString { say(this@Element) }.trim().replace(SPACES, " ")

    operator fun get(attribute: String): String? = attributes[attribute]
    fun all(name: String): List<Element> = within.filter { it.name == name }.toList()
    fun first(name: String): Element? = within.find { it.name == name }

    /** The same with other things in it. */
    fun with(nodes: List<Node>) = Element(name, attributes, nodes, page, place)

    private fun StringBuilder.say(node: Node) {
        when (node) {
            is Words -> append(node.text)
            is Element -> node.nodes.forEach { say(it) }
        }
    }
}

private val SPACES = Regex("""\s+""")
private val VOID = setOf("br", "hr", "img", "input", "col", "wbr")

/** Where one of these begins, a paragraph that wasn't closed ends. */
private val BLOCKS = setOf("p", "div", "ul", "ol", "table", "blockquote", "pre", "hr", "details", "section", "h1", "h2", "h3", "h4", "h5", "h6")

private val TAG = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9]*)((?:[^>"']++|"[^"]*"|'[^']*')*+)>|<!--.*?-->|<![^>]*>""", RegexOption.DOT_MATCHES_ALL)
private val ATTRIBUTE = Regex("""([^\s=/"']+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"']+)))?""")
private val ENTITY = Regex("""&(?:#(\d+)|#[xX]([0-9a-fA-F]+)|(\w+));""")
private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00a0")

private fun String.decoded(): String = if ('&' !in this) this else ENTITY.replace(this) { found ->
    val (decimal, hex, name) = found.destructured
    val code = decimal.toIntOrNull() ?: hex.toIntOrNull(16)
    Regex.escapeReplacement(if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else NAMED[name] ?: found.value)
}

/** How deep one can lie in others: more than the forum nests quotes and lists. Bold in bold goes on for thousands, if someone writes it so, and reading that would overflow the stack. */
private const val DEEPEST = 200

/** One whose end hasn't come yet. */
private class Open(val name: String, val attributes: Map<String, String>, val from: Int) {
    val nodes = mutableListOf<Node>()
}

/** What [html] says, all in one element of no name. */
fun parseHtml(html: String): Element {
    val open = mutableListOf(Open("", emptyMap(), 0))
    fun close(index: Int, to: Int) {
        while (open.size > index) open.removeAt(open.lastIndex).let { open.last().nodes += Element(it.name, it.attributes, it.nodes, html, it.from..<to) }
    }
    fun say(text: String) {
        if (text.isNotEmpty()) open.last().nodes += Words(text.decoded())
    }
    var at = 0
    for (tag in TAG.findAll(html)) {
        say(html.substring(at, tag.range.first))
        at = tag.range.last + 1
        val name = tag.groupValues[2].lowercase()
        when {
            name.isEmpty() -> Unit
            tag.groupValues[1].isNotEmpty() -> open.indexOfLast { it.name == name }.let { if (it > 0) close(it, at) }
            else -> {
                if (name in BLOCKS && open.last().name == "p") close(open.lastIndex, tag.range.first)
                val attributes = ATTRIBUTE.findAll(tag.groupValues[3]).associate { it.groupValues[1].lowercase() to it.groupValues.drop(2).joinToString("").decoded() }
                // As drawings, which are written the same way, close their shapes.
                if (name in VOID || tag.groupValues[3].endsWith("/")) open.last().nodes += Element(name, attributes, emptyList(), html, tag.range)
                else if (open.size <= DEEPEST) open += Open(name, attributes, tag.range.first)
            }
        }
    }
    say(html.substring(at))
    close(1, html.length)
    return Element("", emptyMap(), open.single().nodes, html, html.indices)
}

private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

/** An address as a page at [origin] has it, in full; empty where there is none. */
fun absolute(origin: String, address: String): String =
    if (SCHEME.containsMatchIn(address)) address else origin.toHttpUrl().resolve(address)?.toString().orEmpty()
