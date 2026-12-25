package cn.mousebaoyan.mousepocket.remind

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.PermissionChecker
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.Stretch
import cn.mousebaoyan.mousepocket.core.Window
import cn.mousebaoyan.mousepocket.core.deadline
import cn.mousebaoyan.mousepocket.core.exact
import cn.mousebaoyan.mousepocket.core.firstDay
import cn.mousebaoyan.mousepocket.core.lastDay
import cn.mousebaoyan.mousepocket.core.start
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.key
import cn.mousebaoyan.mousepocket.pocket
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val HOUR = 3600L

/** One thing as a calendar has it. Its [address] tells it from another of the same name at the same time. */
private data class Entry(val address: String, val title: String, val start: Long, val end: Long, val wholeDay: Boolean)

/**
 * The plan in the phone's calendar, for the system's app and its widgets to show (docs/reminders.md
 * §10), in one of the app's own that is only on this phone.
 */
class DeviceCalendar(private val pocket: Pocket) {
    private val resolver = pocket.context.contentResolver
    private val ours = OwnCalendar(resolver)
    private val one = Mutex()

    /** Not turned down by the system's app ops either, as HyperOS may do to reads alone: with none coming back, all would be written again each time. */
    val allowed get() = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        .all { PermissionChecker.checkSelfPermission(pocket.context, it) == PermissionChecker.PERMISSION_GRANTED }

    /** Only what differs is written. What the app wrote says so itself. */
    suspend fun write(plan: List<Planned>) = one.withLock {
        withContext(Dispatchers.IO) {
            if (!allowed) return@withContext
            val own = ours.find()
            val calendar = if (pocket.choices.now.calendar) own ?: ours.make() else null
            val wanted = if (calendar == null) emptySet() else plan.filter { !it.stage.done }.flatMapTo(LinkedHashSet(), ::entries)
            val stay = HashSet<Entry>()
            val operations = arrayListOf<ContentProviderOperation>()
            for ((id, place, entry) in written()) {
                if (place != calendar || entry !in wanted || !stay.add(entry)) operations += ContentProviderOperation.newDelete(ContentUris.withAppendedId(Events.CONTENT_URI, id)).build()
            }
            for (entry in wanted) if (entry !in stay) operations += ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(entry.values(calendar!!)).build()
            if (operations.isNotEmpty()) resolver.applyBatch(CalendarContract.AUTHORITY, operations)
            // What someone put there themselves stays, and the calendar with it.
            if (own != null && calendar == null) ours.drop(own)
        }
    }

    /** Everything of the app's, by its ID and calendar. */
    private fun written(): List<Triple<Long, Long, Entry>> = resolver.query(
        Events.CONTENT_URI, arrayOf(Events._ID, Events.CALENDAR_ID, Events.CUSTOM_APP_URI, Events.TITLE, Events.DTSTART, Events.DTEND, Events.ALL_DAY),
        "${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.CUSTOM_APP_URI} LIKE 'http%' AND ${Events.DELETED} = 0", arrayOf(pocket.context.packageName), null,
    )?.use { rows ->
        buildList {
            while (rows.moveToNext()) add(Triple(rows.getLong(0), rows.getLong(1), Entry(rows.getString(2).orEmpty(), rows.getString(3).orEmpty(), rows.getLong(4), rows.getLong(5), rows.getInt(6) == 1)))
        }
    }.orEmpty()

    private fun entries(planned: Planned): List<Entry> {
        val program = planned.program
        val stretches = if (planned.stage == Stage.WANT) listOfNotNull(planned.deadline?.let { Stretch(it.key, it.label, Window(end = it.value)) }) else planned.stretches
        return stretches.mapNotNull { (key, label, window) ->
            val (from, to) = window.start to window.end
            val address = "${BuildConfig.CLOCK}/programs/${program.id}#$key"
            val title = "${program.school.name}${KINDS[program.kind].orEmpty()}$label，${program.college.name}"
            // Whole days are kept from midnight to midnight in UTC.
            fun midnight(day: LocalDate) = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            fun timed(start: Long, end: Long) = Entry(address, title, start * 1000, end * 1000, wholeDay = false)
            when {
                listOfNotNull(from, to).any { !it.exact } -> null
                from?.time != null && to?.time != null -> timed(from.start(), to.deadline())
                from == null && to?.time != null -> timed(to.deadline() - HOUR, to.deadline())
                to == null && from?.time != null -> timed(from.start(), from.start() + HOUR)
                else -> Entry(address, title, midnight((from ?: to!!).firstDay), midnight((to ?: from!!).lastDay.plusDays(1)), wholeDay = true)
            }
        }
    }

    private fun Entry.values(calendar: Long) = ContentValues().apply {
        put(Events.CALENDAR_ID, calendar)
        put(Events.TITLE, title)
        // 鼠钟's page of it, which opens here on this phone, leads on to the college's own.
        put(Events.DESCRIPTION, address.substringBefore('#'))
        put(Events.DTSTART, start)
        put(Events.DTEND, end)
        put(Events.ALL_DAY, if (wholeDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (wholeDay) "UTC" else "Asia/Shanghai")
        put(Events.CUSTOM_APP_PACKAGE, pocket.context.packageName)
        put(Events.CUSTOM_APP_URI, address)
    }
}

/** The switch for it, which first asks for what it takes. */
@Composable
fun CalendarChoice() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    fun set(on: Boolean) {
        pocket.choices.change { copy(calendar = on) }
        pocket.scope.launch { pocket.calendar.write(pocket.store.get(Keys.plan)?.value.orEmpty()) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (pocket.calendar.allowed) set(true) }
    Toggle("同步到系统日历", "在手机日历中查看计划里的截止和活动", choices.calendar && pocket.calendar.allowed) { want ->
        if (want && !pocket.calendar.allowed) ask.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) else set(want)
    }
}
