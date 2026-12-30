package dev.cairn.agent.domains.kitchen

/** Une ligne de courses. [quantity] : ce qu'il reste à acheter. */
data class ShoppingLine(
    val item: Ingredient,
    val quantity: Double?,
    /** Repas qui en ont besoin. */
    val meals: List<String>,
    /** Ajouté à la main. */
    val added: Boolean,
    /** Ce qu'il y a déjà à la maison sans suffire, ou dans une unité qui ne se compare pas. */
    val atHome: String? = null,
) {
    val key get() = item.key
    val label get() = quantityLabel(quantity, item.unit)
}

data class ShoppingList(val toBuy: List<ShoppingLine>, val atHome: List<ShoppingLine>)

/** La liste de la famille : repas prévus + ajouts − ce qui est à la maison. */
internal fun shoppingList(state: KitchenState): ShoppingList {
    val needs = LinkedHashMap<String, ShoppingLine>()
    fun need(item: Ingredient, meal: String?) {
        val line = needs[item.key] ?: ShoppingLine(item, null, emptyList(), added = false)
        val quantity = if (item.quantity == null) line.quantity else (line.quantity ?: 0.0) + item.quantity
        needs[item.key] = line.copy(
            quantity = quantity,
            meals = if (meal == null) line.meals else (line.meals + meal).distinct(),
            added = line.added || meal == null,
        )
    }
    state.planned.forEach { meal -> meal.ingredients.forEach { need(it, meal.name) } }
    state.extras.forEach { need(it, null) }

    val home = state.stock.groupBy { it.food }
    val (enough, toBuy) = needs.values.map { line ->
        val stock = home[line.item.food].orEmpty()
        val counted = stock.find { it.unit == line.item.unit && it.quantity != null }?.quantity
        val uncounted = stock.any { it.quantity == null }
        val left = line.quantity?.let { (it - (counted ?: 0.0)).tidy() }
        val covered = when {
            // Un article ajouté à la main ne disparaît que si la quantité comptée suffit.
            line.added -> left != null && left <= 0
            else -> uncounted || (left == null && stock.isNotEmpty()) || (left != null && left <= 0)
        }
        val note = stock.takeIf { it.isNotEmpty() }?.joinToString(" + ") { it.quantityLabel().ifEmpty { "un peu" } }
        covered to if (covered) line else line.copy(quantity = left, atHome = note)
    }.partition { it.first }
    val order = compareBy<ShoppingLine> { it.item.aisle }.thenBy { it.item.food }
    return ShoppingList(toBuy.map { it.second }.sortedWith(order), enough.map { it.second }.sortedWith(order))
}

private fun remaining(state: KitchenState) = shoppingList(state).toBuy.filter { it.key !in state.cart }

private fun ShoppingLine.text() = item.name + if (label.isEmpty()) "" else ", $label"

/** Une ligne par article, pour l'app de notes ou un message. */
internal fun shoppingNote(state: KitchenState): String = remaining(state).joinToString("\n") { it.text() }

internal fun finnish(item: Ingredient): String? = FOODS[item.food]?.finnish

internal const val PRISMA = "https://www.s-kaupat.fi"

internal fun prismaSearch(finnish: String) =
    "$PRISMA/hakutulokset?queryString=" + java.net.URLEncoder.encode(finnish, "UTF-8")

/** Demande à coller dans Claude sur ordinateur : lui seul remplit le panier, et il s'arrête avant le paiement. */
internal fun prismaRequest(state: KitchenState): String = """
Remplis mon panier Prisma sur $PRISMA avec mon navigateur.

Avant de commencer
- Je me connecte moi-même. Ne me demande jamais mon mot de passe. Si je ne suis pas connecté, arrête-toi et préviens-moi.
- Demande-moi quel magasin Prisma, puis si je veux le retrait ou la livraison, et quel créneau.

Pour chaque article
- Cherche le nom finnois, prends un produit courant au bon prix, au format le plus proche de la quantité.
- Si rien ne correspond, ne remplace pas : note-le pour me le dire à la fin.

À la fin
- Montre-moi le panier : articles, quantités, prix, total, et ce que tu n'as pas trouvé.
- Arrête-toi avant le paiement. Je vérifie et je paie moi-même.

Articles
""".trimStart() + remaining(state).joinToString("\n") { "- ${finnish(it.item) ?: "(à traduire)"} = ${it.text()}" }
