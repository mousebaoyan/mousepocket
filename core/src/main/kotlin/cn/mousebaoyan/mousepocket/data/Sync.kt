package cn.mousebaoyan.mousepocket.data

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Unreachable
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The forum knows something sent twice for seven days; past that nobody can tell whether it got there. */
internal const val SURE = 6 * 86_400L

/** What goes between the phone and the sites for whoever is signed in (docs/design.md §4.4). */
class Sync(
    private val store: Store,
    private val forum: Site,
    private val clock: Site,
    private val scope: CoroutineScope,
    /** Runs something on 鼠钟, signing in there again where its session has ended. */
    private val onClock: suspend (suspend () -> String) -> String,
    /** Has the system call [flush] once there is a network, even with the app gone; with false it needn't any more. */
    private val later: (Boolean) -> Unit,
) {
    /** Makes ready what is to be sent, such as the pictures that go before a reply. */
    var onSend: suspend (Write) -> Write = { it }
    /** What the site answered, taken in together with what was sent leaving the list; false when that was taken back or replaced meanwhile. */
    var onSent: Store.Turn.(Write, String, Boolean) -> Unit = { _, _, _ -> }
    var onRefused: (Write, ApiException) -> Unit = { _, _ -> }
    /** Where it is to go instead, when what it was for turns out to have moved. */
    var elsewhere: (Write, ApiException) -> String? = { _, _ -> null }
    /** The forum doesn't know who this is any more. */
    var onStranger: suspend () -> Unit = {}

    private val sending = mapOf(false to Mutex(), true to Mutex())

    /** Until when there is no room for more: 鼠钟 counts all that someone writes together, the forum each kind by itself. */
    private val full = ConcurrentHashMap<String, Long>()

    private val Write.room get() = if (toClock) "clock" else line

    /** Does something here at once, and tells the sites as soon as they can be told, even should the app end now. */
    suspend fun <R> act(work: Store.Turn.() -> R): R {
        val result = store.turn(work)
        resume()
        return result
    }

    /** Sends what waits, if anything does. */
    fun resume() {
        if (store.waiting.value.none { it.error == null }) return
        later(true)
        scope.launch { flush() }
    }

    /**
     * Asks a site for what goes [over] these, and again when they were changed here meanwhile. One that hasn't heard
     * of such a change would undo it, so it is told first; while it can't be, what is here stays.
     */
    suspend fun <T> fetch(toClock: Boolean, vararg over: Key<*>, ask: suspend () -> T, keep: Store.Turn.(T) -> Unit) {
        fun untold() = store.waiting.value.any { waiting -> waiting.error == null && over.any { it.name in waiting.write.over } }
        do {
            if (untold()) {
                flush(toClock)
                if (untold()) throw Unreachable(site(toClock))
            }
        } while (!store.take(*over, ask = ask, keep = keep))
    }

    /** The same of what others wrote in the forum: once it isn't there any more, or not for this person, what was kept of it goes too. */
    suspend fun <T> fetchShared(vararg over: Key<*>, ask: suspend () -> T, keep: Store.Turn.(T) -> Unit) = try {
        fetch(false, *over, ask = ask, keep = keep)
    } catch (e: ApiException) {
        if (e.status == 401 || e.status == 403 || e.status == 404) store.turn { over.forEach(::remove) }
        throw e
    }

    /** Sends what waits for either site, neither held up by the other. False when some is left. */
    suspend fun flush(): Boolean = coroutineScope { listOf(false, true).map { async { flush(it) } }.awaitAll() }.all { it }.also { if (it) later(false) }

    /** Each in its turn, until done or the site gives way. It goes on when whoever asked has left the page. */
    private suspend fun flush(toClock: Boolean): Boolean = scope.async {
        sending.getValue(toClock).withLock {
            // What the site stumbles over holds up only its own line, or it would hold up all for good.
            val stuck = HashSet<String>()
            // What was written waits for whoever wrote it to be back.
            while (store.get(Keys.me) != null) {
                val next = left(toClock).firstOrNull { it.write.line !in stuck && now() >= (full[it.write.room] ?: 0) } ?: break
                when (send(next)) {
                    Sent.DONE -> Unit
                    Sent.STUCK -> stuck += next.write.line
                    Sent.LATER -> return@withLock false
                }
            }
            store.get(Keys.me) == null || left(toClock).isEmpty()
        }
    }.await()

    private fun left(toClock: Boolean) = store.waiting.value.filter { it.error == null && it.write.toClock == toClock }

    private enum class Sent { DONE, STUCK, LATER }

    /** It was taken back, or replaced by a later one, while it was being got ready. */
    private class Gone : IOException()

    private suspend fun send(waiting: Waiting): Sent {
        val (id, write, at) = waiting
        val old = at < now() - SURE
        if (write.once != null && old) {
            store.turn { mark(id, "时间过久，无法确认是否已发送，请先在帖子中查看") }
            return Sent.DONE
        }
        try {
            val ready = onSend(write)
            suspend fun tell(): String {
                if (store.waiting.value.none { it.id == id }) throw Gone()
                return site(write.toClock).write(ready.method, ready.path, ready.body, ready.once)
            }
            val answer = if (write.toClock) onClock(::tell) else tell()
            store.turn { onSent(ready, answer, drop(id)) }
        } catch (_: Gone) {
            return Sent.DONE
        } catch (_: IOException) {
            return Sent.LATER
        } catch (e: ApiException) {
            if (e.status == 401 && !write.toClock) onStranger()
            // Signed out meanwhile, or the site is down.
            if (e.status == 401 || e.status > 500) return Sent.LATER
            // Too much at once: it goes on by itself when there is room again, and asking before that would only be turned down.
            if (e.status == 429) {
                val rest = e.retryAfterSeconds ?: 30
                full[write.room] = now() + rest
                scope.launch {
                    delay(rest * 1000)
                    flush(write.toClock)
                }
                return Sent.STUCK
            }
            // Still at it since the last time.
            if (e.code == "idempotency_in_progress" || e.status == 500 && !old) return Sent.STUCK
            elsewhere(write, e)?.let { path ->
                store.turn { redirect(id, path) }
                return Sent.DONE
            }
            store.turn { if (write.slot == null) mark(id, e.message) else drop(id) }
            // Taking back what is gone already is done.
            if (write.method != "DELETE" || e.status != 404) onRefused(write, e)
        }
        return Sent.DONE
    }

    private fun site(toClock: Boolean) = if (toClock) clock else forum

    /** Its author wants it sent after all. */
    suspend fun retry(id: Long) = act { mark(id, null) }

    suspend fun drop(id: Long) = store.turn { drop(id) }
}
