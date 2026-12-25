package cn.mousebaoyan.mousepocket.remind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.core.app.PendingIntentCompat
import androidx.core.content.edit
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.MainActivity
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Alarm
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Echo
import cn.mousebaoyan.mousepocket.core.ExtraAlarm
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.NewThreads
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.alarmsFor
import cn.mousebaoyan.mousepocket.core.beijing
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.echoed
import cn.mousebaoyan.mousepocket.core.extrasFor
import cn.mousebaoyan.mousepocket.core.unix
import cn.mousebaoyan.mousepocket.data.AlarmChoices
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import java.io.IOException
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Rang this late the phone held it back, and someone should hear why (docs/reminders.md §6). */
private const val LATE = 10 * 60L
/** Missed while the phone was off: still told within this long. */
private const val MISSED = 72 * 3600L
private const val DAY = 86_400L
/** Before the bot tells the group what was taken in overnight, at 9. */
private val GLANCE: LocalTime = LocalTime.of(8, 30)

/**
 * Deadlines ring from the phone itself, with no network and no server (docs/reminders.md §3). Only the
 * next one is ever set: each that rings sets the one after, and any change to the plan starts over.
 */
class Alarms(private val pocket: Pocket) {
    private val context = pocket.context
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val saved = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    val exact: Boolean get() = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()

    suspend fun choices(): AlarmChoices = pocket.store.get(Keys.alarms)?.value ?: AlarmChoices()

    private val rings get() = pocket.choices.now.rings

    /** Deadlines that rang and that nobody has seen to yet. */
    private var echoes: List<Echo>
        get() = saved.getString("echoes", null)?.let { ApiJson.decodeFromString(it) } ?: emptyList()
        set(value) = saved.edit { putString("echoes", ApiJson.encodeToString(value)) }

    suspend fun all(from: Long): List<Alarm> {
        val choices = choices()
        return pocket.store.get(Keys.plan)?.value.orEmpty().flatMap { planned ->
            // What would have rung before a program was in the plan was never due.
            alarmsFor(planned, maxOf(from, planned.updatedAt), rings).filter { it.key !in choices.off } + extrasFor(planned, choices.extra, from)
        }.sortedBy { it.at }
    }

    /** Whether the phone tells of this deadline by itself: null when it was put in the plan too late for that. */
    suspend fun tells(planned: Planned): Boolean? {
        val choices = choices()
        val own = alarmsFor(planned, planned.updatedAt, rings)
        val extra = extrasFor(planned, choices.extra, planned.updatedAt).filter { it.moment?.isDeadline == true && it.at < it.moment!!.over }
        return if (own.isEmpty() && extra.isEmpty()) null else extra.isNotEmpty() || own.any { it.key !in choices.off }
    }

    private val setting = Mutex()

    private suspend fun plan(): Map<Int, Planned> = pocket.store.get(Keys.plan)?.value.orEmpty().associateBy { it.program.id }

    /** When applying closes, as long as that is what this program waits for. */
    private fun Map<Int, Planned>.open(id: Int): Moment? = get(id)?.takeIf { it.stage == Stage.WANT }?.deadline

    /** Sets the next one. What came due since the last that rang rings now, one for each program. */
    suspend fun set() = setting.withLock {
        val now = now()
        val started = now - SystemClock.elapsedRealtime() / 1000
        plan().let { plan ->
            // What was done about meanwhile, here or elsewhere, has nothing more to say.
            val left = echoes.filter { echo -> plan.open(echo.programId)?.let { it.at > echo.at } == true }
            if (left != echoes) echoes = left
            pocket.notices.settleDue(plan)
        }
        val last = saved.getLong("rang", now)
        val from = maxOf(last, now - MISSED)
        suspend fun due() = all(from).filter { it.at <= now }.groupBy { it.programId }
        val asked = due()
        val ids = asked.keys + echoes.filter { it.at <= now }.map { it.programId }
        // First of all, so that the phone cutting this short doesn't end the chain: what is due now is due again in a minute then.
        call(if (ids.isEmpty()) next(now) else now + 60)
        if (ids.isNotEmpty()) {
            // Whether the times still hold is asked once more, briefly: what moved rings when it is time, and what is gone doesn't.
            withTimeoutOrNull(4000) { coroutineScope { for (id in ids) launch { pocket.plans.fresh(id) } } }
            val plan = plan()
            val rang = HashSet<Int>()
            for ((id, alarms) in due()) {
                val alarm = alarms.lastOrNull { it.moment == null || it.moment!!.over > now } ?: continue
                val planned = plan[id] ?: continue
                if (pocket.notices.due(planned, alarm.moment) && planned.kindOf(alarm.moment) == Kind.DEADLINE) rang += id
            }
            val (again, left) = echoed(echoes, rang, now, pocket.choices.now.again)
            val still = again.filter { id -> plan.open(id)?.let { it.at > now } == true }
            for (id in still) pocket.notices.due(plan.getValue(id), plan.open(id))
            echoes = left.filter { echo -> plan.open(echo.programId)?.let { it.at > echo.at } == true }
            Journal.say("alarms: ${asked.size} due, ${rang.size} rang, ${still.size} once more, ${now - (asked.values.flatten().minOfOrNull { it.at } ?: now)} s late")
            for (id in rang) asked[id]?.minOf { it.at }?.takeIf { it > started }?.let { pocket.usage.took("reminder", now - it) }
        }
        saved.edit { putLong("rang", now) }
        if (ids.isNotEmpty()) call(next(now))
        // A phone that was off held nothing back.
        if (pocket.notices.allowed && !pocket.choices.now.byCalendar && asked.values.any { alarms -> alarms.any { it.at > started && now - it.at > LATE } }) pocket.choices.change { copy(rangLate = true) }
        val glance = LocalDateTime.of(now.beijingDay(), GLANCE).unix()
        if (last < glance && glance <= now && pocket.notices.shows(Kind.DAILY)) glance(now)
        pocket.fallback.write(all(now - DAY))
    }

