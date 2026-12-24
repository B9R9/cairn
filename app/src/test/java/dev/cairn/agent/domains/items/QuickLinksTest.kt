package dev.cairn.agent.domains.items

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickLinksTest {
    @Test fun `liens, numeros et e-mails deviennent des actions`() {
        assertEquals(
            listOf("https://www.gite.fr/reserver?d=2026-12-24", "tel:0612345678", "tel:+358401234567", "mailto:paul@gite.fr"),
            quickLinks("Voir https://www.gite.fr/reserver?d=2026-12-24, appeler 06 12 34 56 78 ou +358 40 1234567, paul@gite.fr.").map { it.uri },
        )
    }

    @Test fun `une date, une heure ou un prix n'est pas un numero`() {
        assertEquals(emptyList<QuickLink>(), quickLinks("Le 24/12/2026 à 14h30, 2026-12-24, 1500 euros, ref 01"))
    }
}
