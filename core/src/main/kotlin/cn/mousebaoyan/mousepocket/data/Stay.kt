package cn.mousebaoyan.mousepocket.data

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job

/**
 * For work that outlives the page that asked for it, though not the stay of whoever did: it ends as they
 * leave, or it would go on as whoever comes next (docs/design.md §4.4).
 */
class Stay(private val always: CoroutineScope) : CoroutineScope {
    private val job = MutableStateFlow<Job>(SupervisorJob(always.coroutineContext.job))

    /** The one there is, for what goes on in the next as well. */
    val now: StateFlow<Job> = job
    override val coroutineContext: CoroutineContext get() = always.coroutineContext + job.value

    /** Ends all there is, and lets nothing begin until [clear] is done. */
    suspend fun end(clear: suspend () -> Unit) {
        val old = job.value
        job.value = Job().apply { cancel() }
        try {
            old.cancelAndJoin()
            clear()
        } finally {
            job.value = SupervisorJob(always.coroutineContext.job)
        }
    }
}
