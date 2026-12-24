package cn.mousebaoyan.mousepocket.forum

import android.util.LruCache
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.isShort
import cn.mousebaoyan.mousepocket.core.parseBody

/** Most floors here were said in a group chat, so they are laid out like one (docs/experience.md §5.2). */
data class Floor(
    val post: Post,
    val blocks: List<Block>,
    /** A bubble; what is longer fills the width like an article. */
    val short: Boolean,
    /** Goes on under the same name as the one before. */
    val follows: Boolean,
    /** Long after the one before, so when it was said comes first. */
    val timed: Boolean,
    /** Answers one that isn't right above. */
    val quotes: Boolean,
)

private const val TOGETHER = 3 * 60
private const val APART = 10 * 60

/** [title] is the thread's, which articles often open with once more. */
fun layOut(posts: List<Post>, title: String? = null): List<Floor> {
    var before: Floor? = null
    return posts.map { post ->
        val body = post.html?.let(::bodyOf).orEmpty()
        val blocks = if (post.floor == 1 && (body.firstOrNull() as? Block.Heading)?.text?.text?.trim() == title) body.drop(1) else body
        val last = before
        val gap = last?.let { post.created_at - it.post.created_at }
        val timed = gap == null || gap >= APART || gap < 0
        val short = !post.deleted && !post.members_only && post.status == "visible" && blocks.isShort()
        val follows = last != null && !timed && gap < TOGETHER && short && last.short && same(last.post.author, post.author)
        val quotes = post.reply_to != null && post.reply_to!!.floor != last?.post?.floor
        Floor(post, blocks, short, follows, timed, quotes).also { before = it }
    }
}

fun same(one: Writer, other: Writer) =
    one.anonymous == other.anonymous && if (one.anonymous) one.number == other.number else one.id == other.id

private val bodies = LruCache<String, List<Block>>(600)

/** Parsed once however many pages show it. */
fun bodyOf(html: String): List<Block> =
    bodies[html] ?: parseBody(html, BuildConfig.FORUM).also { bodies.put(html, it) }

/** The conversation a floor belongs to: up through what it answers, then down through the answers. */
fun conversation(posts: List<Post>, from: Post): List<Post> {
    val byFloor = posts.associateBy { it.floor }
    val up = generateSequence(from) { post -> post.reply_to?.let { byFloor[it.floor] } }.toList()
    val floors = up.mapTo(HashSet()) { it.floor }
    for (post in posts) if (post.floor > from.floor && post.reply_to?.floor in floors && post.floor !in floors) {
        // Only what answers this one or what followed from it, not everything said to the first.
        if (post.reply_to!!.floor >= from.floor) floors += post.floor
    }
    return posts.filter { it.floor in floors }
}
