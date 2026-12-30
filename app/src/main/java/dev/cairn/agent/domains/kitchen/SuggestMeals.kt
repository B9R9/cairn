package dev.cairn.agent.domains.kitchen

private const val RECENT_MILLIS = 14 * 24 * 60 * 60 * 1000L

/** Le livre intégré, et les recettes de la famille déjà mises au menu. */
internal fun recipes(state: KitchenState): List<Recipe> {
    val own = state.meals.filter { it.base.isNotEmpty() }.sortedByDescending { it.id }.map { Recipe(it.name, it.moment, it.base, it.basePeople) }
    return (own + RECIPE_BOOK).distinctBy { foodKey(it.name) }
}

private fun List<Ingredient>.perishable() = filter { FOODS[it.food]?.perishable == true }.map { it.food }.toSet()

/**
 * Plus d'idées que de repas, construites sur les mêmes produits frais pour ne rien laisser perdre.
 * Les idées cochées restent ; les autres sont remplacées autant que possible.
 */
internal fun suggestMeals(state: KitchenState, moment: Moment, now: Long): List<Idea> {
    val kept = state.ideas.filter { it.picked && it.recipe.moment == moment }
    val seen = state.ideas.filter { !it.picked }.map { foodKey(it.recipe.name) }.toSet()
    val busy = (state.planned.map { it.name } + kept.map { it.recipe.name }).map(::foodKey).toSet()
    val recent = state.eaten.filter { now - it.eatenAt!! < RECENT_MILLIS }.map { foodKey(it.name) }.toSet()
    val avoided = state.avoided.map(::foodKey)
    fun Recipe.isWelcome(): Boolean {
        val rating = state.ratings[foodKey(name)]
        // « noix » écarte aussi « huile de noix » : mieux vaut trop écarter qu'une allergie.
        val foods = ingredients.map { "-${it.food}-" } + "-${foodKey(name)}-"
        return rating?.refused != true && (rating?.stars ?: 0) !in 1..2 && avoided.none { a -> foods.any { "-$a-" in it } }
    }

    val home = state.stock.map { it.food }.toSet()
    val fresh = (state.planned.flatMap { it.base } + state.ideas.filter { it.picked }.flatMap { it.recipe.ingredients } + state.stock)
        .perishable().toMutableSet()
    val proteins = (state.planned.filter { it.moment == moment }.map { it.base } + kept.map { it.recipe.ingredients })
        .mapNotNull(::proteinOf).toMutableList()
    val left = recipes(state).filter { it.moment == moment && foodKey(it.name) !in busy && it.isWelcome() }.toMutableList()

    fun score(recipe: Recipe): Int {
        val key = foodKey(recipe.name)
        val foods = recipe.ingredients.perishable()
        val protein = proteinOf(recipe.ingredients)
        return 3 * foods.count { it in fresh } - 2 * foods.count { it !in fresh } +
            2 * recipe.ingredients.count { it.food in home } +
            (if (state.stars(recipe.name) >= 4) 4 else 0) -
            2 * proteins.count { it == protein } -
            (if (moment != Moment.BREAKFAST && key in recent) 100 else 0) -
            (if (key in seen) 30 else 0)
    }
    return kept + buildList {
        while (size < moment.ideas - kept.size && left.isNotEmpty()) {
            val best = left.maxBy(::score)
            left -= best
            add(Idea(best))
            fresh += best.ingredients.perishable()
            proteinOf(best.ingredients)?.let { proteins += it }
        }
    }
}

/** Pourquoi cette idée va avec les autres : un produit frais partagé, ou déjà à la maison. */
internal fun reasonFor(recipe: Recipe, state: KitchenState): String? {
    val foods = recipe.ingredients.filter { FOODS[it.food]?.perishable == true }
    foods.find { item -> state.stock.any { it.food == item.food } }?.let { return "${it.name} déjà à la maison" }
    val others = state.planned.map { it.name to it.base } + state.ideas.map { it.recipe.name to it.recipe.ingredients }
    return foods.map { item -> item to others.filter { (name, list) -> name != recipe.name && list.any { it.food == item.food } } }
        .maxByOrNull { it.second.size }?.takeIf { it.second.isNotEmpty() }
        ?.let { (item, meals) -> "${item.name} aussi dans : ${meals.first().first}" }
}

/** Articles que les idées cochées ajouteraient à la liste. */
internal fun productsToAdd(state: KitchenState): Int {
    val picked = state.ideas.filter { it.picked }.map { Meal(-1, it.recipe.name, it.recipe.moment, state.people, it.recipe.ingredients, it.recipe.people) }
    return shoppingList(state.copy(meals = state.meals + picked)).toBuy.size - shoppingList(state).toBuy.size
}
