package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Draft
import cn.mousebaoyan.mousepocket.core.DraftReplyTo
import cn.mousebaoyan.mousepocket.core.Post
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.isEmpty
import cn.mousebaoyan.mousepocket.core.toSave
import cn.mousebaoyan.mousepocket.core.with
import cn.mousebaoyan.mousepocket.data.Edit
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.arrive
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Something being written: a reply, a new thread, or a change to a floor. There is one of each, however
 * often its page is left and opened again, so nothing about it hangs on a page: it keeps itself as it
 * grows, and goes on to its end once sent (docs/experience.md §8.3). All of it is on the main thread.
 */
@Stable
abstract class Paper<T>(protected val pocket: Pocket) {
    val composer = Composer(pocket)

    /** What was kept is on it. */
    var ready by mutableStateOf(false)
        private set

    /** On its way, so nothing more can be written on it. */
    var going by mutableStateOf(false)
        protected set

    /** Why it didn't get there, or what to know before it is sent. */
    var said by mutableStateOf<String?>(null)
        protected set

    /** How many pages have it open. */
    var pages = 0

    /** As it was kept last. */
    protected var last: T? = null
    private var life: Job? = null

    protected abstract fun now(): T

    /** Puts what was kept on it. */
    protected abstract suspend fun begin()

    protected abstract suspend fun keep(new: T)

    /** Asks the site whether something newer is there. */
    protected abstract suspend fun ask()

    /** Keeps itself from now on, for as long as who is here stays. */
    @OptIn(FlowPreview::class)
    fun live() {
        if (life?.isActive == true) return
        life = pocket.scope.launch(Dispatchers.Main) {
            launch { composer.suggest() }
            if (!ready) {
                begin()
                last = now()
                ready = true
            }
            snapshotFlow(::now).debounce(500).collect { save() }
        }
    }

    suspend fun look() {
        snapshotFlow { ready }.first { it }
        try {
            ask()
        } catch (_: IOException) {
        } catch (_: ApiException) {
        }
    }

    suspend fun save() {
        val new = now()
        if (going || !ready || new == last) return
        last = new
        keep(new)
    }

    /** Nothing of it is kept any more. */
    fun end() {
        life?.cancel()
        ready = false
    }
}

/** All that are open. */
class Papers(private val pocket: Pocket) {
    private val all = HashMap<String, Paper<*>>()

    // Under a name there is only ever the one kind.
    @Suppress("UNCHECKED_CAST")
    fun <P : Paper<*>> of(name: String, make: (Pocket) -> P): P = all.getOrPut(name) { make(pocket) } as P

    fun draft(threadId: Int?): DraftPaper? = all[nameOf(threadId)] as DraftPaper?

    /** It stays until its pictures are copied, what was sent is there, and what is on it is kept. */
    fun close(name: String, paper: Paper<*>) {
        paper.pages--
        pocket.scope.launch(Dispatchers.Main) {
            paper.composer.copied()
            snapshotFlow { paper.going }.first { !it }
            paper.save()
            if (paper.pages > 0) return@launch
            all.remove(name, paper)
            paper.end()
        }
    }

    /** A thread went into another, and what was being written in it goes along; should that fail, it does as the old one is opened next. */
    suspend fun move(from: Int, into: Int) {
        try {
            pocket.drafts.move(from, into)
            draft(from)?.end()
        } catch (_: IOException) {
        } catch (_: ApiException) {
        }
    }

    /** Whoever wrote on them leaves. */
    fun clear() {
        all.values.forEach(Paper<*>::end)
        all.clear()
    }

    companion object {
        fun nameOf(threadId: Int?) = if (threadId == null) "new" else "reply $threadId"
    }
}

@Composable
fun <P : Paper<*>> rememberPaper(name: String, make: (Pocket) -> P): P {
    val pocket = LocalContext.current.pocket
    val paper = remember(name) { pocket.papers.of(name, make) }
    val stay by pocket.scope.now.collectAsStateWithLifecycle()
    LaunchedEffect(paper, stay) { paper.live() }
    val signedIn = rememberSignIn().signedIn
    LaunchedEffect(paper, signedIn) { if (signedIn) paper.look() }
    DisposableEffect(paper) {
        paper.pages++
        onDispose { pocket.papers.close(name, paper) }
    }
    // Out of sight, the app may not be there for long.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { pocket.scope.launch(Dispatchers.Main) { paper.save() } }
    return paper
}

