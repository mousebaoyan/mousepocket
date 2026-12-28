package cn.mousebaoyan.mousepocket.manage

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Doubt
import cn.mousebaoyan.mousepocket.core.Duties
import cn.mousebaoyan.mousepocket.core.Findings
import cn.mousebaoyan.mousepocket.core.Flagged
import cn.mousebaoyan.mousepocket.core.FloorRef
import cn.mousebaoyan.mousepocket.core.Held
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Report
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Suggested
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.Waits
import cn.mousebaoyan.mousepocket.core.isStaff
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.forum.Threads
import cn.mousebaoyan.mousepocket.login.Account
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What was decided on something, in [words]; [open] for as long as that can be taken back. */
data class Decided(val words: String, val open: Boolean = true)

/** What waits for those who look after the forum and 鼠钟, and what they decide on it (docs/experience.md §10.5), which can be taken [back] for so long. */
class Moderation(
    private val store: Store, private val forum: Site, private val clock: Site, private val account: Account, private val threads: Threads, private val scope: Stay, always: CoroutineScope,
    private val back: Long = 5000,
) {
    /** What is to be done yet, by [Waits.key]; once that is begun it can't be taken back any more. */
    private val going = ConcurrentHashMap<Any, Job>()
    private val said = MutableStateFlow(emptyMap<Any, Decided>())

    /** What was decided just now, by [Waits.key]. */
    val decided: StateFlow<Map<Any, Decided>> = said

    /** What is left to see to. */
    val left: StateFlow<Duties> = combine(store.watch(Keys.duties), said) { kept, gone -> (kept?.value ?: Duties()) - gone.keys }.stateIn(always, SharingStarted.Eagerly, Duties())

    /** What was decided couldn't be told, and waits again. */
    var onLost: () -> Unit = {}

    private suspend fun mayEdit() = store.get(Keys.clockMe)?.value?.can?.edit == true

    /** Asks each of the two for what of it is this person's to see to. */
    suspend fun refresh() {
        val forumToo = account.me.value?.isStaff == true
        together(
            { if (forumToo) take({ all { forum.get<Page<Report>>("/admin/reports", "cursor" to it) } }) { copy(reports = it) } },
            { if (forumToo) take({ all { forum.get<Page<Held>>("/admin/content", "cursor" to it) } }) { copy(held = it) } },
            { if (forumToo) take({ all { forum.get<Page<Suggested>>("/admin/suggestions", "cursor" to it) } }) { copy(suggestions = it) } },
            { if (forumToo) take({ forum.get<Page<Flagged>>("/admin/archive-flags").items }) { copy(flags = it) } },
            { if (mayEdit()) take(::doubts) { copy(doubts = it) } },
        )
    }

    private suspend fun <T> take(ask: suspend () -> T, keep: Duties.(T) -> Duties) = store.take(ask = ask) { new -> update(Keys.duties, Duties()) { it.keep(new) } }

    /** Page after page: few wait at a time. */
    private suspend fun <T> all(ask: suspend (cursor: String?) -> Page<T>): List<T> = buildList {
        var next: String? = null
        do {
            val page = ask(next)
            addAll(page.items)
            next = page.next_cursor
        } while (next != null)
    }

    /** 鼠钟 lists those of one reason at a time, first of the one it names. */
    private suspend fun doubts(): List<Doubt> = account.onClock {
        val first = clock.get<Findings>("/review-items", "per_page" to 100)
        first.counts.keys.flatMap { reason ->
            all { page ->
                val some = if (page == null && reason == first.reason) first else clock.get<Findings>("/review-items", "reason" to reason, "page" to page, "per_page" to 100)
                Page(some.items.map { Doubt(reason, it) }, some.next)
            }
        }
    }

    // ---- 鼠钟's programs, for whoever may change them

    /** All of it was held against the notice. */
    suspend fun verify(program: Int) = account.onClock { clock.write("POST", "/programs/$program/verify") }

    suspend fun removeProgram(program: Int, reason: String) {
        store.take(ask = { account.onClock { clock.write("DELETE", "/programs/$program", json("reason" to reason)) } }) {
            updateAll(Keys.allPrograms) { all -> all.filter { it.id != program } }
            remove(Keys.program(program))
        }
    }

    // ---- What was decided

    /** Does as was decided on [what] once that can't be taken back any more. */
    fun decide(what: Waits, words: String, tell: suspend () -> Unit) {
        val key = what.key
        // Tapped twice, it is decided once.
        if (key in said.getAndUpdate { if (key in it) it else it + (key to Decided(words)) }) return
        going[key] = scope.launch {
            try {
                delay(back)
                going -= key
                said.update { it + (key to Decided(words, open = false)) }
                tell()
                store.update(Keys.duties) { it - setOf(key) }
            } catch (_: Unreachable) {
                onLost()
            } catch (e: ApiException) {
                // Someone else may have been first: whether it waits still, the site knows.
                try {
                    refresh()
                } catch (_: IOException) {
                } catch (_: ApiException) {
                }
                throw e
            } finally {
                said.update { it - key }
            }
        }
    }

    fun takeBack(what: Waits) = going.remove(what.key)?.cancel()

    suspend fun settle(report: Report, right: Boolean) {
        forum.write("PATCH", "/admin/reports/${report.id}", json("status" to if (right) "resolved" else "dismissed"))
    }

    /** Has what was reported gone from sight, and the report settled with that: a remark takes those of it along. */
    suspend fun remove(report: Report) {
        val (post, thread) = report.post.ref to report.post.thread.id
        if (report.boost != null) return threads.removeBoost(thread, post, report.boost.id)
        threads.show(thread, post, false)
        settle(report, true)
    }

    suspend fun pass(held: Held, on: Boolean, reason: String = "") = threads.show(held.thread_id, FloorRef(held.id, held.floor), on, reason)

    suspend fun answer(suggested: Suggested, yes: Boolean) = threads.decide(suggested.thread.id, suggested.suggestion, yes)

    /** It was taken over rightly, or is hidden for not having been. */
    suspend fun clear(flag: Flagged, right: Boolean) {
        if (!right) threads.show(flag.post.thread.id, flag.post.ref, false)
        forum.write("DELETE", "/admin/archive-flags/${flag.post.id}")
    }

    /** Takes over what was read, or leaves it; a program that is the same as another goes [into] that. */
    suspend fun answer(doubt: Doubt, yes: Boolean, into: Int? = null) {
        account.onClock {
            if (yes) clock.write("POST", "/review-items/${doubt.id}/accept", json(*listOfNotNull(into?.let { "program_id" to it }).toTypedArray()))
            else clock.write("POST", "/review-items/${doubt.id}/reject")
        }
    }
}
