package dev.cairn.agent.domains.kitchen

import dev.cairn.agent.domains.kitchen.KitchenTarget.LIST
import dev.cairn.agent.domains.kitchen.KitchenTarget.MEAL
import dev.cairn.agent.domains.kitchen.KitchenTarget.PANTRY
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KitchenNoteTest {
    @get:Rule val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "kitchen.json") }
    private val kitchen by lazy { ManageKitchen(KitchenStore(file)) }
    private val state get() = kitchen.state.value
    private val saturday = LocalDate.of(2027, 1, 2)

    private fun toBuy() = shoppingList(state).toBuy.map { "${it.item.name} ${it.label}".trim() }

    @Test fun `ce qui est a acheter va dans la liste`() {
        listOf(
            "Il faut du lait", "Acheter du lait et des œufs demain", "il faut acheter 6 pommes", "on n'a plus de beurre",
            "Il manque du riz", "Prendre du pain complet chez Prisma", "Liste de courses : ampoules, piles",
            "ajouter du café à la liste", "lait, œufs, pain", "Penser à prendre des bananes",
        ).forEach { assertEquals(it, LIST, kitchenTarget(it)) }
    }

    @Test fun `un plat va dans les repas, un inventaire au placard`() {
        listOf(
            "Lasagnes samedi", "Samedi midi on mange une quiche", "ce soir pizza", "Shakshuka", "manger des lentilles demain soir",
            "Crêpes : 1 l lait, 4 œufs, 500 g farine",
        ).forEach { assertEquals(it, MEAL, kitchenTarget(it)) }
        assertEquals(PANTRY, kitchenTarget("Il reste 3 œufs et du lait"))
    }

    @Test fun `une note ordinaire ne parle pas de Coursy`() {
        listOf(
            "Il faut appeler Paul", "Acheter une voiture", "Prendre rendez-vous chez le dentiste", "Prendre un café avec Léa",
            "Manger chez maman samedi", "Dîner avec Paul samedi à 19h", "Réserver le resto", "Il reste 3 jours", "Plus de temps pour soi",
            "Faire la déclaration d'impôts", "Penser à payer la facture", "Idée de cadeau pour Léa", "On fait une réunion lundi",
            "Pizza avec les collègues jeudi", "Il faut du courage", "",
        ).forEach { assertNull(it, kitchenTarget(it)) }
    }

    @Test fun `la note remplit la liste sans la tournure ni le jour`() {
        assertNull(kitchen.addNote(LIST, "Il faut acheter 6 œufs et 1 l de lait demain pour les crêpes\nsavon"))
        assertEquals(listOf("Lait 1 l", "Œufs 6", "Savon"), toBuy())
        kitchen.undo()
        assertTrue(toBuy().isEmpty())
    }

    @Test fun `plus de beurre vide le placard et l'ajoute a la liste`() {
        kitchen.takeStock("250 g beurre, 1 kg riz")
        assertNull(kitchen.addNote(LIST, "on n'a plus de beurre"))
        assertEquals(listOf("Beurre"), toBuy())
        assertEquals(listOf("Riz"), state.stock.map { it.name })
    }

    @Test fun `un plat connu apporte sa recette, un inconnu attend ses ingredients`() {
        assertNull(kitchen.addNote(MEAL, "Samedi midi on mange un croque au thon", saturday))
        val known = state.planned.single()
        assertEquals("Croque au thon", known.name)
        assertEquals(Moment.LUNCH, known.moment)
        assertEquals(saturday, known.day)
        assertTrue(known.base.isNotEmpty())
        kitchen.removeMeal(known.id)

        assertNull(kitchen.addNote(MEAL, "Lasagnes samedi", saturday))
        val meal = state.planned.single()
        assertEquals("Lasagnes", meal.name)
        assertTrue(toBuy().isEmpty())
        assertEquals("Dîner : Lasagnes, ingrédients à compléter dans Coursy", kitchenPreview(MEAL, "Lasagnes samedi", state))
        assertTrue(kitchen.setIngredients(meal.id, "400 g pâtes, 500 g bœuf haché"))
        assertEquals(listOf("Bœuf haché 500 g", "Pâtes 400 g"), toBuy())
        assertEquals(state, KitchenStore(file).load())
    }

    @Test fun `les ingredients donnes dans la note comptent, et les repas dates passent devant`() {
        kitchen.addNote(MEAL, "Omelette : 6 œufs")
        kitchen.addNote(MEAL, "Crêpes\n1 l lait, 4 œufs", saturday)
        assertEquals(listOf("Crêpes", "Omelette"), state.planned.map { it.name })
        assertEquals(listOf("Lait 1 l", "Œufs 10"), toBuy())
    }

    @Test fun `une note illisible le dit et ne change rien`() {
        val before = state
        assertNotNull(kitchen.addNote(LIST, "..."))
        assertEquals(before, state)
    }
}
