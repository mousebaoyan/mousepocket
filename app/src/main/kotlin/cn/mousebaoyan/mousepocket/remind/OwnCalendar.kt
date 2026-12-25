package cn.mousebaoyan.mousepocket.remind

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events

/** A calendar the app makes for itself, which is only on this phone; one with [alerts] the system tells of by itself. */
class OwnCalendar(private val resolver: ContentResolver) {
    private val account = "鼠兜"

    // An app may make and remove calendars of an account that is only on the phone as if it synced them.
    private fun Uri.own() = buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, account).appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build()

    fun find(): Long? = resolver.query(
        Calendars.CONTENT_URI, arrayOf(Calendars._ID), "${Calendars.ACCOUNT_NAME} = ? AND ${Calendars.ACCOUNT_TYPE} = ?", arrayOf(account, CalendarContract.ACCOUNT_TYPE_LOCAL), null,
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    fun make(): Long = ContentUris.parseId(
        checkNotNull(
            resolver.insert(
                Calendars.CONTENT_URI.own(),
                ContentValues().apply {
                    put(Calendars.ACCOUNT_NAME, account)
                    put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                    put(Calendars.NAME, account)
                    put(Calendars.CALENDAR_DISPLAY_NAME, "鼠兜：报名和活动")
                    put(Calendars.CALENDAR_COLOR, 0xFFA64E2A.toInt())
                    put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
                    put(Calendars.OWNER_ACCOUNT, account)
                    put(Calendars.SYNC_EVENTS, 1)
                    put(Calendars.VISIBLE, 1)
                },
            ),
        ) { "The calendar can't be made" },
    )

    /** Takes it away once nothing is left in it. */
    fun drop(id: Long) {
        val left = resolver.query(Events.CONTENT_URI, arrayOf(Events._ID), "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0", arrayOf("$id"), null)?.use { it.count }
        if (left == 0) resolver.delete(ContentUris.withAppendedId(Calendars.CONTENT_URI, id).own(), null, null)
    }
}
