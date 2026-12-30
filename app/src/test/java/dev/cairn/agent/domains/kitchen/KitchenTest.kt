package dev.cairn.agent.domains.kitchen

import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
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
    private val kitchen by lazy { ManageKitchen(KitchenStore(file), Random(7)) { now } }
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
        assertTrue(kitchen.addRecipe("croque-monsieur", Moment.DINNER))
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
        assertTrue(RECIPE_BOOK.count { !it.combined } > 150)
        Moment.entries.forEach { moment -> assertTrue(RECIPE_BOOK.count { moment in it.moments && !it.combined } >= moment.ideas) }
        val used = RECIPE_BOOK.flatMap { it.recipe.ingredients }
        val mixed = used.groupBy { it.food }.filter { (_, l) -> l.map { it.unit }.distinct().size > 1 }
        assertEquals(emptySet<String>(), mixed.keys)
        assertEquals(RECIPE_BOOK.size, RECIPE_BOOK.map { it.key }.distinct().size)
        assertEquals(emptyList<String>(), RECIPE_BOOK.filter { b -> b.recipe.steps.isEmpty() || b.recipe.steps.any { it.isBlank() } }.map { it.recipe.name })
        assertEquals(emptySet<String>(), RECEIPT_WORDS.keys - FOODS.values.map { it.name }.toSet())
    }

    @Test fun `quatorze diners differents, et les produits frais servent plusieurs fois`() {
        kitchen.suggest(Moment.DINNER)
        val ideas = state.ideas.map { bookRecipe(it.recipe.name)!! }
        assertEquals(14, ideas.distinctBy { it.key }.size)
        assertTrue(ideas.all { it.recipe.minutes!! <= 60 })
        val fresh = ideas.flatMap { r -> r.facts.filter { it.fresh }.map { it.key } }.groupingBy { it }.eachCount()
        assertTrue("$fresh", fresh.count { it.value >= 2 } * 2 >= fresh.size)
        assertTrue(ideas.map { it.kind }.distinct().size >= 5)
        assertTrue(ideas.count { it.combined } <= 9)
    }

    @Test fun `ni plat refuse, mal note ou prevu, ni aliment a eviter`() {
        kitchen.refuse("Gratin de courgettes")
        kitchen.rate("Minestrone", 2)
        kitchen.setAvoided("poulet, champignon")
        kitchen.addRecipe("Croque-monsieur", Moment.DINNER)
        repeat(5) {
            kitchen.suggest(Moment.DINNER)
            val ideas = state.ideas.map { it.recipe }
            assertEquals(14, ideas.size)
            assertTrue(ideas.none { it.name in listOf("Gratin de courgettes", "Minestrone", "Croque-monsieur") })
            assertTrue(ideas.none { r -> r.ingredients.any { it.name in listOf("Poulet", "Poulet haché", "Champignons") } })
        }
    }

    // Régimes et allergies

    private fun offered() = searchBook(state).flatMap { it.recipe.ingredients }.map { it.name }.toSet()

    @Test fun `une allergie ecarte ce qui en contient et ce qui peut en contenir`() {
        kitchen.setRules(FoodRules(allergies = setOf(Allergen.MILK), maxMinutes = null))
        val foods = offered()
        assertTrue(foods.isNotEmpty())
        assertEquals(emptySet<String>(), foods.filter { name -> traitsOf(name).containsKey("lait") }.toSet())
        listOf("Lait", "Crème", "Beurre", "Pesto", "Pâte brisée", "Saucisses").forEach { assertFalse(it, it in foods) }

        kitchen.suggest(Moment.DINNER)
        assertTrue(state.ideas.isNotEmpty() && state.ideas.all { state.rules.alerts(it.recipe.name, it.recipe.ingredients).isEmpty() })
    }

    @Test fun `chaque allergene ecarte des recettes sans vider le livre`() {
        Allergen.entries.forEach { a ->
            val rules = FoodRules(allergies = setOf(a), maxMinutes = null)
            val left = searchBook(KitchenState(rules = rules))
            assertTrue(a.name, left.size > 100)
            assertTrue(a.name, left.none { b -> b.facts.any { a.trait in it.contains || a.trait in it.mayContain } })
        }
    }

    @Test fun `une allergie ecrite a la main voit aussi ce que cache un produit`() {
        kitchen.setRules(FoodRules(otherAllergies = listOf("ail", "fraises")))
        val foods = offered()
        listOf("Ail", "Pesto", "Sauce à pizza", "Fruits rouges").forEach { assertFalse(it, it in foods) }
        assertEquals("contient : ail", state.rules.alerts("Pesto").text())
    }

    @Test fun `un plat allergene n'est pas ajoute, une recette ecrite l'est avec un avertissement`() {
        kitchen.setRules(FoodRules(allergies = setOf(Allergen.EGG)))
        assertFalse(kitchen.addRecipe("Gratin de courgettes", Moment.DINNER))
        assertTrue("pas ajouté" in kitchen.message.value!!.text)
        assertTrue(state.planned.isEmpty())

        assertTrue(kitchen.addRecipe("Omelette : 6 œufs", Moment.DINNER))
        assertTrue("allergie : contient : œufs" in kitchen.message.value!!.text)
        kitchen.addExtras("mayonnaise")
        assertTrue("Mayonnaise peut contenir : œufs" in kitchen.message.value!!.text)
    }

    @Test fun `un nom libre est compare aux aliments connus`() {
        val rules = FoodRules(allergies = setOf(Allergen.MILK, Allergen.GLUTEN))
        assertEquals("contient : lait", rules.alerts("Yaourt nature à la grecque").text())
        assertEquals("peut contenir : gluten", rules.alerts("Spaghettis").text())
        assertEquals("", rules.alerts("Lait de soja").text())
        assertEquals("", rules.alerts("Lait de riz").text())
        assertEquals("", rules.alerts("Pommes").text())
        assertEquals("contient : gluten", rules.alerts("Lait d'avoine").text())
        assertEquals("", rules.alerts("Pâte de fruits").text())
    }

    @Test fun `les regimes ecartent les bons aliments`() {
        fun foods(rules: FoodRules) = searchBook(KitchenState(rules = rules)).flatMap { it.recipe.ingredients }.map { it.name }.toSet()
        val pescatarian = foods(FoodRules(Diet.PESCATARIAN))
        assertTrue("Saumon" in pescatarian && "Poulet" !in pescatarian && "Pepperoni" !in pescatarian)
        val vegetarian = foods(FoodRules(Diet.VEGETARIAN))
        assertTrue("Œufs" in vegetarian && listOf("Saumon", "Crevettes", "Porc", "Blanc de dinde").none { it in vegetarian })
        val vegan = foods(FoodRules(Diet.VEGAN))
        assertTrue("Tofu" in vegan && listOf("Œufs", "Lait", "Miel", "Fromage", "Pesto").none { it in vegan })
        assertTrue(listOf("Saucisses", "Porc", "Pepperoni").none { it in foods(FoodRules(without = setOf(Without.PORK))) })
        kitchen.addRecipe("Pâtes de la famille : 200 g jambon, 300 g pâtes", Moment.DINNER)
        kitchen.setRules(FoodRules(Diet.VEGETARIAN))
        kitchen.suggest(Moment.DINNER)
        assertTrue(state.ideas.none { it.recipe.name == "Pâtes de la famille" })
    }

    @Test fun `un regime flexitarien limite la viande`() {
        kitchen.setRules(FoodRules(Diet.FLEXITARIAN))
        kitchen.suggest(Moment.DINNER)
        val meat = setOf("porc", "boeuf", "volaille")
        assertTrue(state.ideas.count { bookRecipe(it.recipe.name)!!.traits.any { t -> t in meat } } <= 4)
    }

    @Test fun `changer de regime retire les idees qui ne vont plus`() {
        kitchen.suggest(Moment.DINNER)
        kitchen.setRules(FoodRules(Diet.VEGAN))
        val filter = RecipeFilter(state)
        assertTrue(state.ideas.all { filter.accepts(it.recipe) })
    }

    // Le livre

    @Test fun `la recherche lit le nom et les ingredients`() {
        assertEquals("Croque-monsieur", searchBook(state, "croque monsieur").first().recipe.name)
        val found = searchBook(state, "poulet courgette")
        assertTrue(found.isNotEmpty() && found.all { b -> listOf("Poulet", "Courgettes").all { f -> b.facts.any { f in it.name } } })
        assertTrue(searchBook(state, moment = Moment.DESSERT).all { Moment.DESSERT in it.moments })
        assertTrue(searchBook(state, "xylophone").isEmpty())
    }

    @Test fun `un plat approchant est pris dans le livre`() {
        assertTrue(kitchen.addRecipe("minestrone", Moment.DINNER))
        assertTrue(kitchen.addRecipe("croque au thon", Moment.LUNCH))
        assertEquals(listOf("Minestrone", "Croque au thon"), state.planned.map { it.name })
        assertTrue(state.planned.all { it.steps.isNotEmpty() && it.minutes != null })
    }

    @Test fun `les quantites des etapes suivent le nombre de personnes`() {
        val steps = listOf("Ajoute 1,2 l d'eau et 80 cl de lait, 300 g de riz, 20 min à 200 °C.")
        assertEquals(listOf("Ajoute 0,6 l d'eau et 40 cl de lait, 150 g de riz, 20 min à 200 °C."), scaleSteps(steps, 4, 2))
        assertEquals(steps, scaleSteps(steps, 4, 4))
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

    @Test fun `une carte refusee ou acceptee laisse la place a la suivante, et peut revenir`() {
        kitchen.suggest(Moment.DINNER)
        val (first, second) = state.ideas.map { it.recipe.name }
        fun open() = state.ideas.filter { !it.picked && !it.passed }.map { it.recipe.name }
        kitchen.pick(first, false)
        kitchen.pick(second, true)
        assertEquals(12, open().size)
        kitchen.reopenIdea(first)
        assertEquals(first, open().first())
        assertEquals(state, KitchenStore(file).load())

        kitchen.pickForMe(Moment.DINNER)
        assertEquals(7, state.ideas.count { it.picked })
    }

    @Test fun `le meme plat n'est pas propose a deux moments`() {
        kitchen.suggest(Moment.DINNER)
        kitchen.suggest(Moment.LUNCH)
        assertEquals(24, state.ideas.map { foodKey(it.recipe.name) }.distinct().size)
    }

    // Semaine

    private val today get() = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    private fun at(hour: Int) { now = today.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }

    @Test fun `les repas choisis prennent les jours libres`() {
        at(10)
        kitchen.addRecipe("Quiche : 4 œufs")
        kitchen.suggest(Moment.DINNER)
        state.ideas.take(2).forEach { kitchen.pick(it.recipe.name, true) }
        kitchen.planPicked()
        assertEquals(listOf(0L, 1L, 2L).map(today::plusDays), state.planned.map { it.day })
        assertEquals(listOf(null), listOf(freeDay(state.meals, Moment.BREAKFAST, today.atTime(10, 0))))
    }

    @Test fun `trop tard pour un repas du jour, il passe au lendemain`() {
        at(22)
        kitchen.addRecipe("Quiche : 4 œufs")
        assertEquals(today.plusDays(1), state.planned.single().day)
    }

    @Test fun `un repas change de jour, et ceux sans jour se repartissent`() {
        at(10)
        kitchen.addRecipe("Quiche : 4 œufs")
        kitchen.addNote(KitchenTarget.MEAL, "Lasagnes")
        kitchen.addNote(KitchenTarget.MEAL, "Raclette")
        val quiche = state.planned.first { it.name == "Quiche" }
        kitchen.moveMeal(quiche.id, today.plusDays(1), Moment.DINNER)
        kitchen.spreadMeals()
        assertEquals(
            mapOf("Lasagnes" to today, "Quiche" to today.plusDays(1), "Raclette" to today.plusDays(2)),
            state.planned.associate { it.name to it.day },
        )
    }

    @Test fun `les etapes ecrites restent, et celles du livre peuvent revenir`() {
        kitchen.addRecipe("Minestrone")
        val id = state.planned.single().id
        val book = state.planned.single().steps
        kitchen.setMealPeople(id, 2)
        kitchen.setSteps(id, "1. Couper 200 g de carottes\n\n2) Cuire")
        assertEquals(listOf("Couper 200 g de carottes", "Cuire"), state.planned.single().steps)
        kitchen.setMealPeople(id, 4)
        assertEquals("Couper 400 g de carottes", state.planned.single().steps.first())
        kitchen.setSteps(id, "")
        assertEquals(book, state.planned.single().steps)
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

    @Test fun `une correction sert au ticket suivant`() {
        kitchen.readReceipt(ticket)
        val lines = kitchen.receipt.value!!
        kitchen.editReceipt(lines.first { it.ticket == "RYPSIPORSAS" }.copy(name = "Porc"))
        kitchen.editReceipt(lines.first { it.ticket == "KEVYTMAITO 1L" }.copy(name = "Lait écrémé"))
        kitchen.storeReceipt()

        kitchen.readReceipt(listOf("RYPSIPORSAS 500G 5,20", "KEVYTMAITO 1,5L 1,60", "BANAANI 0,87"))
        val next = kitchen.receipt.value!!
        assertEquals(listOf("Porc", "Lait écrémé", "Bananes"), next.map { it.name })
        assertTrue(next.none { it.unknown })
        assertEquals("500", next.first().amount)
        assertEquals(state, KitchenStore(file).load())
    }

    // Avec ce qu'il y a

    @Test fun `les recettes proposees ont au moins la moitie des ingredients a la maison`() {
        assertTrue(withStock(state, RECIPE_BOOK).isEmpty())
        val minestrone = bookRecipe("Minestrone")!!
        minestrone.recipe.ingredients.forEach { kitchen.takeStock(it.name) }
        val found = withStock(state, RECIPE_BOOK)
        assertTrue(found.first { it.book.key == minestrone.key }.missing.isEmpty())
        assertEquals(found.map { it.missing.isEmpty() }, found.map { it.missing.isEmpty() }.sortedDescending())
        assertTrue(found.size < RECIPE_BOOK.size)
    }

    // Sauvegarde

    @Test fun `une sauvegarde restauree remplace tout sauf les allergies`() {
        kitchen.addRecipe("Quiche : 4 œufs")
        val saved = kitchen.backup()
        kitchen.removeMeal(state.planned.single().id)
        kitchen.setRules(state.rules.copy(allergies = setOf(Allergen.MILK)))
        kitchen.restore(saved)
        assertEquals("Quiche", state.planned.single().name)
        assertEquals(setOf(Allergen.MILK), state.rules.allergies)
        kitchen.undo()
        assertTrue(state.planned.isEmpty())
    }

    @Test fun `un autre fichier ne change rien`() {
        kitchen.addExtras("savon")
        val before = state
        listOf(null, "", "bonjour", "{}", """{"v":1,"S":{}}""").forEach(kitchen::restore)
        assertEquals(before, state)
    }

    @Test fun `une photo sans article le dit`() {
        kitchen.readReceipt(listOf("Bonjour"))
        assertNull(kitchen.receipt.value)
        assertTrue(kitchen.message.value!!.text.startsWith("Je ne lis aucun article"))
    }

    // Textes à partager et enregistrement

    @Test fun `la note et la demande Prisma ne contiennent que ce qui reste a prendre`() {
        kitchen.addExtras("6 œufs, 1 l lait, aimants")
        kitchen.check(line("Lait").key, true)
        assertEquals("Œufs, 6\nAimants", shoppingNote(state))
        val request = prismaRequest(state)
        assertTrue(request.endsWith("- kananmuna = Œufs, 6\n- (à traduire) = Aimants"))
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
        kitchen.addRecipe("Minestrone", Moment.DINNER)
        kitchen.suggest(Moment.BREAKFAST)
        kitchen.setRules(FoodRules(Diet.FLEXITARIAN, setOf(Without.PORK), setOf(Allergen.LUPIN), listOf("kiwi"), null))
        assertEquals(state, KitchenStore(file).load())
    }

    @Test fun `les donnees d'avant les recettes detaillees se relisent`() {
        file.writeText(
            """{"people":3,"meals":[{"id":1,"name":"Quiche","moment":"DINNER","people":3,"basePeople":3,
            "base":[{"name":"Œufs","quantity":4,"unit":"PIECE","aisle":"FRESH"}]}],"stock":[],"extras":[],"cart":[],"ratings":[],"avoided":["noix"],"ideas":[]}"""
        )
        assertEquals(FoodRules(), state.rules)
        assertEquals(listOf("Quiche"), state.planned.map { it.name })
        assertTrue(state.planned.single().steps.isEmpty())
    }

    @Test fun `un fichier illisible est mis de cote`() {
        file.writeText("{abîmé")
        assertNull(KitchenStore(file).load())
        assertEquals("{abîmé", File(file.path + ".illisible").readText())
    }
}
