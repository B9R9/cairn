package dev.cairn.agent.domains.kitchen

import java.time.Instant
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.random.Random

/** Même quand presque tout est choisi, il reste de quoi hésiter. */
private const val FEWEST = 4
private const val RECENT_MILLIS = 14 * 24 * 60 * 60 * 1000L

/** Un plat possible, avec ce qui sert à le comparer aux autres. */
private class Candidate(val recipe: Recipe, val key: String, val facts: List<FoodFacts>, val combined: Boolean, val kind: String, traits: Set<String>) {
    val foods = facts.filter { !it.cupboard }
    val meat = MEATS.any { it in traits }
    val protein: String = (facts.firstNotNullOfOrNull { f -> PROTEINS.find { it in f.contains } })
        ?: facts.find { it.plantProtein }?.id ?: "légumes"
    val vegetables = foods.filter { it.vegetable }.map { it.key }
    var base = 0.0

    private companion object {
        val PROTEINS = MEATS + "poisson"
    }
}

private fun candidate(book: BookRecipe, moment: Moment) =
    Candidate(book.recipe.copy(moment = moment), book.key, book.facts, book.combined, book.kind, book.traits)

private fun candidate(own: Recipe): Candidate {
    val facts = own.ingredients.mapNotNull { FACTS[it.food] }
    val traits = own.ingredients.flatMap { item -> traitsOf(item.name).filterValues { it }.keys }.toSet()
    return Candidate(own, foodKey(own.name), facts, false, bookRecipe(own.name)?.kind ?: "maison", traits)
}

/** Ce que les étoiles disent de chaque aliment, entre -1 et 1. */
private fun tastes(state: KitchenState): Map<String, Double> {
    val votes = HashMap<String, MutableList<Double>>()
    state.ratings.values.filter { it.stars > 0 }.forEach { rating ->
        findRecipe(rating.name, state)?.ingredients.orEmpty().forEach { votes.getOrPut(it.food) { mutableListOf() } += (rating.stars - 3) / 2.0 }
    }
    return votes.mapValues { (_, l) -> l.sum() / (l.size + 1) }
}

/**
 * Plus d'idées que de repas, construites sur les mêmes produits frais pour ne rien laisser perdre.
 * Les idées cochées restent ; les autres sont remplacées autant que possible.
 */
internal fun suggestMeals(state: KitchenState, moment: Moment, now: Long, random: Random = Random.Default): List<Idea> {
    val filter = RecipeFilter(state)
    val month = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).monthValue
    val kept = state.ideas.filter { it.picked && it.recipe.moment == moment }
    val seen = state.ideas.filter { !it.picked }.map { foodKey(it.recipe.name) }.toSet()
    val elsewhere = state.ideas.filter { it.recipe.moment != moment }
    val busy = (state.planned.map { it.name } + (kept + elsewhere).map { it.recipe.name }).map(::foodKey).toSet()
    val recent = state.eaten.filter { now - it.eatenAt!! < RECENT_MILLIS }.map { foodKey(it.name) }.toSet()
    val home = state.stock.map { it.food }.toSet()
    val tastes = tastes(state)

    val own = state.meals.filter { it.base.isNotEmpty() && it.moment == moment }.sortedByDescending { it.id }.map { it.asRecipe() }
        .distinctBy { foodKey(it.name) }.filter(filter::accepts).map(::candidate)
    val ownKeys = own.map { it.key }.toSet()
    val left = (own + RECIPE_BOOK.filter { moment in it.moments && it.key !in ownKeys && filter.accepts(it) }.map { candidate(it, moment) })
        .filter { it.key !in busy }.toMutableList()

    left.forEach { c ->
        val stars = state.stars(c.recipe.name)
        c.base = random.nextDouble() * 3 + (if (c.combined) 0.0 else 2.6) + (if (stars > 0) (stars - 3) * 2.5 else 0.0) -
            c.foods.sumOf { it.cost } * 0.22 + c.foods.sumOf { f ->
                (tastes[f.key] ?: 0.0) * 1.6 + (if (f.key !in home) 0.0 else if (f.fresh) 1.4 else 0.5) - (if (f.inSeason(month)) 0.0 else 1.6)
            } - (if (moment == Moment.DINNER && c.vegetables.isEmpty()) 2.0 else 0.0) -
            (if (c.key in recent) 100.0 else 0.0) - (if (c.key in seen) 30.0 else 0.0)
    }

    val bought = HashMap<String, Int>()
    val count = HashMap<String, Int>()
    fun add(map: MutableMap<String, Int>, key: String) { map[key] = (map[key] ?: 0) + 1 }
    fun remember(c: Candidate) {
        add(count, "protéine ${c.protein}"); add(count, "plat ${c.kind}")
        c.vegetables.forEach { add(count, "légume $it") }
        if (c.combined) add(count, "combinaison")
        if (c.meat) add(count, "viande")
    }
    (state.planned.flatMap { it.base } + state.ideas.filter { it.picked && it.recipe.moment != moment }.flatMap { it.recipe.ingredients })
        .forEach { bought.putIfAbsent(it.food, 1) }
    kept.forEach { idea ->
        remember(bookRecipe(idea.recipe.name)?.let { candidate(it, moment) } ?: candidate(idea.recipe))
        idea.recipe.ingredients.forEach { add(bought, it.food) }
    }

    fun score(c: Candidate, taken: Int): Double {
        var s = c.base
        c.foods.forEach { f ->
            val times = bought[f.key]
            s += when {
                times == null -> if (!f.fresh) 0.0 else if (taken > 2) -0.9 else -0.2
                !f.fresh -> 0.25
                times < 3 -> 1.7
                times < 5 -> 0.6
                else -> -0.8
            }
        }
        val sameProtein = count["protéine ${c.protein}"] ?: 0
        val sameKind = count["plat ${c.kind}"] ?: 0
        s -= sameProtein * sameProtein * 1.1 + sameKind * sameKind * (if (moment == Moment.BREAKFAST) 0.3 else 1.2)
        c.vegetables.forEach { s -= maxOf(0, (count["légume $it"] ?: 0) - 1) * 1.3 }
        if (state.rules.diet == Diet.FLEXITARIAN && c.meat && (count["viande"] ?: 0) >= ceil(moment.ideas * 0.25)) s -= 40
        if (c.combined) s -= maxOf(0.0, (count["combinaison"] ?: 0) - moment.ideas * 0.5) * 2
        return s
    }
    return kept + buildList {
        while (size < maxOf(FEWEST, moment.ideas - kept.size) && left.isNotEmpty()) {
            val best = left.maxBy { score(it, size) }
            left -= best
            add(Idea(best.recipe))
            remember(best)
            best.foods.forEach { add(bought, it.key) }
        }
    }
}

