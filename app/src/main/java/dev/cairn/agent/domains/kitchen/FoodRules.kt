package dev.cairn.agent.domains.kitchen

import kotlin.math.ceil
import kotlin.math.round

/** Les 14 allergènes à déclarer en Europe. [trait] : leur nom dans aliments.txt. */
enum class Allergen(val label: String, internal val trait: String) {
    GLUTEN("Gluten", "gluten"), MILK("Lait", "lait"), EGG("Œufs", "oeuf"), PEANUT("Arachides", "arachide"), NUTS("Fruits à coque", "noix"),
    FISH("Poisson", "poisson"), CRUSTACEAN("Crustacés", "crustacé"), MOLLUSC("Mollusques", "mollusque"), SOY("Soja", "soja"),
    SESAME("Sésame", "sésame"), MUSTARD("Moutarde", "moutarde"), CELERY("Céleri", "céleri"), LUPIN("Lupin", "lupin"), SULPHITE("Sulfites", "sulfite"),
}

internal val MEATS = setOf("porc", "boeuf", "volaille", "viande")
private val SEAFOOD = setOf("poisson", "crustacé", "mollusque")

enum class Diet(val label: String, val note: String, internal val excluded: Set<String>) {
    ALL("Tout", "Tous les aliments.", emptySet()),
    FLEXITARIAN("Flexitarien", "Peu de viande : environ un quart des idées au plus.", emptySet()),
    PESCATARIAN("Pescétarien", "Pas de viande. Poisson, œufs et laitages oui.", MEATS),
    VEGETARIAN("Végétarien", "Ni viande, ni poisson. Le parmesan contient de la présure animale.", MEATS + SEAFOOD),
    VEGAN("Végane", "Aucun produit animal, miel compris. Vérifie le pain et les pâtes toutes prêtes.", MEATS + SEAFOOD + setOf("lait", "oeuf", "miel")),
}

enum class Without(val label: String, internal val trait: String) {
    GLUTEN("Sans gluten", "gluten"), MILK("Sans lait", "lait"), PORK("Sans porc", "porc")
}

/** Ce que la famille mange. Les allergies sont plus strictes que le régime : elles écartent aussi ce qui peut en contenir. */
data class FoodRules(
    val diet: Diet = Diet.ALL,
    val without: Set<Without> = emptySet(),
    val allergies: Set<Allergen> = emptySet(),
    /** Écrites à la main : « fraise », « kiwi ». */
    val otherAllergies: List<String> = emptyList(),
    /** Null : peu importe. */
    val maxMinutes: Int? = 60,
)

/** Ce que l'on sait d'un aliment du livre. */
internal class FoodFacts(
    val id: String,
    val name: String,
    private val unit: MeasureUnit,
    /** Allergènes, viandes et poissons qu'il contient. */
    val contains: Set<String>,
    /** Allergènes possibles selon la marque. */
    val mayContain: Set<String>,
    val cost: Int,
    /** Premier et dernier mois de saison. */
    private val season: Pair<Int, Int>?,
    flags: String,
    hidden: String,
) {
    val key = foodKey(name)
    val fresh = 'f' in flags
    /** Fond de placard, jamais compté. */
    val cupboard = 'b' in flags
    val vegetable = 'v' in flags
    val plantProtein = 'p' in flags
    /** Son nom et ce qu'il cache, pour les allergies écrites à la main. */
    val words: Set<String> = (key.split('-') + hidden.split(' ').filter { it.isNotEmpty() }.map(::foodKey)).toSet()

    fun inSeason(month: Int): Boolean {
        val (from, to) = season ?: return true
        return if (from <= to) month in from..to else month >= from || month <= to
    }

    /** Quantité arrondie à ce qui s'achète : les combinaisons donnent des « 2,1 poireaux ». */
    fun ingredient(quantity: Double?) = Ingredient(
        name, quantity?.let { if (unit.isMeasured) maxOf(10.0, round(it / 10) * 10) else maxOf(1.0, ceil(it - 0.2)) },
        unit, FOODS.getValue(key).aisle,
    )
}

private fun String.traits() = split(' ').filter { it.isNotEmpty() }.toSet()

