package dev.cairn.agent.domains.items

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatTest {
    private fun day(text: String) = LocalDate.parse(text)
    private fun next(rule: String, last: String, today: String = last) = Repeat.parse(rule)!!.next(day(last), day(today))?.toString()

    @Test fun `la suivante respecte le rythme`() {
        assertEquals("2027-01-01", next("FREQ=DAILY", "2026-12-31"))
        assertEquals("2027-01-07", next("FREQ=WEEKLY;BYDAY=MO,TH", "2027-01-04"))
        assertEquals("2027-01-11", next("FREQ=WEEKLY;BYDAY=MO,TH", "2027-01-07"))
        assertEquals("2027-01-18", next("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO", "2027-01-04"))
        assertEquals("2027-02-28", next("FREQ=MONTHLY;BYMONTHDAY=30", "2027-01-30"))
        assertEquals("2027-03-30", next("FREQ=MONTHLY;BYMONTHDAY=30", "2027-02-28"))
        assertEquals("2027-02-28", next("FREQ=MONTHLY;BYMONTHDAY=-1", "2027-01-31"))
        assertEquals("2027-02-01", next("FREQ=MONTHLY;BYDAY=1MO", "2027-01-04"))
        assertEquals("2028-03-03", next("FREQ=YEARLY", "2027-03-03"))
    }

    @Test fun `les fois manquees ne s'accumulent pas`() {
        assertEquals("2027-02-08", next("FREQ=WEEKLY;BYDAY=MO", "2027-01-04", today = "2027-02-03"))
        assertEquals("2027-02-03", next("FREQ=DAILY", "2027-01-04", today = "2027-02-03"))
    }

    @Test fun `la repetition s'arrete a la date dite`() {
        assertEquals("2027-06-28", next("FREQ=WEEKLY;BYDAY=MO;UNTIL=20270630T235959Z", "2027-06-21"))
        assertNull(next("FREQ=WEEKLY;BYDAY=MO;UNTIL=20270630T235959Z", "2027-06-28"))
    }

    @Test fun `une regle se relit a l'identique`() {
        listOf(
            Repeat(RepeatUnit.DAY, 3), Repeat(RepeatUnit.WEEK, 2, setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)),
            Repeat(RepeatUnit.MONTH, monthDay = -1), Repeat(RepeatUnit.MONTH, days = setOf(DayOfWeek.FRIDAY), nth = -1),
            Repeat(RepeatUnit.YEAR, until = day("2030-01-02")),
        ).forEach { assertEquals(it, Repeat.parse(it.toRule())) }
        assertNull(Repeat.parse(null))
        assertNull(Repeat.parse("n'importe quoi"))
    }

    @Test fun `changer la date deplace la repetition`() {
        val mondays = Repeat(RepeatUnit.WEEK, days = setOf(DayOfWeek.MONDAY))
        assertEquals("Tous les mardis", mondays.movedTo(day("2027-01-05")).label())
        assertEquals(mondays, mondays.movedTo(day("2027-01-11")))
        assertEquals("Tous les mois, le 7", Repeat(RepeatUnit.MONTH, monthDay = 5).movedTo(day("2027-01-07")).label())
    }
}
