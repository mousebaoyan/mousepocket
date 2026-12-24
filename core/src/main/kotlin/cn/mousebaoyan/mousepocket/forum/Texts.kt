package cn.mousebaoyan.mousepocket.forum

import cn.mousebaoyan.mousepocket.core.HERE

private val TRAILING_IMAGE = Regex("""\s*!\[[^\]]*]\(((?:/uploads/|$HERE)[^)\s]+)\)\s*$""")
// Either may be cut off, as in the first hundred letters the forum gives of a draft.
private val IMAGE = Regex("""!\[[^\]]*](\([^)\s]*\)?)?""")
private val MENTION = Regex("""\[(@[^\]]+)](\([^)\s]*\)?)?""")
private val SPACES = Regex("""\s+""")

/** A text without the pictures at its end, and their addresses. */
fun splitPictures(markdown: String): Pair<String, List<String>> {
    var body = markdown
    val pictures = mutableListOf<String>()
    while (true) {
        val last = TRAILING_IMAGE.find(body) ?: return body to pictures
        pictures.add(0, last.groupValues[1])
        body = body.substring(0, last.range.first)
    }
}

/** A text as the boxes it is written in give it back untouched. */
fun tidied(markdown: String): String = splitPictures(markdown).let { (body, pictures) -> withPictures(body, pictures) }

fun withPictures(body: String, pictures: List<String>) = (listOf(body.trim()) + pictures.map { "![]($it)" }).filter { it.isNotEmpty() }.joinToString("\n\n")

/** How a text begins, in a line of a list. */
fun lineOf(markdown: String): String = markdown.replace(IMAGE, "[图片]").replace(MENTION, "$1").replace(SPACES, " ").trim().take(100)
