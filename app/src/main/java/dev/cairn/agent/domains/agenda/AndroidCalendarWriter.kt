package dev.cairn.agent.domains.agenda

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import java.net.URI

/** Écrit un événement dans l'agenda natif via CalendarContract. */
class AndroidCalendarWriter(private val context: Context) {

    /**
     * Insère l'événement dans le calendrier principal modifiable.
     * Retourne l'URI de l'événement créé, ou null si aucun calendrier accessible.
     */
    fun insertEvent(draft: CalendarEventDraft): URI? {
        val calendarId = findWritableCalendarId() ?: return null

        val values = values(draft, calendarId)

        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        return uri?.let { ContentUris.parseId(it).let { id ->
            CalendarContract.Events.CONTENT_URI.buildUpon().appendPath(id.toString()).build().toString().let(::URI)
        } }
    }

    internal fun values(draft: CalendarEventDraft, calendarId: Long): ContentValues {
        val startMillis = uriToMillis(draft.startIso)
        val endMillis = startMillis + draft.durationMin * 60_000
        return ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, draft.title)
            put(CalendarContract.Events.DTSTART, startMillis)
            // Android refuse une fin sur un événement répété : il veut sa durée.
            if (draft.repeat == null) put(CalendarContract.Events.DTEND, endMillis)
            else {
                put(CalendarContract.Events.RRULE, draft.repeat)
                put(CalendarContract.Events.DURATION, "P${draft.durationMin * 60}S")
            }
            put(CalendarContract.Events.EVENT_TIMEZONE, java.time.ZoneId.systemDefault().id)
            draft.location?.let { put(CalendarContract.Events.EVENT_LOCATION, it) }
        }
    }

    /** Sélectionne le calendrier principal modifiable (IS_PRIMARY=1 ou premier accessible en écriture). */
    private fun findWritableCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY,
        )
        val cursor = context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            // En dessous, le calendrier est en lecture seule (jours fériés, abonnements).
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            "${CalendarContract.Calendars.IS_PRIMARY} DESC",
        ) ?: return null

        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val primaryCol = c.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
            while (c.moveToNext()) {
                if (c.getInt(primaryCol) == 1) return c.getLong(idCol)
            }
            // Fallback : premier calendrier modifiable
            c.moveToFirst()
            return if (c.count > 0) c.getLong(idCol) else null
        }
    }

    private fun uriToMillis(iso: String): Long =
        java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli()
}
