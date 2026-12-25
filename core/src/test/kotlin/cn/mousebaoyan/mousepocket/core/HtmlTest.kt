package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlTest {
    /** Its names and words, to be held against: p(a[/x](去年)) */
    private fun outline(node: Node): String = when (node) {
        is Words -> node.text
        is Element -> node.name + (node["href"]?.let { "[$it]" } ?: "") + node.nodes.joinToString("|", "(", ")", transform = ::outline)
    }

    private fun outline(html: String) = parseHtml(html).nodes.joinToString("|", transform = ::outline)

    @Test
    fun `what is inside what, with words as they read`() {
        assertEquals(
            """p(a & b <c> "d" 'e' 中|br()|a[/x?a=1&b=2](去年))|p()""",
            outline("""<p class="x">a &amp; b &lt;c&gt; &quot;d&quot; &#39;e&#x27; &#x4e2d;<br/><A HREF='/x?a=1&amp;b=2' title="a > b">去年</a></p><!-- <b>no</b> --><p></p>"""),
        )
        assertEquals("&nowhere; & 3 < 4", outline("&nowhere; & 3 < 4"))
        assertEquals("svg(g(circle()|path())|line())", outline("<svg><g><circle r='1'/><path d='M0 0'/></g><line /></svg>"))
    }

    @Test
    fun `what isn't closed ends where it has to`() {
        assertEquals("p(一)|p(二)|ul(li(三|em(四)))|五", outline("<p>一<p>二<ul><li>三<em>四</ul></b>五"))
    }

    @Test
    fun `thousands of one in another are not followed all the way down`() {
        val html = parseHtml("<strong>".repeat(7000) + "深" + "</strong>".repeat(7000) + "<p>后</p>")
        assertEquals(201, generateSequence(html) { it.elements.firstOrNull() }.count())
        assertEquals("深后", html.text)
        assertEquals("p(后)", outline(html.nodes.last()))
    }

    @Test
    fun `an element knows how it was written`() {
        val inner = """<div class="math"><math>x</math></div>"""
        assertEquals(inner, parseHtml("<div>前$inner 后</div>").elements.single().first("div")?.html)
    }

    @Test
    fun `addresses are filled in, and those that are whole stay as they are`() {
        val page = "https://bbs.example/t/7"
        assertEquals(
            listOf("https://bbs.example/u/3", "https://bbs.example/t/a%20b", "mailto:a@b.c", "https://x.example/?q=中", "https://cdn.example/a"),
            listOf("/u/3", "a b", "mailto:a@b.c", "https://x.example/?q=中", "//cdn.example/a").map { absolute(page, it) },
        )
    }
}
