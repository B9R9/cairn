package dev.cairn.agent.domains.kitchen

import dev.cairn.agent.domains.modules.Card
import dev.cairn.agent.domains.modules.CellarModule
import dev.cairn.agent.domains.modules.Glass
import dev.cairn.agent.domains.modules.drinkLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DishArtTest {
    private fun shape(name: String) = dishLook(name).shape

    @Test fun `le dessin suit le nom du plat`() {
        assertEquals(DishShape.SOUP, shape("Soupe de poulet aux nouilles"))
        assertEquals(DishShape.PASTA, shape("Pâtes au thon et à la tomate"))
        assertEquals(DishShape.GRATIN, shape("Gratin de pâtes au thon"))
        assertEquals(DishShape.QUICHE, shape("Tarte tomate et moutarde"))
        assertEquals(DishShape.BOWL, shape("Salade de fruits d'hiver"))
        assertEquals(DishShape.PLATE, shape("Filet de porc moutarde"))
        assertEquals(listOf(Bit.SALMON, Bit.SPINACH), dishLook("Quiche saumon et épinards").bits)
        assertEquals(listOf(Bit.POTATO), dishLook("Galettes de pommes de terre").bits)
    }

    @Test fun `les ingrédients complètent un nom qui en dit peu`() {
        assertTrue(Bit.CARROT in dishLook("Minestrone", listOf("Carottes", "Courgettes")).bits)
        assertEquals(listOf(Bit.SALMON, Bit.SPINACH), dishLook("Quiche saumon et épinards", listOf("Carottes")).bits)
    }

    @Test fun `le verre suit le cocktail`() {
        fun glass(name: String) = drinkLook(CellarModule.cocktails.first { it.name == name }).glass
        assertEquals(Glass.TALL, glass("Mojito"))
        assertEquals(Glass.COUPE, glass("Espresso martini"))
        assertEquals(Glass.MUG, glass("Chocolat chaud"))
        assertEquals(Glass.FLUTE, glass("Kir royal"))
        assertEquals(Glass.BOTTLE, drinkLook(Card("cave.bouteille", "Chablis"))?.glass)
        assertNull(drinkLook(Card("sport.seance", "Course")))
    }
}
