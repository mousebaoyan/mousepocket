package cn.mousebaoyan.mousepocket.plan

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Applications
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.ProgramDetail
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.Subscriptions
import cn.mousebaoyan.mousepocket.core.TimeValue
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.data.switch
import cn.mousebaoyan.mousepocket.login.Account
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val DETAIL_FRESH = 12 * 3600L
/** One has to go before another may come, so they stay in order. */
private const val SUBSCRIPTIONS = "subscriptions"

/**
 * 计划: 鼠钟's 我的报名, and what is only subscribed to, as 想报 (docs/experience.md §6.5). Each comes
 * with its details, so that its dates are there without a network.
 */
class Plans(
    private val store: Store,
    private val clock: Site,
    private val account: Account,
    private val sync: Sync,
    private val scope: CoroutineScope,
) {
    val plan: StateFlow<List<Planned>> by store.held(store.watch(Keys.plan).map { it?.value.orEmpty() })

    suspend fun of(program: Int): Planned? = store.get(Keys.plan)?.value?.find { it.program.id == program }

    /** Told of the plan after every change, to set the phone's reminders by it. */
    var onChanged: suspend (List<Planned>) -> Unit = {}

    /** Told of a deadline that moved, and from when, where 鼠钟 doesn't tell of it: only of so many does it. */
    var onMoved: suspend (Planned, TimeValue) -> Unit = { _, _ -> }

    private val refreshing = Mutex()

    /** Goes on to its end even when the page that asked is left, as the phone rings by what comes of it. */
    suspend fun refresh() = scope.async { refreshing.withLock { fetch() } }.await()

    private suspend fun fetch() {
        val moved = mutableListOf<Pair<Planned, TimeValue>>()
        sync.fetch(true, Keys.plan, Keys.subscriptions, ask = {
            account.onClock {
                coroutineScope {
                    val applications = async { clock.get<Applications>("/me/applications").applications }
                    clock.get<Subscriptions>("/me/subscriptions") to applications.await()
                }
            }
        }) { (subscriptions, applications) ->
            val before = get(Keys.plan)?.value.orEmpty().associateBy { it.program.id }
            val applied = applications.map { Planned(it.program, it.stage, it.note, it.updated_at, before[it.program.id]?.detail) }
            val known = applied.mapTo(HashSet()) { it.program.id }
            val plan = applied + subscriptions.programs.filter { it.id !in known }.map { Planned(it, Stage.WANT.key, updatedAt = before[it.id]?.updatedAt ?: now(), detail = before[it.id]?.detail) }
            put(Keys.subscriptions, subscriptions)
            put(Keys.plan, plan)
            val told = subscriptions.programs.mapTo(HashSet()) { it.id }
            moved.clear()
            for (planned in plan) if (planned.stage == Stage.WANT && planned.program.id !in told) {
                val old = before[planned.program.id]?.program?.apply?.end
                if (old != null && planned.program.apply?.end != old) moved += planned to old
            }
        }
        fetchDetails()
        changed()
        for ((planned, old) in moved) onMoved(planned, old)
    }

    private suspend fun fetchDetails() = coroutineScope {
        val plan = store.get(Keys.plan)?.value ?: return@coroutineScope
        for (planned in plan) if (!planned.stage.done) launch {
            val kept = store.get(Keys.program(planned.program.id))
            // The table already told whether its deadline moved.
            val same = kept != null && kept.at > now() - DETAIL_FRESH && kept.value.apply_deadline == planned.program.apply_deadline
            if (!same) fresh(planned.program.id) else if (planned.detail != kept.value) detail(kept.value)
        }
    }

    /** Its details as they are now; those kept stay when the site can't be asked. */
    suspend fun fresh(id: Int) {
        val new = try {
            clock.get<ProgramDetail>("/programs/$id")
        } catch (_: IOException) {
            return
        } catch (_: ApiException) {
            return
        }
        store.put(Keys.program(id), new)
        detail(new)
    }

    private suspend fun detail(new: ProgramDetail) = store.update(Keys.plan) { all -> all.map { if (it.program.id == new.id) it.copy(detail = new) else it } }

    private suspend fun changed() = onChanged(store.get(Keys.plan)?.value.orEmpty())

    /**
     * Into the plan, or on to another [stage] or [note], each as it is when not given. 想报 subscribes as
     * well, so that a moved deadline is news. Returns what else that took, for the page to say.
     */
    suspend fun set(program: Program, stage: Stage? = null, note: String? = null): String? {
        val said = sync.act {
            val before = get(Keys.plan)?.value?.find { it.program.id == program.id }
            val planned = (before ?: Planned(program, Stage.WANT.key, detail = get(Keys.program(program.id))?.value))
                .let { it.copy(stageKey = stage?.key ?: it.stageKey, note = note ?: it.note, updatedAt = now()) }
            update(Keys.plan, emptyList()) { all -> all.filter { it.program.id != program.id } + planned }
            send(application(planned), Keys.plan)
            if (before == null && planned.stage == Stage.WANT) subscribe(program) else null
        }
        scope.launch {
            changed()
            if (of(program.id)?.detail == null) {
                fresh(program.id)
                changed()
            }
        }
        return said
    }

    suspend fun remove(program: Program) {
        sync.act {
            update(Keys.plan) { all -> all.filter { it.program.id != program.id } }
            send(Write(toClock = true, method = "DELETE", path = "/programs/${program.id}/application", slot = "application:${program.id}"), Keys.plan)
            unsubscribe(program)
        }
        changed()
    }

    private fun application(planned: Planned) = planned.program.id.let { id ->
        Write(toClock = true, method = "PUT", path = "/programs/$id/application", slot = "application:$id", body = json("stage" to planned.stageKey, "note" to planned.note))
    }

    /** 鼠钟 allows so many: one no longer needed makes room, or else only the phone reminds. */
    private fun Store.Turn.subscribe(program: Program): String? {
        val mine = get(Keys.subscriptions)?.value ?: Subscriptions(limit = 10, programs = emptyList())
        if (mine.programs.any { it.id == program.id }) return null
        var said: String? = null
        if (mine.programs.size >= mine.limit) {
            val stages = get(Keys.plan)?.value.orEmpty().associate { it.program.id to it.stage }
            val spare = mine.programs.minByOrNull { it.closes_at }?.takeIf { it.closes_at <= now() }
                ?: mine.programs.find { (stages[it.id] ?: Stage.WANT) != Stage.WANT }
                ?: return "鼠钟最多订阅 ${mine.limit} 个项目，该项目仅在本机提醒"
            unsubscribe(spare)
            said = "订阅数量已达上限，已取消订阅 ${spare.school.name} ${spare.college.name}"
        }
        update(Keys.subscriptions, mine) { it.copy(programs = it.programs + program) }
        send(switch("/programs/${program.id}/subscription", true, toClock = true, line = SUBSCRIPTIONS), Keys.subscriptions)
        return said
    }

    private fun Store.Turn.unsubscribe(program: Program) {
        update(Keys.subscriptions) { it.copy(programs = it.programs.filter { p -> p.id != program.id }) }
        send(switch("/programs/${program.id}/subscription", false, toClock = true, line = SUBSCRIPTIONS), Keys.subscriptions)
    }
}
