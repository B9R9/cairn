package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.chat.Understand
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenState
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ce que chaque app comprend, toutes activées ensemble. Pour une nouvelle tournure, ajoute une ligne à modules/phrases.txt. */
class ModulePhrasesTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val now = LocalDateTime.of(2026, 12, 30, 17, 0)
    private val understand = Understand(Clock.fixed(now.atZone(zone).toInstant(), zone))
    private val known = listOf(Card("carnet.personne", "Léa", id = 1), Card("cave.bouteille", "Sancerre", mapOf("nombre" to "2"), id = 2))
    private val reader = ModuleReader(MODULES, ModuleView(known, now))

    @Test fun `chaque phrase va dans la bonne app`() {
        val lines = javaClass.getResource("/modules/phrases.txt")!!.readText().lines().filter { " => " in it && !it.startsWith("#") }
        val wrong = lines.mapNotNull { line ->
            val (phrase, expected) = line.split(" => ")
            val found = understand.understand(phrase, ItemSource.MANUAL, KitchenState(), modules = reader).forms.mapNotNull { it.card }
            val parts = if (expected == "-") emptyList() else expected.split(" | ")
            if (parts.size == found.size && parts.zip(found).all { (text, card) -> same(text, card) }) null
            else "« $phrase »\n    attendu : $expected\n    compris : " + found.joinToString(" | ") { "${it.type}:${it.title} @${it.due} ${it.values.mapValues { v -> v.value.replace('\n', ',') }}" }
        }
        assertTrue("${wrong.size} phrases sur ${lines.size} mal comprises\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    private fun same(expected: String, card: Card): Boolean {
        val (head, values) = expected.split(" ; ").let { it[0] to it.drop(1) }
        val (name, due) = (head + " @").split(" @").let { it[0] to it[1] }
        val title = name.substringAfter(':')
        return card.type == name.substringBefore(':') && (title == "*" || title == card.title) && (due.isEmpty() || due == card.due.toString()) &&
            values.all { value -> value.split('=').let { (key, text) -> card[key].replace('\n', ',') == text } }
    }
}