private val ALL_FACTS: List<FoodFacts> by lazy {
    bookLines("aliments.txt") { f ->
        val season = f[6].split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }?.let { it[0] to it[1] }
        val contains = f[3].traits() + if (f[0] == "miel") setOf("miel") else emptySet()
        FoodFacts(f[0], f[1], MeasureUnit.valueOf(f[2]), contains, f[4].traits(), f[5].toInt(), season, f[7], f[8])
    }
}
internal val FACTS_BY_ID by lazy { ALL_FACTS.associateBy { it.id } }
/** Par [foodKey]. */
internal val FACTS by lazy { ALL_FACTS.associateBy { it.key } }

/** Pour un aliment absent du livre, les mots qui trahissent un allergène. Lus sans accents. */
private val CLUES: Map<String, Regex> = mapOf(
    "gluten" to "pain|baguette|brioche|croissant|biscuit|biscotte|gateau|cookie|cracker|cereale|muesli|avoine|ble|farine|pate a|pates?\\b(?! de fruit)|pizza|quiche|crepe|gaufre|couscous|semoule|boulgour|nouille|spaghetti|tagliatelle|macaroni|lasagne|ravioli|tortellini|cannelloni|gnocchi|chapelure|pane|nugget|biere|seigle|orge|toast|wrap|sandwich|croque|burger|croquette",
    "lait" to "lait(?! (d.? ?)?(de )?(avoine|coco|soja|amande|riz))|beurre|creme(?! (de coco|solaire))|fromage|yaourt|yogourt|skyr|rahka|petits?.suisse|kefir|mozzarella|emmental|gruyere|comte|parmesan|feta|chevre|ricotta|mascarpone|halloumi|raclette|glace|brioche|croissant|biscuit|gateau|cookie|chocolat|bechamel|nesquik|cacao en poudre|pate a tartiner|margarine|puree|pizza|quiche|gratin|crepe|gaufre|croque|petits? pots?",
    "oeuf" to "oeufs?|mayonnaise|omelette|meringue|brioche|gateau|biscuit|cookie|crepe|gaufre|quiche|nugget|petits? pots?",
    "arachide" to "arachides?|cacahuetes?|muesli|cereale|chocolat|biscuit|cookie|cracker|satay",
    "noix" to "noix(?! de (coco|muscade|saint))|amandes?|noisettes?|cajou|pistaches?|pecan|macadamia|pesto|nutella|pate a tartiner|praline|muesli|cereale|chocolat|biscuit|cookie|gateau|glace",
    "poisson" to "poissons?|saumon|thon|cabillaud|colin|truite|hareng|sardines?|anchois|maquereau|surimi|tarama|sushi|worcestershire",
    "crustacé" to "crevettes?|crabe|homard|langoustines?|ecrevisses?|surimi|crustaces?",
    "mollusque" to "moules?|huitres?|calamars?|poulpe|coquilles?|saint.jacques|escargots?|seiche",
    "soja" to "soja|tofu|tempeh|miso|edamame|chocolat|biscuit|cookie|margarine",
    "sésame" to "sesame|houmous|tartinade|tahini?|halva|cracker|burger|falafel",
    "moutarde" to "moutarde|mayonnaise|vinaigrette|curry",
    "céleri" to "celeri|bouillon|curry|soupe|sauce tomate|petits? pots?",
    "lupin" to "lupin",
    "sulfite" to "vin|vinaigre|moutarde|fruits? secs?|raisins? secs?|abricots? secs?|cidre",
    "porc" to "porc|jambon|lardon|bacon|saucisse|saucisson|chorizo|merguez|cotelette|rosette|rillettes",
    "miel" to "miel\\b",
).mapValues { (_, words) -> Regex("\\b(?:$words)") }
private val PLANT_MILK = Regex("\\blait (?:d.? ?|de )(?:avoine|coco|soja|riz|amande)")

/** Aliments du livre cités en entier dans un nom libre : « Yaourt nature à la grecque ». */
private fun cited(key: String, plain: String): List<FoodFacts> {
    val words = key.split('-').toSet()
    // « Pâte à tartiner » n'est pas des pâtes, le lait de soja n'est pas du lait.
    val other = setOfNotNull("lait".takeIf { PLANT_MILK.containsMatchIn(plain) }, "pates".takeIf { "pates" !in plain })
    return FACTS.values.filter { food -> food.id !in other && food.key.split('-').all { it in words } }
}

