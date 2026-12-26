package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SITE = "https://bbs.example"

private fun parse(html: String) = parseBody(html, SITE)

private fun rich(html: String) = (parse("<p>$html</p>").single() as Block.Paragraph).text

class BodyTest {
    @Test
    fun `a line break is one, not two`() {
        assertEquals("去年进了三个\n今年不知道", rich("去年进了三个<br>\n今年不知道").text)
    }

    @Test
    fun `styles, links and mentions keep their places`() {
        val text = rich("""<strong>别投</strong>，看<a href="/t/7">这个</a>，<a href="/u/3" class="mention">@小满</a> <span class="spoiler" tabindex="0">中九</span>""")
        assertEquals("别投，看这个，@小满 中九", text.text)
        assertEquals(
            listOf(
                Span(0, 2, Style.Bold),
                Span(4, 6, Style.Link("$SITE/t/7")),
                Span(7, 10, Style.Mention(3)),
                Span(11, 13, Style.Spoiler),
            ),
            text.spans,
        )
    }

    @Test
    fun `someone with a number there can't be is a link like any other`() {
        assertEquals(listOf(Span(0, 2, Style.Link("$SITE/u/2147483648"))), rich("""<a href="/u/2147483648" class="mention">@a</a>""").spans)
    }

    @Test
    fun `a footnote's number is raised and goes nowhere, and its way back isn't shown`() {
        assertEquals(Rich("见注[1]", listOf(Span(2, 5, Style.Raised))), rich("""见注<sup class="footnote-ref"><a href="#fn-1" id="fnref-1">[1]</a></sup>"""))
        assertEquals("往年名单", rich("""往年名单 <a href="#fnref-1" class="footnote-backref">↩</a>""").text.trim())
    }

    @Test
    fun `a table's cells have no empty lines at their ends`() {
        val table = parse("<table><tbody><tr><td><p>第一组</p><p><br></p></td><td> <strong>8:30</strong><br></td></tr></tbody></table>")
        assertEquals(listOf(Block.Table(listOf(listOf(Rich("第一组"), Rich("8:30", listOf(Span(0, 4, Style.Bold))))))), table)
    }

    @Test
    fun `an image among words stands on a line of its own`() {
        val image = """<a href="/uploads/ab/x.webp"><img src="/uploads/ab/x-960.webp" alt="成绩单" width="960" height="540" loading="lazy"></a>"""
        assertEquals(
            listOf(
                Block.Paragraph(Rich("看图")),
                Block.Image("$SITE/uploads/ab/x-960.webp", "$SITE/uploads/ab/x.webp", "成绩单", 960, 540),
                Block.Paragraph(Rich("就这样")),
            ),
            parse("<p>看图<br>\n$image<br>\n就这样</p>"),
        )
    }

    @Test
    fun `pictures inside styled words leave the words around them`() {
        val linked = """<a href="/uploads/b.webp"><img src="/uploads/b-960.webp" alt=""></a>"""
        assertEquals(
            listOf(
                Block.Paragraph(Rich("先看", listOf(Span(0, 2, Style.Bold)))),
                Block.Image("$SITE/uploads/a.webp", "$SITE/uploads/a.webp", "", 0, 0),
                Block.Paragraph(Rich("再看", listOf(Span(0, 2, Style.Bold)))),
                Block.Image("$SITE/uploads/b-960.webp", "$SITE/uploads/b.webp", "", 0, 0),
            ),
            parse("""<p><strong>先看<img src="/uploads/a.webp" alt="">再看$linked</strong></p>"""),
        )
    }

    @Test
    fun `the top of a long screenshot is known for one`() {
        val shown = """<p><a href="/uploads/a.webp" class="long"><img src="/uploads/a-960.webp" alt="" width="140" height="350"></a></p>"""
        assertEquals(listOf(Block.Image("$SITE/uploads/a-960.webp", "$SITE/uploads/a.webp", "", 140, 350, long = true)), parse(shown))
    }