    /** Someone has seen to a deadline that rang: it was looked at, or something was done about it. */
    suspend fun seen(programId: Int) {
        pocket.notices.cancelDue(programId)
        val waited = setting.withLock {
            // It may have been about to ring just then.
            pocket.notices.cancelDue(programId)
            echoes.any { it.programId == programId }.also { if (it) echoes = echoes.filter { echo -> echo.programId != programId } }
        }
        if (waited) set()
    }

    /** When the next one rings, or the morning's word comes when that is sooner. */
    private suspend fun next(now: Long): Long? {
        val glance = LocalDateTime.of(now.beijingDay(), GLANCE)
        val morning = glance.plusDays(if (glance.unix() > now) 0 else 1).unix()
        return listOfNotNull(all(now).firstOrNull()?.at, echoes.minOfOrNull { it.at }, morning.takeIf { pocket.notices.shows(Kind.DAILY) }).minOrNull()
    }

    private var called: Long? = null

    /** Has the system call back then. */
    private fun call(time: Long?) {
        if (time != called) Journal.say("alarms: next ${time?.let { "at ${it.beijing()}" } ?: "none"}, ${if (exact) "exact" else "not exact"}")
        called = time
        val intent = checkNotNull(PendingIntentCompat.getBroadcast(context, 1, Intent(context, AlarmReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT, false))
        if (time == null) return manager.cancel(intent)
        val at = time * 1000
        when {
            pocket.choices.now.asAlarmClock && exact -> {
                val open = PendingIntentCompat.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT, false)
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, open), intent)
            }
            exact -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            else -> manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    /** What was talked about overnight; not for someone who has looked already, nor without a network. */
    private suspend fun glance(now: Long) {
        val looked = pocket.choices.now.todayAt
        if (looked > now.beijingDay().atTime(5, 0).unix()) return
        val since = maxOf(looked, now.beijingDay().minusDays(1).atTime(20, 0).unix())
        val news = try {
            withTimeoutOrNull(8000) { pocket.forum.get<NewThreads>("/threads/new", "since" to since) }
        } catch (_: IOException) {
            null
        } catch (_: ApiException) {
            null
        }
        val first = news?.items?.firstOrNull() ?: return
        pocket.notices.daily(news.total, first.title)
    }

    suspend fun turn(key: String, on: Boolean) = change { copy(off = if (on) off - key else off + key) }

    suspend fun add(alarm: ExtraAlarm) {
        pocket.usage.count("use.alarm")
        change { copy(extra = extra + alarm) }
    }

    suspend fun take(alarm: ExtraAlarm) = change { copy(extra = extra - alarm) }

    private suspend fun change(new: AlarmChoices.() -> AlarmChoices) {
        pocket.store.update(Keys.alarms, AlarmChoices()) { it.new() }
        set()
    }
}

/** An alarm went off, or something happened that lost them all: a restart, an update, a clock set. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) {
        alarms.set()
        if (intent.action == Listener.WATCH) listener.watched() else listener.start()
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) notices.updated()
    }
}

/** Goes on once the receiver has returned, for as long as the system lets it. */
fun BroadcastReceiver.work(context: Context, work: suspend Pocket.() -> Unit) {
    val pending = goAsync()
    // Also of what never begins, as nothing does while someone is leaving: the system waits to be told.
    context.pocket.scope.launch { context.pocket.work() }.invokeOnCompletion { pending.finish() }
}
