package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WritingTest {
    /** What is selected stands in 〔〕, or the cursor is where ｜ is. */
    private fun written(text: String): Written {
        val at = text.indexOf('｜')
        return if (at >= 0) Written(text.removeRange(at, at + 1), at) else Written(text.replace("〔", "").replace("〕", ""), text.indexOf('〔'), text.indexOf('〕') - 1)
    }

    private val Written.shown get() = if (from == to) text.replaceRange(from, from, "｜") else text.substring(0, from) + "〔$picked〕" + text.substring(to)

    private fun check(format: Format, before: String, after: String) = assertEquals(after, format(written(before)).shown)

    @Test
    fun `marks go around what is selected, and off again`() {
        check(Format.BOLD, "我〔很〕好", "我**〔很〕**好")
        check(Format.BOLD, "我**〔很〕**好", "我〔很〕好")
        check(Format.BOLD, "我〔**很**〕好", "我〔很〕好")
        check(Format.BOLD, "写｜", "写**｜**")
        check(Format.BOLD, "写**｜**", "写｜")
        // A space inside the marks would leave them as they are.
        check(Format.STRIKE, "a〔 b 〕c", "a ~~〔b〕~~ c")
    }

    @Test
    fun `italic and bold don't take each other's stars`() {
        check(Format.ITALIC, "**〔很〕**", "***〔很〕***")
        check(Format.ITALIC, "***〔很〕***", "**〔很〕**")
        check(Format.ITALIC, "*〔很〕*", "〔很〕")
        check(Format.BOLD, "***〔很〕***", "*〔很〕*")
    }

    @Test
    fun `code is a block around several lines`() {
        check(Format.CODE, "用〔ls〕", "用`〔ls〕`")
        check(Format.CODE, "〔a\nb〕", "```\n〔a\nb〕\n```")
        check(Format.CODE, "```\n〔a\nb〕\n```", "〔a\nb〕")
    }

    @Test
    fun `each line begins with the mark, or with none any more`() {
        check(Format.BULLETS, "一\n二｜\n三", "一\n- 二｜\n三")
        check(Format.BULLETS, "- 二｜", "二｜")
        check(Format.BULLETS, "｜", "- ｜")
        check(Format.NUMBERS, "〔一\n\n二〕", "〔1. 一\n\n2. 二〕")
        check(Format.NUMBERS, "〔1. 一\n2. 二〕", "〔一\n二〕")
        // Right below an item it would be more of that.
        check(Format.BULLETS, "- 一\n- 二｜", "- 一\n\n二｜")
        check(Format.QUOTE, "> 一\n〔> 二\n> 三〕", "> 一\n\n〔二\n三〕")
        check(Format.HEADING, "一\n## 二｜", "一\n二｜")
        // The next line isn't selected where only the break before it is.
        check(Format.BULLETS, "〔一\n〕二", "〔- 一〕\n二")
        // One kind takes the place of another.
        check(Format.TASKS, "〔- 一\n2. 二〕", "〔- [ ] 一\n- [ ] 二〕")
        check(Format.TASKS, "- [x] 一｜", "一｜")
        // A quote would end at a line without the mark.
        check(Format.QUOTE, "〔一\n\n二〕", "〔> 一\n> \n> 二〕")
        check(Format.HEADING, "- ｜标题", "## ｜标题")
        // Before the mark that goes.
        check(Format.HEADING, "｜## 标题", "｜标题")
    }

    @Test
    fun `a link asks for what it lacks`() {
        check(Format.LINK, "看〔这里〕", "看[这里](〔https://〕)")
        check(Format.LINK, "看｜", "看[链接文字](〔https://〕)")
        check(Format.LINK, "〔https://a.cn/b〕", "[〔链接文字〕](https://a.cn/b)")
    }

    @Test
    fun `what stands on lines of its own is apart from what is around it`() {
        check(Format.RULE, "上｜下", "上\n\n---\n\n｜下")
        check(Format.RULE, "｜", "---\n\n｜")
        check(Format.TIP, "上\n内｜容\n下", "上\n> [!TIP]\n> 〔内容〕\n\n下")
        check(Format.FOLD, "｜", "> [!FOLD] 标题\n> 〔内容〕")
        check(Format.TIP, "〔一\n二〕", "> [!TIP]\n> 〔一\n> 二〕")
    }

    @Test
    fun `a box is taken off again, or becomes one of another kind`() {
        check(Format.TIP, "上\n> [!TIP]\n> 〔一\n> 二〕\n\n下", "上\n〔一\n二〕\n\n下")
        check(Format.TIP, "> [!TIP]\n> 〔内容〕", "｜")
        check(Format.TIP, "〔> [!TIP]\n> 一\n〕", "〔一〕\n")
        check(Format.FOLD, "> [!FOLD] 面经\n> 一\n> 二｜", "〔一\n二〕")
        check(Format.FOLD, "> [!TIP]\n> 〔一〕", "> [!FOLD] 标题\n> 〔一〕")
        check(Format.TIP, "> [!FOLD] 折｜叠\n> 一", "> [!TIP]\n> ｜一")
        check(Format.TIP, "> 一\n> 二｜", "> 一\n> [!TIP]\n> 〔> 二〕")
        // Not all that is selected is in it.
        check(Format.FOLD, "> [!TIP]\n> 〔一\n\n二〕", "> [!TIP]\n> [!FOLD] 标题\n> 〔> 一\n> \n> 二〕")
    }

    @Test
    fun `what is before the cursor goes a character at a time, however it is written`() {
        fun erased(before: String) = written(before).erased().shown
        assertEquals("｜", erased("｜"))
        assertEquals("｜一", erased("｜一"))
        assertEquals("一｜", erased("一😀｜"))
        assertEquals("一｜", erased("一❤️｜"))
        assertEquals("一｜二", erased("一〔很〕二"))
        assertEquals("一😀｜二", written("一〔很〕二").put("😀").shown)
    }

    @Test
    fun `a list goes on by itself until an item is left empty`() {
        fun broken(before: String) = written(before).wentOn()?.shown
        assertEquals("- 一\n- ｜", broken("- 一\n｜"))
        assertEquals("9. 一\n10. ｜二", broken("9. 一\n｜二"))
        assertEquals("  - [ ] ｜", broken("  - [x] 一\n｜")?.substringAfter('\n'))
        assertEquals("> 一\n> ｜", broken("> 一\n｜"))
        assertEquals("- 一\n\n｜", broken("- 一\n- \n｜"))
        assertEquals("一\n｜", broken("一\n- \n｜"))
        assertEquals("｜", broken("1. \n｜"))
        assertNull(broken("一\n｜"))
        assertNull(broken("\n｜"))
        assertNull(broken("-一\n｜"))
        assertNull(broken("99999999999999999999. 一\n｜"))
    }

    @Test
    fun `no emoji is there twice`() {
        val all = EMOJI.values.flatten()
        assertEquals(all.distinct(), all)
    }
}
