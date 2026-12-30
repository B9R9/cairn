package dev.cairn.agent.domains.agenda

import android.content.Context
import android.provider.CalendarContract.Events
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.domains.items.draftFromJson
import dev.cairn.agent.domains.items.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AndroidCalendarWriterTest {
    private val writer = AndroidCalendarWriter(ApplicationProvider.getApplicationContext<Context>())
    private val once = CalendarEventDraft("Judo", "2027-01-11T18:00:00+02:00", 90)

    /** Android refuse un événement répété qui a une fin, ou un événement simple qui a une durée. */
    @Test fun `un rendez-vous repete a une duree, un rendez-vous simple une fin`() {
        val weekly = writer.values(once.copy(repeat = "FREQ=WEEKLY;BYDAY=MO"), 1)
        assertEquals("FREQ=WEEKLY;BYDAY=MO", weekly.getAsString(Events.RRULE))
        assertEquals("P5400S", weekly.getAsString(Events.DURATION))
        assertFalse(weekly.containsKey(Events.DTEND))

        val single = writer.values(once, 1)
        assertEquals(single.getAsLong(Events.DTSTART) + 90 * 60_000, single.getAsLong(Events.DTEND))
        assertFalse(single.containsKey(Events.RRULE) || single.containsKey(Events.DURATION))
    }

    @Test fun `la repetition survit a l'attente de validation`() {
        val weekly = once.copy(repeat = "FREQ=WEEKLY;BYDAY=MO")
        assertEquals(weekly, draftFromJson(weekly.toJson()))
        assertEquals(once, draftFromJson(once.toJson()))
    }
}