/** One that is a draft on the forum too, where another device may write on it. */
abstract class DraftPaper(pocket: Pocket, protected val threadId: Int?) : Paper<Draft>(pocket) {
    abstract fun show(draft: Draft?)

    abstract val isBlank: Boolean

    override suspend fun begin() = show(pocket.drafts.here(threadId))

    override suspend fun keep(new: Draft) = if (!isBlank) pocket.drafts.keep(threadId, new) else if (pocket.drafts.here(threadId) != null) pocket.drafts.drop(threadId) else Unit

    override suspend fun ask() = pocket.drafts.look(threadId)

    /** Nothing is to be left of it, nor of a picture still being copied. */
    fun discard() {
        composer.images.clear()
        show(null)
    }

    /** What was kept [became] another, with what another device has written. */
    fun takeIn(became: Draft?) {
        val here = now()
        if (here == last) {
            show(became)
            last = now()
        } else if (became != null) {
            // More was typed this very moment, and is kept next.
            show(here.with(became, last?.toSave()))
        }
    }
}

class ReplyPaper(pocket: Pocket, threadId: Int) : DraftPaper(pocket, threadId) {
    var to by mutableStateOf<DraftReplyTo?>(null)
    /** Where that is theirs to say, nobody is named who doesn't ask to be, as on the forum's own page. */
    var anonymous by mutableStateOf(true)

    override fun now() = Draft(threadId, body = composer.markdown(), author_anonymous = anonymous, reply_to = to)

    override val isBlank get() = composer.markdown().isEmpty()

    override fun show(draft: Draft?) {
        composer.show(draft?.body.orEmpty())
        anonymous = draft?.author_anonymous != false
        to = draft?.reply_to
    }

    /** [choice] where it is theirs whether to be named. That stays as it is for what they say next. */
    fun send(choice: Boolean) {
        if (going) return
        going = true
        pocket.scope.launch(Dispatchers.Main) {
            try {
                pocket.drafts.reply(threadId!!, composer.markdown(), to?.id, anonymous.takeIf { choice })
                // It is kept as a reply from here on.
                composer.show("")
                to = null
                last = now()
                pocket.asking.value = Kind.REPLY
            } finally {
                going = false
            }
        }
    }

    /** One that was turned down goes before what is on it now, with the floor it was [to]. */
    fun putBack(reply: Write, to: DraftReplyTo?) {
        composer.show(listOf(reply.markdown(), composer.markdown()).filter { it.isNotEmpty() }.joinToString("\n\n"))
        reply.anonymous?.let { anonymous = it }
        this.to = to
    }
}

val Write.repliedTo: Int? get() = body?.jsonObject?.get("reply_to_id")?.jsonPrimitive?.int

class NewPaper(pocket: Pocket) : DraftPaper(pocket, null) {
    val title = TextFieldState()

    /** Everything but the words, which their fields have. */
    var rest by mutableStateOf(Draft())

    /** Tags the title brings of itself that were let go of. */
    var let by mutableStateOf(emptySet<String>())

    /** Goes up as something else is put on it, which its forms start from anew then. */
    var filled by mutableIntStateOf(0)
        private set

    /** What it was published as, for its page to go on to. */
    var became by mutableStateOf<ThreadDetail?>(null)

    override fun now() = rest.copy(title = title.text.toString(), body = composer.markdown())

    override val isBlank get() = now().isEmpty

    override fun show(draft: Draft?) {
        rest = (draft ?: Draft()).copy(updated_at = 0)
        title.setTextAndPlaceCursorAtEnd(rest.title)
        composer.show(rest.body)
        let = emptySet()
        filled++
    }