    @Test
    fun `lists nest, count from where they say and hold boxes`() {
        val list = parse("""<ol start="3"><li>报名<ul><li>成绩单</li></ul></li><li class="task"><input type="checkbox" checked disabled> 推荐信</li></ol>""").single() as Block.Items
        assertEquals(3, list.first)
        assertEquals(Block.Items(listOf(Item(listOf(Block.Paragraph(Rich("成绩单"))))), null), list.items[0].blocks[1])
        assertEquals(Item(listOf(Block.Paragraph(Rich("推荐信"))), checked = true), list.items[1])
        assertEquals("3. 报名\n• 成绩单\n4. 推荐信", listOf(list).plain())
    }

    @Test
    fun `a box belongs to the item it stands in, not to the one around it`() {
        val list = parse("""<ul><li>材料<ul><li class="task"><input type="checkbox" disabled checked> 成绩单</li></ul></li></ul>""").single() as Block.Items
        val inside = Item(listOf(Block.Paragraph(Rich("成绩单"))), checked = true)
        assertEquals(listOf(Item(listOf(Block.Paragraph(Rich("材料")), Block.Items(listOf(inside), null)))), list.items)
    }

    @Test
    fun `a callout has its title, and folds when it is a details`() {
        val open = parse("""<div class="callout callout-warning"><p class="callout-title">注意</p><p>别忘了</p></div>""")
        assertEquals(listOf(Block.Callout("warning", Rich("注意"), listOf(Block.Paragraph(Rich("别忘了"))), folds = false, open = false)), open)
        val shut = parse("""<details class="callout callout-fold"><summary>详情</summary><p>里面</p></details>""").single() as Block.Callout
        assertTrue(shut.folds)
        assertFalse(shut.open)
        assertEquals("fold", shut.kind)
    }

    @Test
    fun `code keeps its spaces and colours but not its buttons`() {
        val code = parse(
            """<div class="code" data-lang="Python"><pre><code class="hljs"><span class="hljs-keyword">def</span> f():
    <span class="hljs-keyword">return</span> <span class="hljs-number">1</span>
</code></pre><button type="button" class="code-copy" aria-label="复制代码"></button></div>""",
        ).single() as Block.Code
        assertEquals("Python", code.language)
        assertEquals("def f():\n    return 1", code.text.text)
        assertEquals(Span(0, 3, Style.Token("keyword")), code.text.spans[0])
    }

    @Test
    fun `tables, rules, headings and quotes`() {
        val blocks = parse("<h2>背景</h2><table><thead><tr><th>rk</th><th>六级</th></tr></thead><tbody><tr><td>3</td><td>510</td></tr></tbody></table><hr><blockquote><p>有人说</p></blockquote>")
        assertEquals(Block.Heading(2, Rich("背景")), blocks[0])
        assertEquals(Block.Table(listOf(listOf(Rich("rk"), Rich("六级")), listOf(Rich("3"), Rich("510")))), blocks[1])
        assertEquals(Block.Rule, blocks[2])
        assertEquals(Block.Quote(listOf(Block.Paragraph(Rich("有人说")))), blocks[3])
        assertFalse(blocks.isShort())
    }

    @Test
    fun `a college's own page says bold and italic its way, in the middle of a line too`() {
        assertEquals(
            listOf(Block.Paragraph(Rich("报名截止：9月1日，H2O", listOf(Span(5, 9, Style.Bold), Span(5, 9, Style.Italic))))),
            parse("<div>报名<u>截止</u>：<i><b>9月1日</b></i>，H<sub>2</sub>O</div>"),
        )
    }

    @Test
    fun `what isn't known keeps its words`() {
        assertEquals(listOf(Block.Paragraph(Rich("以后的新格式"))), parse("<figure><figcaption>以后的新格式</figcaption></figure>"))
    }

    @Test
    fun `short is few words, whatever pictures`() {
        assertTrue(parse("<p>不卡</p>").isShort())
        assertFalse(parse("<p>${"长".repeat(121)}</p>").isShort())
    }
}
