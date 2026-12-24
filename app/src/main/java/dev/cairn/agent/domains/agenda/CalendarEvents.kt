package dev.cairn.agent.domains.agenda

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Occurrence d'un événement de l'agenda du téléphone. [lastDay] est inclus. */
data class CalendarEvent(
    val eventId: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val location: String? = null,
    val description: String? = null,
)

/** Lecture seule de l'agenda du téléphone. */
class CalendarEvents(private val context: Context) {
    fun allowed(): Boolean = PERMISSIONS.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    /** Occurrences des agendas visibles entre deux jours inclus, ou une liste vide sans autorisation. */
    suspend fun between(from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<CalendarEvent> {
        if (!allowed()) return emptyList()
        return withContext(Dispatchers.IO) {
            // Un jour de marge : les événements sur la journée sont stockés en UTC.
            val uri = Instances.CONTENT_URI.buildUpon().also {
                ContentUris.appendId(it, from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
                ContentUris.appendId(it, to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli())
            }.build()
            val columns = arrayOf(
                Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END,
                Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.DESCRIPTION,
            )
            val cursor = context.contentResolver.query(uri, columns, "${Instances.VISIBLE} = 1", null, Instances.BEGIN)
            cursor?.use {
                buildList {
                    while (it.moveToNext()) {
                        add(
                            calendarEvent(
                                it.getLong(0), it.getString(1), it.getLong(2), it.getLong(3),
                                it.getInt(4) == 1, it.getString(5), it.getString(6), zone,
                            )
                        )
                    }
                }
            }.orEmpty().filter { it.firstDay <= to && it.lastDay >= from }
        }
    }

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

        /** Ouvre l'événement dans l'app d'agenda, où il peut être modifié ou supprimé. */
        fun openIntent(event: CalendarEvent): Intent =
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(Events.CONTENT_URI, event.eventId))
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startMillis)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, event.endMillis)
    }
}

internal fun calendarEvent(
    id: Long, title: String?, begin: Long, end: Long, allDay: Boolean,
    location: String?, description: String?, zone: ZoneId,
): CalendarEvent {
    // Un événement sur la journée va de minuit UTC à minuit UTC, quel que soit le fuseau du téléphone.
    val dayZone = if (allDay) ZoneOffset.UTC else zone
    val firstDay = Instant.ofEpochMilli(begin).atZone(dayZone).toLocalDate()
    // La fin est exclue : un événement qui finit à minuit n'occupe pas le jour suivant.
    val lastDay = Instant.ofEpochMilli(maxOf(begin, end - 1)).atZone(dayZone).toLocalDate()
    return CalendarEvent(
        eventId = id,
        title = title?.takeIf { it.isNotBlank() } ?: "Sans titre",
        startMillis = begin, endMillis = end, allDay = allDay,
        firstDay = firstDay, lastDay = lastDay,
        location = location?.takeIf { it.isNotBlank() },
        description = description?.takeIf { it.isNotBlank() },
    )
}
