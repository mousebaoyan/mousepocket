package cn.mousebaoyan.mousepocket.remind

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import androidx.compose.foundation.layout.size
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Alarm
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The phone's calendar tells of it this long after the app should have, in ms. */
private const val AFTER = 60_000L
/** As many events as change in a batch: one of too many is more than the system passes on. */
private const val AT_ONCE = 100

/** A reminder as the calendar has it; [key] tells it from another. */
private data class Alert(val key: String, val title: String, val text: String, val at: Long)

/**
 * 日历补发: every reminder is in a calendar of its own too, a minute late, and is taken out once the app has told of it.
 * One the phone kept the app from telling is left there for the system's calendar, which no phone ends (docs/reminders.md §3).
 */
class Fallback(private val pocket: Pocket) {
    private val resolver = pocket.context.contentResolver
    private val ours = OwnCalendar(resolver, "鼠兜提醒", "鼠兜：提醒补发", alerts = true)

    /**
     * Has the calendar hold what of [alarms] is ahead, but for the kinds that were turned off, and nothing else. Those the
     * phone keeps the app from telling of at all stay once their time has come, for the calendar to tell of.
     */
    suspend fun write(alarms: List<Alarm>) = withContext(Dispatchers.IO) {
        if (!pocket.calendar.allowed) return@withContext
        val now = now()
        val wanted = if (!pocket.choices.now.byCalendar) emptyMap() else {
            val plan = pocket.store.get(Keys.plan)?.value.orEmpty().associateBy { it.program.id }
            alarms.mapNotNull { alarm ->
                val planned = plan[alarm.programId] ?: return@mapNotNull null
                val kind = planned.kindOf(alarm.moment)
                if (kind in pocket.choices.now.muted || alarm.at <= now && pocket.notices.open(kind)) return@mapNotNull null
                val (title, text) = pocket.notices.told(planned, alarm.moment, alarm.at)
                Alert("alarm:${alarm.key}", title, text, alarm.at * 1000 + AFTER)
            }.associateByTo(LinkedHashMap()) { it.key }
        }
        val calendar = ours.find() ?: if (wanted.isEmpty()) return@withContext else ours.make()
        val missing = wanted.filterTo(LinkedHashMap()) { it.value.at > now * 1000 }
        val gone = written(calendar).filter { (_, alert) -> if (wanted[alert.key] == alert) { missing -= alert.key; false } else true }
        for (some in gone.chunked(AT_ONCE)) resolver.applyBatch(
            CalendarContract.AUTHORITY, some.mapTo(ArrayList()) { (id, _) -> ContentProviderOperation.newDelete(ContentUris.withAppendedId(Events.CONTENT_URI, id)).build() },
        )
        for (some in missing.values.chunked(AT_ONCE)) {
            val operations = arrayListOf<ContentProviderOperation>()
            for (alert in some) {
                operations += ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(alert.values(calendar)).build()
                operations += ContentProviderOperation.newInsert(Reminders.CONTENT_URI).withValueBackReference(Reminders.EVENT_ID, operations.size - 1)
                    .withValue(Reminders.METHOD, Reminders.METHOD_ALERT).withValue(Reminders.MINUTES, 0).build()
            }
            resolver.applyBatch(CalendarContract.AUTHORITY, operations)
        }
        if (gone.isNotEmpty() || missing.isNotEmpty()) Journal.say("calendar: ${missing.size} reminders written, ${gone.size} taken out, ${wanted.size} in all")
        if (wanted.isEmpty()) ours.drop(calendar)
    }

    private fun written(calendar: Long): List<Pair<Long, Alert>> = resolver.query(
        Events.CONTENT_URI, arrayOf(Events._ID, Events.CUSTOM_APP_URI, Events.TITLE, Events.DESCRIPTION, Events.DTSTART), "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0", arrayOf("$calendar"), null,
    )?.use { rows ->
        buildList { while (rows.moveToNext()) add(rows.getLong(0) to Alert(rows.getString(1).orEmpty(), rows.getString(2).orEmpty(), rows.getString(3).orEmpty(), rows.getLong(4))) }
    }.orEmpty()

    private fun Alert.values(calendar: Long) = ContentValues().apply {
        put(Events.CALENDAR_ID, calendar)
        put(Events.TITLE, title)
        put(Events.DESCRIPTION, text)
        put(Events.DTSTART, at)
        put(Events.DTEND, at)
        put(Events.EVENT_TIMEZONE, "Asia/Shanghai")
        put(Events.AVAILABILITY, Events.AVAILABILITY_FREE)
        put(Events.CUSTOM_APP_PACKAGE, pocket.context.packageName)
        put(Events.CUSTOM_APP_URI, key)
    }
}