/**
 * Le livre, les plats les plus proches du texte d'abord : chaque mot doit être dans le nom ou les ingrédients.
 * Ce que la famille ne mange pas n'y est pas.
 */
internal fun searchBook(state: KitchenState, text: String = "", moment: Moment? = null): List<BookRecipe> {
    val filter = RecipeFilter(state)
    val words = foodKey(text).split('-').filter { it != "?" }
    val stars = state.ratings.filterValues { it.stars > 0 }
    return RECIPE_BOOK.mapNotNull { book ->
        if ((moment != null && moment !in book.moments) || !filter.accepts(book)) return@mapNotNull null
        val name = book.key.split('-')
        var score = (if (book.combined) 0.0 else 3.0) + (stars[book.key]?.stars ?: 0)
        words.forEach { word ->
            score += when {
                word in name -> 3.0
                name.any { it.startsWith(word) } -> 2.0
                book.facts.any { food -> food.key.split('-').any { it.startsWith(word) } } -> 0.5
                else -> return@mapNotNull null
            }
        }
        if (words.isNotEmpty()) score -= name.size * 0.12
        book to score
    }.sortedByDescending { it.second }.map { it.first }
}

/** Pourquoi cette idée va avec les autres : un produit frais partagé, ou déjà à la maison. */
internal fun reasonFor(recipe: Recipe, state: KitchenState): String? {
    val foods = recipe.ingredients.filter { FOODS[it.food]?.perishable == true }
    foods.find { item -> state.stock.any { it.food == item.food } }?.let { return "${it.name} déjà à la maison" }
    val others = state.planned.map { it.name to it.base } + state.ideas.filter { it.picked }.map { it.recipe.name to it.recipe.ingredients }
    return foods.map { item -> item to others.filter { (name, list) -> name != recipe.name && list.any { it.food == item.food } } }
        .maxByOrNull { it.second.size }?.takeIf { it.second.isNotEmpty() }
        ?.let { (item, meals) -> "${item.name} aussi dans : ${meals.first().first}" }
}

/** Articles que les idées cochées ajouteraient à la liste. */
internal fun productsToAdd(state: KitchenState): Int {
    val picked = state.ideas.filter { it.picked }.map { Meal(-1, it.recipe.name, it.recipe.moment, state.people, it.recipe.ingredients, it.recipe.people) }
    return shoppingList(state.copy(meals = state.meals + picked)).toBuy.size - shoppingList(state).toBuy.size
}

/** Une recette et ce qu'il faudrait acheter en plus, hors fond de placard. */
internal data class Feasible(val book: BookRecipe, val missing: List<String>)

/** « Que cuisiner avec ça ? » : au moins la moitié des ingrédients sont là, les plus complètes d'abord. Les quantités ne sont pas vérifiées. */
internal fun withStock(state: KitchenState, recipes: List<BookRecipe>): List<Feasible> {
    val home = state.stock.map { it.food }.toSet()
    return recipes.mapNotNull { book ->
        val foods = book.facts.zip(book.recipe.ingredients).filter { !it.first.cupboard }
        val missing = foods.filter { it.first.key !in home }.map { it.second.name }
        if (foods.isEmpty() || missing.size * 2 > foods.size) null else Feasible(book, missing) to missing.size.toDouble() / foods.size
    }.sortedBy { it.second }.map { it.first }
}