/** Allergènes, viandes et poissons d'un aliment, connu ou deviné à son nom. Vrai : il en contient, faux : c'est possible. */
internal fun traitsOf(name: String): Map<String, Boolean> {
    val key = foodKey(name)
    FACTS[key]?.let { food -> return food.mayContain.associateWith { false } + food.contains.associateWith { true } }
    val plain = unaccented(name)
    val near = cited(key, plain)
    val kind = when (FOODS[key]?.protein) {
        Protein.MEAT, Protein.POULTRY -> mapOf("viande" to true)
        Protein.FISH -> mapOf("poisson" to true)
        else -> emptyMap()
    }
    return CLUES.filterValues { it.containsMatchIn(plain) }.mapValues { false } + near.flatMap { it.mayContain }.associateWith { false } +
        near.flatMap { it.contains }.associateWith { true } + kind
}

/** Une allergie du foyer dans un aliment. [sure] : il en contient ; sinon, selon la marque. */
data class Alert(val label: String, val sure: Boolean)

internal fun List<Alert>.text(): String {
    fun list(sure: Boolean) = filter { it.sure == sure }.joinToString { it.label.lowercase() }
    return listOf("contient : " to list(true), "peut contenir : " to list(false)).filter { it.second.isNotEmpty() }.joinToString(" ; ") { it.first + it.second }
}

private fun FoodRules.written() = otherAllergies.map { it to foodKey(it).split('-') }.filter { it.second != listOf("?") }

/** Les allergies du foyer que contient cet aliment. */
internal fun FoodRules.alerts(food: String): List<Alert> {
    if (allergies.isEmpty() && otherAllergies.isEmpty()) return emptyList()
    val traits = traitsOf(food)
    val key = foodKey(food)
    val words = FACTS[key]?.words ?: key.split('-').toSet()
    return allergies.sorted().mapNotNull { a -> traits[a.trait]?.let { Alert(a.label, it) } } +
        written().filter { (_, tokens) -> words.containsAll(tokens) }.map { Alert(it.first, true) }
}

/** Celles d'un plat : ses ingrédients, puis ce que laisse deviner son nom s'il n'est pas dans le livre. */
internal fun FoodRules.alerts(meal: String, ingredients: List<Ingredient>): List<Alert> {
    if (allergies.isEmpty() && otherAllergies.isEmpty()) return emptyList()
    val found = ingredients.flatMap { alerts(it.name) }
    val named = if (bookRecipe(meal) != null) emptyList() else alerts(meal).map { it.copy(sure = it.sure && it.label in otherAllergies) }
    return (found + named).groupBy { it.label }.map { (label, same) -> Alert(label, same.any { it.sure }) }
}

/** Ce que la famille accepte qu'on lui propose. À recréer quand l'état change. */
internal class RecipeFilter(private val state: KitchenState) {
    private val rules = state.rules
    private val excluded = rules.diet.excluded + rules.without.map { it.trait }
    private val avoided = state.avoided.map { "-${foodKey(it)}-" }
    private val banned: Set<String> = FACTS.values.filter { food ->
        food.contains.any { it in excluded } || rules.alerts(food.name).isNotEmpty() || avoided.any { it in "-${food.key}-" }
    }.map { it.key }.toSet()
    private val written = rules.otherAllergies.map { foodKey(it).split('-') }

    private fun acceptsName(key: String): Boolean {
        val rating = state.ratings[key]
        // « noix » écarte aussi « huile de noix » : mieux vaut trop écarter qu'une allergie.
        return rating?.refused != true && (rating?.stars ?: 0) !in 1..2 && avoided.none { it in "-$key-" } &&
            (written.isEmpty() || key.split('-').toSet().let { words -> written.none(words::containsAll) })
    }

    private fun inTime(minutes: Int?) = rules.maxMinutes == null || minutes == null || minutes <= rules.maxMinutes

    fun accepts(book: BookRecipe) = inTime(book.recipe.minutes) && book.facts.none { it.key in banned } && acceptsName(book.key)

    fun accepts(recipe: Recipe): Boolean = inTime(recipe.minutes) && acceptsName(foodKey(recipe.name)) &&
        rules.alerts(recipe.name, recipe.ingredients).isEmpty() && recipe.ingredients.none { item ->
            val food = "-${item.food}-"
            avoided.any { it in food } || (excluded.isNotEmpty() && traitsOf(item.name).any { (trait, sure) -> trait in excluded && (sure || FACTS[item.food] == null) })
        }
}
