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
    /** More than a few words, or lists and tables: its bubble takes all the room there is. */
    val wide: Boolean,
    /** Goes on under the same name as the one before. */
    val follows: Boolean,
    /** Long after the one before, so when it was said stands beside it. */
    val timed: Boolean,
    /** Answers one that isn't right above. */
    val quotes: Boolean,
    /** How many answer it, unless all of them are to be seen right below. */
    val answers: Int,
)

private const val TOGETHER = 3 * 60
private const val APART = 10 * 60
/** Answers this near below are seen without looking for them. */
const val BELOW = 3

/** [title] is the thread's, which articles often open with once more; [last] is the floor right before these, and [next] are those right after. */
fun layOut(posts: List<Post>, title: String? = null, last: Floor? = null, next: List<Post> = emptyList()): List<Floor> {
    val all = posts + next
    var before = last
    return posts.mapIndexed { i, post ->
        val body = post.html?.let(::bodyOf).orEmpty()
        val blocks = if (post.floor == 1 && (body.firstOrNull() as? Block.Heading)?.text?.text?.trim() == title) body.drop(1) else body
        val last = before
        val gap = last?.let { post.created_at - it.post.created_at }
        val timed = gap == null || gap >= APART || gap < 0
        // The first is the article all others are about.
        val follows = last != null && last.post.floor > 1 && !timed && gap < TOGETHER && last.blocks.isNotEmpty() && same(last.post.author, post.author)
        val quotes = post.reply_to != null && post.reply_to!!.floor.let { it > 1 && it != last?.post?.floor }
        val below = (1..BELOW).count { all.getOrNull(i + it)?.let { near -> near.reply_to?.floor == post.floor && near.floor <= post.floor + BELOW } == true }
        val answers = if (post.floor == 1 || below >= post.reply_count) 0 else post.reply_count
        Floor(post, blocks, !blocks.isShort(), follows, timed, quotes, answers).also { before = it }
    }
}

/** As everyone sees them: whoever wrote both under their name and without it is two, also for an admin who was shown that. */
fun same(one: Writer, other: Writer) =
    one.number == other.number && (one.number > 0 || one.anonymous == other.anonymous && (one.anonymous || one.id == other.id))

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
