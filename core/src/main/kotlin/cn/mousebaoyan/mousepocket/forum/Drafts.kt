package cn.mousebaoyan.mousepocket.forum

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Draft
import cn.mousebaoyan.mousepocket.core.DraftBrief
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.ThreadRef
import cn.mousebaoyan.mousepocket.core.toSave
import cn.mousebaoyan.mousepocket.core.with
import cn.mousebaoyan.mousepocket.data.Attempt
import cn.mousebaoyan.mousepocket.data.Heard
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.SURE
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.data.switch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** After as many seconds the forum is asked again before a draft goes over what it has: nobody turns to another device and back in less. */
private const val LATELY = 10
private val DRAFT = Regex("/me/drafts/(new|\\d+)")

/**
 * What is half written, kept as it is typed and on the forum too, so that another device goes on with
 * it (docs/experience.md §8.3). Under a thread's ID for a reply there, or null for a new thread. One
 * the forum doesn't have so has 0 as its time.
 */
class Drafts(private val store: Store, private val forum: Site, private val sync: Sync) {
    suspend fun here(threadId: Int?): Draft? = store.get(Keys.draft(threadId))?.value

    suspend fun keep(threadId: Int?, draft: Draft) = sync.act { keep(threadId, draft) }

    private fun Store.Turn.keep(threadId: Int?, draft: Draft) {
        put(Keys.draft(threadId), draft.copy(updated_at = 0))
        val thread = threadId?.let { id -> ThreadRef(id, get(Keys.thread(id))?.value?.title.orEmpty()) }
        val brief = DraftBrief(thread, draft.title, lineOf(draft.body), now())
        update(Keys.drafts, emptyList()) { all -> listOf(brief) + all.filter { it.thread?.id != threadId } }
        send(switch(at(threadId), true, draft.toSave()), Keys.drafts)
    }

    suspend fun drop(threadId: Int?) = sync.act { drop(threadId) }

    private fun Store.Turn.drop(threadId: Int?) {
        if (threadId == null) remove(Keys.attempt)
        forget(threadId)
        send(switch(at(threadId), false), Keys.drafts)
    }

    private fun Store.Turn.forget(threadId: Int?) {
        remove(Keys.draft(threadId))
        update(Keys.drafts) { all -> all.filter { it.thread?.id != threadId } }
    }

    /** The reply is to be sent, and no draft any more, in one. */
    suspend fun reply(threadId: Int, body: String, replyTo: Int?, anonymous: Boolean?) = sync.act {
        send(replyOf(threadId, body, replyTo, anonymous))
        drop(threadId)
    }

    // ---- With what another device has written

    /** For whoever has the draft open: to keep what is on the page before a look, and to show what it became. */
    var onLook: suspend (threadId: Int?) -> Unit = {}
    var onNews: suspend (threadId: Int?, became: Draft?) -> Unit = { _, _ -> }

    private val looking = Mutex()
    private val looked = ConcurrentHashMap<String, Long>()
    /** How often something of another device was taken in. */
    private val news = ConcurrentHashMap<String, Int>()

    /** Asks the forum for its version, and takes in what another device has written since this one last heard. */
    suspend fun look(threadId: Int?) {
        looking.withLock { ask(threadId) }
        // It can be reached, so for what waited as well.
        sync.resume()
    }

    /** Right before the forum is told of a draft, of its end, or of a reply, which ends the one there as well. */
    suspend fun ready(write: Write) {
        val threadId = if (write.isDraft) write.drafted else write.repliesTo() ?: return
        val key = Keys.heard(threadId)
        looking.withLock {
            // What was sent last without an answer may be there or not.
            if (store.get(key)?.value?.sent != null) ask(threadId) else askAgain(threadId)
            if (write.isDraft && write.body != null) store.update(key, Heard()) { it.copy(sent = write.body as JsonObject) }
        }
    }

    /** Unless it was asked just now. */
    private suspend fun askAgain(threadId: Int?) {
        if (now() - (looked[at(threadId)] ?: 0) > LATELY) ask(threadId)
    }

    private suspend fun ask(threadId: Int?) {
        var took = false
        do {
            // One sent or thrown away from here meanwhile isn't there any more, whatever the answer says.
            val current = store.take(Keys.heard(threadId), ask = { there(threadId).also { onLook(threadId) } }) { took = takeIn(threadId, it) }
        } while (!current)
        looked[at(threadId)] = now()
        if (!took) return
        news.merge(at(threadId), 1, Int::plus)
        sync.resume()
        onNews(threadId, here(threadId))
    }

    private suspend fun there(threadId: Int?): Draft? = try {
        forum.get<Draft>(at(threadId))
    } catch (e: ApiException) {
        if (e.code == "draft_not_found") null else throw e
    }

