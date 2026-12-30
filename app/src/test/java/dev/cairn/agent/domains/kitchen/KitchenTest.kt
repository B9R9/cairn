package dev.cairn.agent.domains.kitchen

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KitchenTest {
    @get:Rule val folder = TemporaryFolder()

    private var now = 1_000_000_000_000L
    private val file by lazy { File(folder.root, "kitchen.json") }
    private val kitchen by lazy { ManageKitchen(KitchenStore(file)) { now } }
    private val state get() = kitchen.state.value

    private fun items(list: List<Ingredient>) = list.map { "${it.name} ${it.quantityLabel()}".trim() }
    private fun toBuy() = shoppingList(state).toBuy.map { "${it.item.name} ${it.label}".trim() }
    private fun atHome() = shoppingList(state).atHome.map { it.item.name }
    private fun line(name: String) = shoppingList(state).toBuy.single { it.item.name == name }

    // Lecture du texte

    @Test fun `les quantites ecrites sont lues et converties`() {
        assertEquals(
            listOf("Œufs 4", "Crème 20 cl", "Farine 1,5 kg", "Pois chiches 2 boîtes", "Lait 1 l", "Huile d'olive", "Sel", "Poivre"),
            items(parseIngredients("4 œufs, 20 cl de crème, 1,5 kg farine\n2 boîtes de pois chiches; lait 1 l, de l'huile d'olive, sel et poivre")),
        )
    }

    @Test fun `une dictee sans virgules est coupee aux quantites`() {
        assertEquals(listOf("Pommes 6", "Farine 1 kg", "Riz 500 g"), items(parseIngredients("6 pommes 1 kg de farine 500g de riz")))
        assertEquals("Quiche" to listOf("Œufs 4", "Crème 20 cl"), parseRecipe("recette de quiche avec 4 œufs 20 cl de crème").let { it.first to items(it.second) })
        assertEquals("Quiche" to listOf("Œufs 4"), parseRecipe("Quiche 4 œufs").let { it.first to items(it.second) })
    }

    @Test fun `un inventaire distingue ce qui reste de ce qui est fini`() {
        val (present, gone) = parseInventory("il reste 3 œufs, un demi-litre de lait, plus de beurre, il n'y a plus de riz, une douzaine de pommes")
        assertEquals(listOf("Œufs 3", "Lait 50 cl", "Pommes 12"), items(present))
        assertEquals(listOf("Beurre", "Riz"), items(gone))
    }

    @Test fun `accents, casse et pluriel designent le meme aliment`() {
        assertEquals(foodKey("Pommes de terre"), foodKey("pomme de terre"))
        assertEquals(foodKey("ŒUFS"), foodKey("œuf"))
    }

    // Liste

    @Test fun `la liste cumule les repas et les ajouts, moins ce qui est a la maison`() {
        kitchen.addRecipe("Quiche : 4 œufs, 20 cl crème", Moment.DINNER)
        kitchen.addRecipe("Omelette : 6 œufs, sel", Moment.LUNCH)
        kitchen.addExtras("2 œufs, savon")
        kitchen.takeStock("5 œufs, sel")

        assertEquals(listOf("Crème 20 cl", "Œufs 7", "Savon"), toBuy())
        assertEquals(listOf("Quiche", "Omelette"), line("Œufs").meals)
        assertEquals("5", line("Œufs").atHome)
        assertEquals(listOf("Sel"), atHome())
    }

    @Test fun `un stock dans une autre unite est signale sans etre deduit`() {
        kitchen.addRecipe("Curry : 400 g pois chiches", Moment.DINNER)
        kitchen.takeStock("1 boîte pois chiches")
        assertEquals("400 g", line("Pois chiches").label)
        assertEquals("1 boîte", line("Pois chiches").atHome)
    }

    @Test fun `un article ajoute a la main reste visible meme s'il en reste un peu`() {
        kitchen.takeStock("200 ml lait")
        kitchen.addExtras("lait")
        assertEquals(listOf("Lait"), toBuy())
    }

    @Test fun `changer le nombre de personnes repart de la recette`() {
        kitchen.addRecipe("Riz sauté : 5 œufs, 300 g riz", Moment.DINNER)
        val id = state.planned.single().id
        listOf(3, 2, 1, 4).forEach { kitchen.setMealPeople(id, it) }
        assertEquals(listOf("Œufs 5", "Riz 300 g"), items(state.planned.single().ingredients))
        kitchen.setMealPeople(id, 2)
        assertEquals(listOf("Œufs 3", "Riz 150 g"), items(state.planned.single().ingredients))
        kitchen.setMealPeople(id, 0)
        assertEquals(2, state.planned.single().people)
    }

    @Test fun `les courses rangees remplissent le placard et ce qui n'est pas coche reste`() {
        kitchen.addRecipe("Quiche : 4 œufs, 20 cl crème", Moment.DINNER)
        kitchen.addExtras("savon")
        kitchen.takeStock("1 œuf")
        kitchen.check(line("Œufs").key, true)
        kitchen.check(line("Savon").key, true)
        kitchen.putAway()

        assertEquals(listOf("Œufs 4", "Savon"), items(state.stock))
        assertEquals(listOf("Crème 20 cl"), toBuy())
        assertTrue(state.extras.isEmpty() && state.cart.isEmpty())
    }

    @Test fun `on l'a deja retire l'ajout et couvre les repas`() {
        kitchen.addRecipe("Quiche : 4 œufs, sel", Moment.DINNER)
        kitchen.addExtras("6 œufs, savon")
        kitchen.alreadyHave(line("Œufs").key)
        kitchen.alreadyHave(line("Savon").key)
        assertEquals(listOf("Sel"), toBuy())
        assertEquals(listOf("Œufs 4"), items(state.stock))
    }

    // Repas

    @Test fun `un repas mange vide le placard sans passer sous zero, et s'annule`() {
        kitchen.addRecipe("Quiche : 4 œufs, 200 g farine, sel", Moment.DINNER)
        kitchen.takeStock("2 œufs, 1 kg farine, sel")
        kitchen.eat(state.planned.single().id)

        assertEquals(listOf("Farine 800 g", "Sel"), items(state.stock))
        assertEquals(now, state.eaten.single().eatenAt)
        assertEquals("Quiche", kitchen.message.value?.rate)

        kitchen.undo()
        assertEquals(listOf("Œufs 2", "Farine 1 kg", "Sel"), items(state.stock))
        assertEquals(1, state.planned.size)
    }

    @Test fun `une recette connue se passe d'ingredients, une inconnue les demande`() {
        assertTrue(kitchen.addRecipe("shakshuka", Moment.DINNER))
        assertTrue(state.planned.single().base.isNotEmpty())
        assertFalse(kitchen.addRecipe("Plat de mamie", Moment.DINNER))
        assertEquals(1, state.planned.size)
    }

    @Test fun `un seul vote par repas, le meme vote l'efface`() {
        kitchen.rate("Quiche", 4)
        kitchen.rate("quiche", 5)
        assertEquals(5, state.stars("Quiche"))
        assertEquals(1, state.ratings.size)
        kitchen.rate("Quiche", 5)
        assertEquals(0, state.stars("Quiche"))
    }

    // Idées

    @Test fun `le livre est complet et chaque aliment y garde une seule unite`() {
        Moment.entries.forEach { moment -> assertTrue(RECIPE_BOOK.count { it.moment == moment } > moment.ideas) }
        val used = RECIPE_BOOK.flatMap { it.ingredients }
        assertEquals(emptyList<String>(), used.filter { it.food !in FOODS }.map { it.name })
        val mixed = used.filter { it.quantity != null }.groupBy { it.food }.filter { (_, l) -> l.map { it.unit }.distinct().size > 1 }
        assertEquals(emptySet<String>(), mixed.keys)
        assertEquals(RECIPE_BOOK.size, RECIPE_BOOK.map { foodKey(it.name) }.distinct().size)
        assertEquals(emptySet<String>(), RECEIPT_WORDS.keys - FOODS.values.map { it.name }.toSet())
    }

    @Test fun `quatorze diners differents, et les produits frais servent plusieurs fois`() {
        kitchen.suggest(Moment.DINNER)
        val ideas = state.ideas.map { it.recipe }
        assertEquals(14, ideas.distinctBy { it.name }.size)
        val fresh = ideas.flatMap { r -> r.ingredients.map { it.food }.filter { FOODS[it]?.perishable == true } }.groupingBy { it }.eachCount()
        assertTrue("$fresh", fresh.count { it.value >= 2 } >= fresh.size * 2 / 3)
        assertTrue(ideas.mapNotNull { proteinOf(it.ingredients) }.distinct().size >= 4)
    }

    @Test fun `ni plat refuse, mal note ou recent, ni aliment a eviter`() {
        kitchen.refuse("Shakshuka")
        kitchen.rate("Bolognaise aux légumes cachés", 2)
        kitchen.setAvoided("poulet, champignon")
        kitchen.addRecipe("Quiche aux poireaux", Moment.DINNER)
        kitchen.eat(state.planned.single().id)
        kitchen.suggest(Moment.DINNER)

        val ideas = state.ideas.map { it.recipe }
        assertEquals(14, ideas.size)
        assertTrue(ideas.none { it.name in listOf("Shakshuka", "Bolognaise aux légumes cachés", "Quiche aux poireaux") })
        assertTrue(ideas.none { r -> r.ingredients.any { it.name in listOf("Poulet", "Champignons") } })
    }

    @Test fun `les idees cochees restent quand on en redemande, puis passent au menu`() {
        kitchen.suggest(Moment.DINNER)
        val first = state.ideas.map { it.recipe.name }
        kitchen.pick(first[3], true)
        kitchen.suggest(Moment.DINNER)
        assertEquals(14, state.ideas.size)
        assertTrue(state.ideas.single { it.picked }.recipe.name == first[3])
        assertTrue(state.ideas.count { it.recipe.name !in first } >= 10)

        val expected = productsToAdd(state)
        kitchen.planPicked()
        assertEquals(listOf(first[3]), state.planned.map { it.name })
        assertEquals(expected, toBuy().size)
        assertEquals(13, state.ideas.size)
    }

    // Ticket

    private val ticket = listOf(
        "PRISMA", "p. 010 123 4567", "30.12.2026 14:35", "K1 M12345/8",
        "KEVYTMAITO 1L 2,10", "2 KPL 1,05 €/KPL", "BANAANI 0,87", "0,585 KG 1,49 €/KG", "KANANMUNA M10 2,59",
        "RYPSIPORSAS 4,20", "NAUDAN JAUHELIHA 400G 4,95", "OMENAMEHU 1L 1,79", "TOMAATIT 1,20", "PERUNALASTU 2,00",
        "PANTTI 0,40", "S-ETUKORTTI ALENNUS -0,50", "YHTEENSÄ 19,60", "KORTTI 19,60", "ALV 14,00 % 2,40",
    )

    private fun read() = kitchen.receipt.value.orEmpty().map { "${it.name} ${it.amount} ${it.unit.label}" }

    @Test fun `un ticket finlandais devient des articles en francais`() {
        kitchen.readReceipt(ticket)
        assertEquals(
            listOf(
                "Lait 2000 ml", "Bananes 3 pièce", "Œufs 10 pièce", "Rypsiporsas 1 pièce", "Bœuf haché 400 g", "Jus 1000 ml",
                "Tomates 1 pièce", "Chips 1 pièce",
            ),
            read(),
        )
        assertEquals(listOf("BANAANI"), kitchen.receipt.value!!.filter { it.estimated }.map { it.ticket })
        assertEquals(listOf("RYPSIPORSAS"), kitchen.receipt.value!!.filter { it.unknown }.map { it.ticket })
        assertTrue(state.stock.isEmpty())
    }

    @Test fun `les mots composes finnois se lisent par la fin`() {
        fun name(text: String) = recognizeFood(text)?.name
        assertEquals("Lait de coco", name("KOOKOSMAITO 400ML"))
        assertEquals("Chocolat", name("FAZER MAITOSUKLAA"))
        assertEquals("Ail", name("VALKOSIPULI"))
        assertEquals("Fromage blanc", name("MAITORAHKA 250G"))
        assertEquals("Pain de seigle", name("RUISLEIPÄ"))
        assertEquals("Beurre", name("VALIO VOI 500G"))
        assertEquals("Pommes", name("POMMES GOLDEN"))
        assertNull(name("KURKKUPASTILLI"))
    }

    @Test fun `le nom et le prix lus separement se retrouvent sur une ligne`() {
        val rows = receiptRows(
            listOf(
                TextBox("1,05", 400f, 103f, 20f), TextBox("LEIPÄ", 10f, 130f, 20f), TextBox("MAITO", 10f, 99f, 20f),
                TextBox("2,30", 400f, 127f, 20f),
            )
        )
        assertEquals(listOf("MAITO 1,05", "LEIPÄ 2,30"), rows)
    }

    @Test fun `un ticket relu remplit le placard, et la liste garde ce qui manque`() {
        kitchen.addRecipe("Crêpes : 1 l lait, 12 œufs", Moment.BREAKFAST)
        kitchen.addExtras("bananes, savon")
        kitchen.check(line("Lait").key, true)
        kitchen.readReceipt(ticket)
        val lines = kitchen.receipt.value!!
        lines.filter { it.name !in listOf("Lait", "Œufs", "Bananes") }.forEach { kitchen.removeReceiptLine(it.id) }
        kitchen.editReceipt(lines.first { it.name == "Bananes" }.copy(amount = "4"))
        kitchen.storeReceipt()

        assertEquals(listOf("Lait 2 l", "Bananes 4", "Œufs 10"), items(state.stock))
        assertEquals(listOf("Œufs 2", "Savon"), toBuy())
        assertTrue(state.cart.isEmpty())
        assertNull(kitchen.receipt.value)
        kitchen.undo()
        assertTrue(state.stock.isEmpty())
    }

    @Test fun `une photo sans article le dit`() {
        kitchen.readReceipt(listOf("Bonjour"))
        assertNull(kitchen.receipt.value)
        assertTrue(kitchen.message.value!!.text.startsWith("Je ne lis aucun article"))
    }

    // Textes à partager et enregistrement

    @Test fun `la note et la demande Prisma ne contiennent que ce qui reste a prendre`() {
        kitchen.addExtras("6 œufs, 1 l lait, bougies")
        kitchen.check(line("Lait").key, true)
        assertEquals("Œufs, 6\nBougies", shoppingNote(state))
        val request = prismaRequest(state)
        assertTrue(request.endsWith("- kananmuna = Œufs, 6\n- (à traduire) = Bougies"))
        assertTrue("Arrête-toi avant le paiement" in request)
        assertEquals("https://www.s-kaupat.fi/hakutulokset?queryString=kes%C3%A4kurpitsa", prismaSearch("kesäkurpitsa"))
    }

    @Test fun `tout est relu apres redemarrage`() {
        kitchen.addRecipe("Quiche : 4 œufs, sel", Moment.LUNCH)
        kitchen.eat(state.planned.single().id)
        kitchen.rate("Quiche", 4)
        kitchen.again(state.eaten.single().id)
        kitchen.addExtras("savon")
        kitchen.takeStock("500 g riz")
        kitchen.check(line("Savon").key, true)
        kitchen.setAvoided("noix")
        kitchen.suggest(Moment.BREAKFAST)
        assertEquals(state, KitchenStore(file).load())
    }

    @Test fun `un fichier illisible est mis de cote`() {
        file.writeText("{abîmé")
        assertNull(KitchenStore(file).load())
        assertEquals("{abîmé", File(file.path + ".illisible").readText())
    }
}
