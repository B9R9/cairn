package dev.cairn.agent.domains.kitchen

import dev.cairn.agent.domains.items.dayLabel
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.round

/** Rayons, dans l'ordre de la liste de courses. */
enum class Aisle(val label: String) {
    PRODUCE("Fruits et légumes"),
    MEAT("Viandes et poisson"),
    FRESH("Frais"),
    GROCERY("Épicerie et pain"),
    FROZEN("Surgelés"),
    OTHER("Autres"),
}

/** Les poids sont toujours en grammes et les volumes en millilitres, pour pouvoir s'additionner. */
enum class MeasureUnit(val label: String) {
    PIECE("pièce"), GRAM("g"), MILLILITER("ml"), PACK("paquet"), JAR("pot"), BOTTLE("bouteille"), CAN("boîte"), SLICE("tranche");

    val isMeasured get() = this == GRAM || this == MILLILITER
}

/** [quantity] nulle : on ne compte pas (sel, épices) ou on ne sait pas. */
data class Ingredient(val name: String, val quantity: Double?, val unit: MeasureUnit, val aisle: Aisle) {
    /** L'aliment, quelle que soit l'unité. */
    val food get() = foodKey(name)

    /** L'aliment dans son unité : seules les quantités de même clé s'additionnent. */
    val key get() = "$food/${unit.name}"
}

enum class Moment(val label: String, val plural: String, val ideas: Int) {
    DINNER("Dîner", "Dîners", 14),
    LUNCH("Déjeuner", "Déjeuners", 10),
    BREAKFAST("Petit déjeuner", "Petits déjeuners", 5),
    /** Jamais proposé avec les idées de la semaine. */
    DESSERT("Dessert", "Desserts", 0),
}

data class Meal(
    val id: Long,
    val name: String,
    val moment: Moment,
    val people: Int,
    /** Quantités de la recette, pour [basePeople] personnes : changer [people] plusieurs fois n'arrondit pas en chaîne. */
    val base: List<Ingredient>,
    val basePeople: Int,
    val eatenAt: Long? = null,
    /** Jour prévu, s'il a été dit. */
    val day: LocalDate? = null,
    /** Pour [basePeople] personnes, comme [base]. */
    val baseSteps: List<String> = emptyList(),
    val minutes: Int? = null,
) {
    val ingredients get() = scale(base, basePeople, people)
    val steps get() = scaleSteps(baseSteps, basePeople, people)
    fun asRecipe() = Recipe(name, moment, base, basePeople, baseSteps, minutes)
}

/** Un seul vote pour la famille. [stars] vaut 0 sans note. */
data class Rating(val name: String, val stars: Int = 0, val refused: Boolean = false)

/** Recette proposée, pas encore au menu. */
data class Idea(val recipe: Recipe, val picked: Boolean = false, val passed: Boolean = false)

data class KitchenState(
    /** Personnes à table par défaut, réglable ensuite repas par repas. */
    val people: Int = 4,
    val meals: List<Meal> = emptyList(),
    /** Ce qui est à la maison. */
    val stock: List<Ingredient> = emptyList(),
    /** Articles ajoutés à la main, sans repas. */
    val extras: List<Ingredient> = emptyList(),
    /** Clés des articles cochés pendant les courses. */
    val cart: Set<String> = emptySet(),
    /** Par [foodKey] du nom du repas. */
    val ratings: Map<String, Rating> = emptyMap(),
    /** Aliments à ne jamais proposer. */
    val avoided: List<String> = emptyList(),
    val ideas: List<Idea> = emptyList(),
    val rules: FoodRules = FoodRules(),
    /** Noms corrigés sur les tickets, par [ticketKey]. */
    val learned: Map<String, String> = emptyMap(),
) {
    /** Les repas datés d'abord, dans l'ordre des jours. */
    val planned get() = meals.filter { it.eatenAt == null }.sortedWith(compareBy(nullsLast()) { it.day })
    fun known() = meals.flatMap { it.base } + extras + stock
    val eaten get() = meals.filter { it.eatenAt != null }.sortedByDescending { it.eatenAt }
    fun stars(meal: String) = ratings[foodKey(meal)]?.stars ?: 0
}

/** Les repas qui ont leur place chaque jour ; les autres se prennent quand on veut. */
internal val DAILY = listOf(Moment.LUNCH, Moment.DINNER)
internal const val WEEK = 7

/** Le premier jour sans repas à ce moment, à partir de [now]. Null pour un petit déjeuner ou un dessert. */
internal fun freeDay(meals: List<Meal>, moment: Moment, now: LocalDateTime): LocalDate? {
    if (moment !in DAILY) return null
    val taken = meals.filter { it.eatenAt == null && it.moment == moment }.mapNotNull { it.day }.toSet()
    // Trop tard pour prévoir le repas du jour.
    val over = now.hour >= if (moment == Moment.LUNCH) 14 else 21
    return generateSequence(now.toLocalDate().plusDays(if (over) 1 else 0)) { it.plusDays(1) }.first { it !in taken }
}

/** « demain, dîner », dans une phrase. */
internal fun mealTime(day: LocalDate, moment: Moment, today: LocalDate) =
    dayLabel(day, today).replaceFirstChar { it.lowercase() } + ", " + moment.label.lowercase()

private val SMALL_WORDS = setOf("de", "du", "des", "d", "la", "le", "les", "l", "a", "au", "aux")

internal fun unaccented(text: String) =
    Normalizer.normalize(text.lowercase().replace("œ", "oe"), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** « Pommes de terre » et « pomme de terre » donnent la même clé. */
internal fun foodKey(name: String): String =
    unaccented(name).split(Regex("[^a-z0-9]+"))
        .filter { it.isNotEmpty() && it !in SMALL_WORDS }
        .joinToString("-") { if (it.length > 3) it.replace(Regex("[sx]$"), "") else it }
        .ifEmpty { "?" }

internal fun scale(base: List<Ingredient>, from: Int, to: Int): List<Ingredient> =
    if (from == to) base else base.map { item ->
        val exact = item.quantity?.let { it * to / from } ?: return@map item
        item.copy(
            quantity = if (item.unit.isMeasured) maxOf(5.0, round(exact / 5) * 5) else maxOf(1.0, ceil(exact - 0.01))
        )
    }

internal fun Double.tidy() = round(this * 100) / 100

internal fun decimal(value: Double): String {
    val tidy = value.tidy()
    return (if (tidy % 1.0 == 0.0) tidy.toLong().toString() else tidy.toString()).replace('.', ',')
}

/** « 1,5 kg », « 20 cl », « 2 boîtes », ou rien si la quantité n'est pas connue. */
internal fun quantityLabel(quantity: Double?, unit: MeasureUnit): String = when {
    quantity == null -> ""
    unit == MeasureUnit.GRAM -> if (quantity >= 1000) "${decimal(quantity / 1000)} kg" else "${decimal(quantity)} g"
    unit == MeasureUnit.MILLILITER -> if (quantity >= 1000) "${decimal(quantity / 1000)} l" else "${decimal(quantity / 10)} cl"
    unit == MeasureUnit.PIECE -> decimal(quantity)
    else -> "${decimal(quantity)} ${unit.label}${if (quantity >= 2) "s" else ""}"
}

internal fun Ingredient.quantityLabel() = quantityLabel(quantity, unit)