    /** Whether what is here is another for it. */
    private fun Store.Turn.takeIn(threadId: Int?, there: Draft?): Boolean {
        val said = there?.toSave()
        val before = get(Keys.heard(threadId))?.value ?: Heard()
        heard(threadId, said)
        if (said == before.said || said != null && said == before.sent) return false
        val here = get(Keys.draft(threadId))?.value
        when {
            // Sent or thrown away there; or sent from here, without an answer that said so.
            there == null -> if (here == null || here.updated_at == 0L || threadId == null && get(Keys.attempt) != null) return false else forget(threadId)
            // Sent or thrown away here without anyone having seen this.
            here == null && waiting.any { it.write.slot == at(threadId) } -> keep(threadId, there)
            here == null || here.updated_at != 0L -> put(Keys.draft(threadId), there)
            else -> keep(threadId, here.with(there, before.said))
        }
        return true
    }

    private fun Store.Turn.heard(threadId: Int?, said: JsonObject?) = if (said != null) put(Keys.heard(threadId), Heard(said)) else remove(Keys.heard(threadId))

    /** The forum has heard of one, or of its end. Not [latest], something was written since. */
    fun Store.Turn.sent(write: Write, latest: Boolean) {
        if (!write.isDraft) return
        val said = write.body as? JsonObject
        heard(write.drafted, said)
        looked[write.path] = now()
        val body = said?.getValue("body")?.jsonPrimitive?.content ?: return
        // With a picture it wouldn't have, what is here is still another.
        if (latest) update(Keys.draft(write.drafted)) { if (splitPictures(it.body).second.size == splitPictures(body).second.size) it.copy(body = body, updated_at = now()) else it }
    }

    private val Write.isDraft get() = DRAFT.matches(path)
    private val Write.drafted get() = path.substringAfterLast('/').toIntOrNull()

    /** The thread went into another: what was being written in it goes on in that one. */
    suspend fun move(from: Int, into: Int) {
        store.turn {
            for (reply in waiting) if (reply.write.repliesTo() == from) redirect(reply.id, "/threads/$into/posts")
            waiting.find { it.write.slot == at(from) }?.let { drop(it.id) }
            // The forum may be asked for it this moment, and has none any more: that doesn't mean it is done with.
            update(Keys.draft(from)) { it.copy(updated_at = 0) }
        }
        look(into)
        // It may be on a page still, and have been written on up to now.
        onLook(from)
        val moved = sync.act {
            val half = get(Keys.draft(from))?.value?.copy(thread_id = into)
            val said = get(Keys.heard(from))?.value?.said
            // The forum has moved its own there, unless there was one already: then it let go of it, and the two have nothing in common.
            val there = get(Keys.draft(into))?.value
            if (half != null) keep(into, there?.let { half.with(it, said.takeIf { _ -> there.toSave() == said }) } ?: half)
            drop(from)
            remove(Keys.heard(from))
            half != null
        }
        if (moved) onNews(into, here(into))
    }

    // ---- A new thread

    /** Something was sent before without an answer, and is another now or long ago: only its author can tell whether it is there. */
    class Unsure : Exception()

    /** Another device had written on it too, which its author is to see before it is sent. */
    class Changed : Exception()

    /** Sends [thread], which was [written] so. */
    suspend fun publish(written: Draft, thread: suspend () -> JsonObject): ThreadDetail {
        val had = news[at(null)]
        keep(null, written)
        val before = store.get(Keys.attempt)?.value
        // Sent as it was then, it only gets the same answer again.
        if (before != null && (before.written != written || before.at < now() - SURE)) {
            store.remove(Keys.attempt)
            throw Unsure()
        }
        // With its pictures there, which may take long.
        val body = thread()
        return looking.withLock {
            askAgain(null)
            if (news[at(null)] != had) throw Changed()
            val attempt = before ?: Attempt(UUID.randomUUID().toString(), written, now()).also { store.put(Keys.attempt, it) }
            val answer = try {
                forum.write("POST", "/threads", body, attempt.once)
            } catch (e: ApiException) {
                // Turned down the first time, it isn't there; later, that says nothing of the first.
                if (before == null && e.status < 500 && e.code != "idempotency_in_progress") store.remove(Keys.attempt)
                throw e
            }
            drop(null)
            ApiJson.decodeFromString(answer)
        }
    }

    /** All there are, on any device; one the forum doesn't have so, or wouldn't take, is here. */
    suspend fun refresh() = sync.fetch(false, Keys.drafts, ask = { forum.get<Items<DraftBrief>>("/me/drafts").items }) { there ->
        val here = get(Keys.drafts)?.value.orEmpty().filter { get(Keys.draft(it.thread?.id))?.value?.updated_at == 0L }
        put(Keys.drafts, (here + there.map { it.copy(excerpt = lineOf(it.excerpt)) }).distinctBy { it.thread?.id }.sortedByDescending { it.updated_at })
    }

    private fun at(threadId: Int?) = "/me/drafts/${threadId ?: "new"}"
}