    /** [written] as the forum takes it, which has its pictures by then. */
    private suspend fun toSend(written: Draft, board: String, tags: List<String>): JsonObject {
        val words = written.title.trim()
        // A question may be all in its title, but no thread is without a text.
        val body = written.body.ifEmpty { if (written.kind == "positioning") "" else words }
        return newThread(written.copy(title = words, body = pocket.pictures.settle(body), tags = tags), board)
    }

    /** What [publish] would send. */
    suspend fun toSend(board: String, tags: List<String>): JsonObject {
        composer.copied()
        return toSend(now(), board, tags)
    }

    fun publish(board: String, tags: List<String>) {
        going = true
        pocket.scope.launch(Dispatchers.Main) {
            try {
                composer.copied()
                val written = now()
                last = written
                val thread = pocket.drafts.publish(written) { toSend(written, board, tags) }
                if (written.kind == "positioning") pocket.store.put(Keys.background, written.positioning.orDefault().fields)
                show(null)
                last = now()
                if (pages > 0) became = thread else pocket.published(thread)
                pocket.asking.value = Kind.REPLY
                // A question has cost a coin.
                pocket.scope.launch { pocket.account.refresh() }
                pocket.threads.listAnew(thread.board.slug)
            } catch (_: IOException) {
                pocket.say("网络未连接，内容已保存为草稿")
            } catch (_: Drafts.Changed) {
                pocket.say("其他设备也修改了这份草稿，请检查后再发布")
            } catch (_: Drafts.Unsure) {
                pocket.say("帖子可能已经发布，请先查看，避免重复", "查看") { pocket.context.arrive("${BuildConfig.FORUM}/u/${pocket.account.me.value?.id}") }
            } finally {
                going = false
            }
        }
    }
}

/** Says so to someone who has left the page it was written on. */
fun Pocket.published(thread: ThreadDetail) = say("已发布", "查看") { context.arrive(thread.url) }

class ChangePaper(pocket: Pocket, private val post: Post) : Paper<Edit?>(pocket) {
    /** As it stands on the forum, null until that is known. */
    var from by mutableStateOf<String?>(null)
        private set

    /** It is there now, for its page to close. */
    var done by mutableStateOf(false)

    val changed get() = from.let { it != null && composer.markdown() != tidied(it) }
    private val key = Keys.edit(post.id)

    override fun now() = from?.let { Edit(it, composer.markdown()) }

    override suspend fun begin() {
        val kept = pocket.store.get(key)?.value ?: return
        composer.show(kept.to)
        from = kept.from
    }

    override suspend fun keep(new: Edit?) = if (new != null && changed) pocket.store.put(key, new) else pocket.store.remove(key)

    override suspend fun ask() {
        if (going) return
        val old = from
        try {
            val there = pocket.threads.markdownOf(post)
            when {
                going || there == old -> Unit
                // With nothing changed here, or as what was changed says: saved after all, though the answer never came.
                !changed || there == composer.markdown() -> {
                    if (!changed) composer.show(there)
                    from = there
                }
                else -> said = "本层已在其他地方修改，保存将覆盖该次修改"
            }
        } catch (e: IOException) {
            said = if (old == null) "网络未连接，暂时无法编辑" else "网络未连接，修改已暂存在本机"
            throw e
        } catch (e: ApiException) {
            said = e.message
            throw e
        }
    }

    fun send() {
        val old = from ?: return
        going = true
        said = null
        pocket.scope.launch(Dispatchers.Main) {
            fun failed(why: String) {
                said = why
                if (pages == 0) pocket.say("第 ${post.floor} 楼修改失败：$why。点击「编辑」可继续修改")
            }
            try {
                composer.copied()
                val words = composer.markdown()
                pocket.store.put(key, Edit(old, words))
                pocket.threads.edit(post, pocket.pictures.settle(words))
                pocket.store.remove(key)
                from = words
                last = now()
                done = true
            } catch (_: IOException) {
                failed("网络未连接，修改已暂存在本机")
            } catch (e: ApiException) {
                failed(e.message)
            } finally {
                going = false
            }
        }
    }

    fun discard() {
        composer.images.clear()
        from?.let(composer::show)
    }
}
