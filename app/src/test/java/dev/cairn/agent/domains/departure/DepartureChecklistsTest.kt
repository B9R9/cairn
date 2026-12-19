package dev.cairn.agent.domains.departure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DepartureChecklistsTest {

    @Test fun `defaults GRAVEL contient 5 items`() {
        val items = DepartureChecklists.defaults(DepartureContext.GRAVEL)
        assertEquals(5, items.size)
        assertTrue(items.any { it.contains("Bidon") })
        assertTrue(items.any { it.contains("GPS") })
    }

    @Test fun `defaults WORK contient 3 items`() {
        assertEquals(3, DepartureChecklists.defaults(DepartureContext.WORK).size)
    }

    @Test fun `toCsv fromCsv aller-retour`() {
        val items = listOf("Clés", "Téléphone", "Portefeuille")
        val csv = DepartureChecklists.toCsv(items)
        assertEquals(items, DepartureChecklists.fromCsv(csv))
    }

    @Test fun `fromCsv filtre les lignes vides`() {
        val result = DepartureChecklists.fromCsv("Clés,,Téléphone, ,Portefeuille")
        assertEquals(listOf("Clés", "Téléphone", "Portefeuille"), result)
    }
}
