package cn.mousebaoyan.mousepocket.remind

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.key
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ACCOUNT = "鼠兜"
private const val HOUR = 3600L

/** One thing as a calendar has it. Its [address] tells it from another of the same name at the same time. */
private data class Entry(val address: String, val title: String, val start: Long, val end: Long, val wholeDay: Boolean)

/** A calendar of an account on this phone, which reaches that account's other devices. */
data class Synced(val id: Long, val name: String, val account: String)

/**
 * The plan in the phone's calendar, for the system's app and its widgets to show (docs/reminders.md
 * §9): in one of the app's own that is only on this phone, or in one of an account's.
 */
class DeviceCalendar(private val pocket: Pocket) {
    private val resolver = pocket.context.contentResolver
    private val one = Mutex()

    /** Not turned down by the system's app ops either, as HyperOS may do to reads alone: with none coming back, all would be written again each time. */
    val allowed get() = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        .all { PermissionChecker.checkSelfPermission(pocket.context, it) == PermissionChecker.PERMISSION_GRANTED }

    // An app may make and remove calendars of an account that is only on the phone as if it synced them.
    private fun Uri.own() = buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT).appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build()

    private fun find(): Long? = resolver.query(
        Calendars.CONTENT_URI, arrayOf(Calendars._ID), "${Calendars.ACCOUNT_NAME} = ? AND ${Calendars.ACCOUNT_TYPE} = ?", arrayOf(ACCOUNT, CalendarContract.ACCOUNT_TYPE_LOCAL), null,
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun make(): Long = ContentUris.parseId(
        checkNotNull(
            resolver.insert(
                Calendars.CONTENT_URI.own(),
                ContentValues().apply {
                    put(Calendars.ACCOUNT_NAME, ACCOUNT)
                    put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                    put(Calendars.NAME, ACCOUNT)
                    put(Calendars.CALENDAR_DISPLAY_NAME, "鼠兜：报名和活动")
                    put(Calendars.CALENDAR_COLOR, 0xFFA64E2A.toInt())
                    put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
                    put(Calendars.OWNER_ACCOUNT, ACCOUNT)
                    put(Calendars.SYNC_EVENTS, 1)
                    put(Calendars.VISIBLE, 1)
                },
            ),
        ) { "The calendar can't be made" },
    )

    /** Those of accounts on this phone that can be written to. */
    suspend fun synced(): List<Synced> = withContext(Dispatchers.IO) {
        if (!allowed) return@withContext emptyList()
        resolver.query(
            Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME),
            "${Calendars.ACCOUNT_TYPE} != ? AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}", arrayOf(CalendarContract.ACCOUNT_TYPE_LOCAL), null,
        )?.use { rows -> buildList { while (rows.moveToNext()) add(Synced(rows.getLong(0), rows.getString(1).orEmpty(), rows.getString(2).orEmpty())) } }.orEmpty()
    }

    /** Only what differs is written, as an account's calendar tells its other devices of each change. What the app wrote says so itself. */
    suspend fun write(plan: List<Planned>) = one.withLock {
        withContext(Dispatchers.IO) {
            if (!allowed) return@withContext
            val choices = pocket.choices.now
            val own = find()
            val calendar = if (!choices.calendar) null else choices.calendarId?.takeIf { id -> synced().any { it.id == id } } ?: own ?: make()
            val wanted = if (calendar == null) emptySet() else plan.filter { !it.stage.done }.flatMapTo(LinkedHashSet(), ::entries)
            val stay = HashSet<Entry>()
            val operations = arrayListOf<ContentProviderOperation>()
            for ((id, place, entry) in written()) {
                if (place != calendar || entry !in wanted || !stay.add(entry)) operations += ContentProviderOperation.newDelete(ContentUris.withAppendedId(Events.CONTENT_URI, id)).build()
            }
            for (entry in wanted) if (entry !in stay) operations += ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(entry.values(calendar!!)).build()
            if (operations.isNotEmpty()) resolver.applyBatch(CalendarContract.AUTHORITY, operations)
            // What someone put there themselves stays, and the calendar with it.
            if (own != null && own != calendar && isEmpty(own)) resolver.delete(ContentUris.withAppendedId(Calendars.CONTENT_URI, own).own(), null, null)
        }
    }

    /** Everything of the app's, by its ID and calendar. */
    private fun written(): List<Triple<Long, Long, Entry>> = resolver.query(
        Events.CONTENT_URI, arrayOf(Events._ID, Events.CALENDAR_ID, Events.CUSTOM_APP_URI, Events.TITLE, Events.DTSTART, Events.DTEND, Events.ALL_DAY),
        "${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.DELETED} = 0", arrayOf(pocket.context.packageName), null,
    )?.use { rows ->
        buildList {
            while (rows.moveToNext()) add(Triple(rows.getLong(0), rows.getLong(1), Entry(rows.getString(2).orEmpty(), rows.getString(3).orEmpty(), rows.getLong(4), rows.getLong(5), rows.getInt(6) == 1)))
        }
    }.orEmpty()

    private fun isEmpty(calendar: Long) =
        resolver.query(Events.CONTENT_URI, arrayOf(Events._ID), "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0", arrayOf("$calendar"), null)?.use { it.count == 0 } == true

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

@Composable
fun CalendarChoice() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val on = choices.calendar && pocket.calendar.allowed
    val synced by produceState(emptyList<Synced>(), on) { value = pocket.calendar.synced() }
    fun set(change: Choices.() -> Choices) {
        pocket.choices.change(change)
        pocket.scope.launch { pocket.calendar.write(pocket.store.get(Keys.plan)?.value.orEmpty()) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (pocket.calendar.allowed) set { copy(calendar = true) } }
    Toggle("同步到系统日历", "将计划中的截止时间和活动写入系统日历", on) { want ->
        if (want && !pocket.calendar.allowed) ask.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) else set { copy(calendar = want) }
    }
    if (!on || synced.isEmpty()) return
    val here = synced.find { it.id == choices.calendarId }
    Pill(here?.let { "写入「${it.name}」" } ?: "写入「鼠兜」，仅保存在本机", { picking = true }, look = Look.QUIET)
    if (picking) Sheet({ picking = false }, "选择日历") {
        SheetItem("鼠兜", { picking = false; set { copy(calendarId = null) } }, note = "单独的日历，仅保存在本机", on = here == null)
        for (item in synced) SheetItem(item.name, { picking = false; set { copy(calendarId = item.id) } }, note = "${item.account}，会同步到该账号的其他设备", on = item == here)
    }
}
