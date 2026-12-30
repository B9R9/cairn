package dev.cairn.agent.domains.kitchen

/** Où une note peut arriver dans Coursy. */
enum class KitchenTarget(val label: String) { LIST("Courses"), MEAL("Repas"), PANTRY("Placard") }

private val I = RegexOption.IGNORE_CASE

/** Pas de \b : son sens diffère entre la JVM et Android devant une lettre accentuée. */
private fun words(pattern: String) = Regex("(?<![\\p{L}'’])(?:$pattern)(?![\\p{L}])", I)

private const val NEED = "(?:il )?(?:nous |me )?(?:faut|faudra|faudrait)|(?:je|on) (?:dois|doit)|pense[rz]? (?:à|aux?)|(?:n['’])?oublie[rz]? pas(?: de)?|ne pas oublier(?: de)?|(?:j['’](?:ai|aurais)|on a|on aurait|nous avons) besoin (?:de|d['’])"
private const val BUY = "(?:r?acheter?|r?achète[rz]?|(?:re)?prendre|(?:re)?prends|commander?|r?ajoute[rz]?|mettre|mets|refaire le plein de)"
private val LIST_WORDS = "(?:à|a|sur|dans) (?:la |ma )?liste(?: de courses| des courses)?|(?:aux|dans les|sur les|à mes) courses"

/** « liste de courses : … » : tout ce qui suit est à acheter, connu ou non. */
internal val SHOPPING_HEAD = Regex("^(?:(?:la )?liste (?:de|des) courses|(?:les |faire les )?courses|(?:à |a )?acheter|coursy)\\s*[:,]\\s*", I)
/** « ajoute à la liste du café », « sur la liste mets du riz ». */
private val LIST_HEAD = Regex(
    "^(?:(?:r?ajoute|mets|note)[rz]? )?(?:à|a|sur|dans) (?:la |ma )liste(?: de courses| des courses)?(?: (?:r?ajoute|mets|note)[rz]?)?\\s*[:,]?\\s+(?!il |on )", I,
)
private val BUY_HEAD = Regex("^(?:(?:$NEED)\\s+)?$BUY\\s+", I)
private val MISSING_HEAD = Regex("^(?:il (?:nous |me )?)?manque(?: de)?\\s+|^(?:on|je|nous) manquo?n?s? (?:de\\s+|d['’])", I)
private val NEED_HEAD = Regex("^(?:$NEED)(?:\\s+|(?<=['’]))", I)
private val LIST_TAIL = Regex("\\s+(?:$LIST_WORDS)\\s*$", I)
private val OUT = Regex("(?<!\\p{L})(?:plus|à court|en panne|en rupture) (?:(?:de|du)(?!\\p{L})|d['’])", I)
private val ATE = Regex("^(?:(?:j['’]ai|on a|nous avons) (?:fini|terminé)|il n['’]y a plus que la fin) (?:de )?(?:le |la |les |l['’]|du )(.+)$", I)
private val EMPTY = Regex("^(?:le |la |les |l['’])(.+) (?:est|sont) (?:presque )?(?:fini|terminé|vide|épuisé)e?s?$", I)
private val NEITHER = Regex("plus ni (?:de |d['’])?(.+)$", I)

/** « on n'a plus rien pour le petit-déj, prends du lait » : seule la suite compte. */
private val NOTHING_LEFT = Regex("^(?:on n?['’]?a|j['’]ai|je n['’]ai|nous n['’]avons|il n['’]y a|y a) plus rien[^,]*, (?=\\S)", I)

/** « le sel est fini », « on n'a plus ni lait ni beurre » : ramené à « plus de sel ». */
private fun finished(text: String): String {
    val plain = text.replace(Regex("(?<!\\p{L})y['’]a(?!\\p{L})", I), "y a").replace(NOTHING_LEFT, "").replace(Regex("(?<!\\p{L})(?:presque|bientôt|quasiment) plus", I), "plus")
    (ATE.find(plain) ?: EMPTY.find(plain))?.let { return "plus de " + it.groupValues[1] }
    return NEITHER.replace(plain) { m -> m.groupValues[1].split(Regex(" ni (?:de |d['’])?", I)).joinToString(", ") { "plus de $it" } }
}

/** Il n'y en a plus : à racheter, même si la phrase est au passé. */
internal fun runsOut(text: String) = OUT.containsMatchIn(finished(text.trim()))

private val LEFT = Regex("^(?:il (?:nous |me )?reste|il y a encore|on a encore|on a déjà|dans le (?:placard|frigo))(?![\\p{L}])\\s*[:,]?\\s*", I)

private const val DAYS = "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche"
/** Le jour et le moment, qui ne font partie ni d'un article ni d'un plat. */
private val WHEN = words(
    "(?:(?:pour|de|à|le|ce|cet|cette) )?(?:après-demain|demain|aujourd['’]hui|$DAYS|soir|midi|matin|week-end)(?: (?:prochain|soir|midi|matin))?" +
        "|(?:pour |au |le |du )+(?:petit[- ]déjeuner|petit[- ]déj|déjeuner|dîner|diner|souper)"
)
private val PURPOSE = Regex("\\s+pour\\s+.*$", I)
private val SHOP = words("(?:à|a|au|chez) (?:prisma|magasin|supermarché|s-market|lidl|k-market|citymarket)")

/** Un rendez-vous ou un repas ailleurs n'est pas un plat à préparer. */
private val ELSEWHERE = words("avec|chez|resto|restaurant|réserver|réservation|invité|anniversaire")
private val CLOCK = Regex("\\d{1,2}\\s?h(?:\\d{2})?(?!\\p{L})|\\d{1,2}:\\d{2}|\\d{1,2} heures", I)

private val MEAL_HEAD = Regex(
    "^(?:(?:$NEED|j['’]aimerais|je voudrais|je veux|on veut|on voudrait)\\s+)?(?:(?:ce sera|ça sera|c['’]est)|(?:on|je) (?:se |me |nous )?(?:va |vais |pourrait |pourrais )?(?:mange(?:r)?|fait|fais|faire|cuisine(?:r)?|prépare(?:r)?|prévoit|prévois)" +
        "|manger|cuisiner|préparer|prévoir|prévois|faire|repas|menu|au menu|recette(?: de| d['’])?|dîner|diner|déjeuner|petit[- ]déjeuner)\\s*[:,]?\\s+", I,
)
private val EAT_HEAD = Regex("^(?:(?:$NEED)\\s+)?(?:(?:on|je) (?:va |vais )?mange(?:r)?|manger|cuisiner|repas|menu|au menu|recette)(?![\\p{L}])", I)
private val AT_TABLE = words("soir|midi|dîner|diner|déjeuner|souper")
private val DISH_ARTICLE = Regex("^(?:(?:un|une|des|du|de la|la|le|les)\\s+|(?:de )?l['’])", I)
private val DISHES = listOf(
    "lasagnes", "pizza", "pizzas", "quiche", "gratin", "soupe", "raclette", "crêpes", "curry", "risotto", "burgers", "hamburgers",
    "couscous", "tartiflette", "omelette", "chili", "ratatouille", "fondue", "tacos", "sushis", "paella", "blanquette", "hachis",
    "gnocchis", "ramen", "dhal", "bolognaise", "carbonara", "galettes", "poke", "velouté", "tajine", "moussaka", "pot-au-feu",
    "croque-monsieur", "falafels", "fajitas", "burritos", "enchiladas", "quesadillas", "nems", "samoussas", "bibimbap", "poutine", "choucroute", "cassoulet",
    "ravioli", "raviolis", "cannelloni", "cannellonis", "tortellini", "tortellinis", "minestrone", "gaspacho", "bouillabaisse", "potée", "bourguignon",
    "bœuf bourguignon", "parmentier", "purée", "gaufres", "pancakes", "wok", "maki", "makis", "pad thaï", "pho", "bo bun", "barbecue", "tarte", "tourte",
    "flammekueche", "pissaladière", "aligot", "truffade", "spaghettis bolognaise", "brochettes", "boulettes", "rôti", "couscoussier", "naans", "houmous",
    "kebab", "kebabs", "lohikeitto", "karjalanpiirakka", "hot-dogs", "wraps", "bagels", "nuggets", "steak-frites", "moules-frites", "poke bowl",
).map(::foodKey).toSet()

private fun isKnownFood(name: String, state: KitchenState, loose: Boolean): Boolean {
    val key = foodKey(name)
    fun matches(food: String) = key == food || (loose && key.startsWith("$food-"))
    return FOODS.keys.any(::matches) || (state.stock + state.extras + state.meals.flatMap { it.base }).any { matches(it.food) }
}

/** Ce que la note demande d'acheter, sans la tournure, le jour ni le magasin. */
private fun shoppingText(text: String): String {
    var rest = finished(text.trim()).replace(LIST_TAIL, "")
    for (head in listOf(SHOPPING_HEAD, LIST_HEAD, BUY_HEAD, MISSING_HEAD, NEED_HEAD)) {
        if (head.containsMatchIn(rest)) { rest = head.replace(rest, ""); break }
    }
    return rest.lines().joinToString("\n") { WHEN.replace(SHOP.replace(it, " "), " ").replace(PURPOSE, "").trim(' ', ',', '.').let(::separate) }
}

private val DICTATED = Regex("^(?:(?:des|du|de la|de|le|la|les|et|un|une)\\s+|(?:de l|d|l)['’])", I)

/** Une dictée n'a pas de virgules : « lait beurre œufs » devient trois articles, si tous les mots sont connus. */
private fun separate(text: String): String {
    if (text.any { it.isDigit() || it == ',' }) return text
    val found = mutableListOf<String>()
    var rest = text
    while (rest.isNotBlank()) {
        val item = generateSequence(rest.trim()) { r -> DICTATED.replace(r, "").takeIf { it != r } }.last()
        val words = item.split(' ')
        val size = (minOf(words.size, 5) downTo 1).firstOrNull { foodKey(words.take(it).joinToString(" ")) in FOODS } ?: return text
        found += words.take(size).joinToString(" ")
        rest = words.drop(size).joinToString(" ")
    }
    return if (found.size < 2) text else found.joinToString(", ")
}

/** « on n'a plus de lait » veut dire à la fois qu'il n'y en a plus et qu'il en faut. */
internal fun shoppingFrom(text: String, known: List<Ingredient>): Inventory = parseInventory(shoppingText(text), known)

/** Le nom du plat, le moment, et les ingrédients s'ils sont donnés après deux points. */
internal data class NotedMeal(val name: String, val moment: Moment, val ingredients: List<Ingredient>)

internal fun mealFrom(text: String, known: List<Ingredient>): NotedMeal? {
    val plain = unaccented(text)
    val moment = when {
        Regex("petit[- ]dej|\\bmatin\\b").containsMatchIn(plain) -> Moment.BREAKFAST
        Regex("\\bmidi\\b|\\bdejeuner\\b").containsMatchIn(plain) -> Moment.LUNCH
        else -> Moment.DINNER
    }
    val lines = text.trim().lines()
    val first = MEAL_HEAD.replace(WHEN.replace(lines.first(), " ").replace(Regex("\\s+"), " ").trim(' ', ',', '.', ':'), "")
    val (name, written) = parseRecipe(DISH_ARTICLE.replace(first.trim(' ', ',', ':'), ""), known)
    if (name.none { it.isLetter() }) return null
    return NotedMeal(name, moment, written + parseIngredients(lines.drop(1).joinToString("\n"), known))
}

/**
 * Où ranger cette note dans Coursy, ou null si elle n'en parle pas. Ce n'est qu'une proposition : la personne décide.
 * Dans le doute, null : une note ordinaire ne doit pas proposer des courses.
 */
internal fun kitchenTarget(text: String, state: KitchenState = KitchenState()): KitchenTarget? {
    val clean = finished(text.trim())
    if (clean.isEmpty() || clean.length > 400) return null
    if (SHOPPING_HEAD.containsMatchIn(clean) || LIST_HEAD.containsMatchIn(clean) || LIST_TAIL.containsMatchIn(clean)) return KitchenTarget.LIST
    if (ELSEWHERE.containsMatchIn(SHOP.replace(clean, " ")) || CLOCK.containsMatchIn(clean)) return null

    val known = emptyList<Ingredient>()
    if (LEFT.containsMatchIn(clean) && !OUT.containsMatchIn(clean)) {
        val present = parseInventory(LEFT.replace(clean, ""), known).present
        return KitchenTarget.PANTRY.takeIf { present.isNotEmpty() && present.all { isKnownFood(it.name, state, loose = true) } }
    }

    val meal = mealFrom(clean, known)
    if (meal != null && !BUY_HEAD.containsMatchIn(clean)) {
        val key = foodKey(meal.name)
        val dish = recipes(state).any { foodKey(it.name) == key } || (key.substringBefore('-') in DISHES && key.count { it == '-' } < 6)
        // « dimanche midi poulet rôti » : un aliment à un moment de repas.
        val served = AT_TABLE.containsMatchIn(clean) && !NEED_HEAD.containsMatchIn(clean) && !MISSING_HEAD.containsMatchIn(clean) &&
            !OUT.containsMatchIn(clean) && key.count { it == '-' } < 5 && (1..3).any { key.split('-').take(it).joinToString("-") in FOODS }
        if (dish || served || (EAT_HEAD.containsMatchIn(clean) && key.count { it == '-' } < 6)) return KitchenTarget.MEAL
    }

    val (wanted, gone) = shoppingFrom(clean, known)
    val all = wanted + gone
    if (all.isEmpty()) return null
    val cued = BUY_HEAD.containsMatchIn(clean) || MISSING_HEAD.containsMatchIn(clean) || gone.isNotEmpty()
    val sure = all.count { isKnownFood(it.name, state, loose = cued || NEED_HEAD.containsMatchIn(clean)) }
    return KitchenTarget.LIST.takeIf { if (cued || NEED_HEAD.containsMatchIn(clean)) sure > 0 && sure * 2 >= all.size else sure == all.size }
}

/** Ce qui sera enregistré, pour le relire avant de valider. */
internal fun kitchenPreview(target: KitchenTarget, text: String, state: KitchenState): String {
    fun list(items: List<Ingredient>) = items.joinToString { listOf(it.name, it.quantityLabel()).filter(String::isNotEmpty).joinToString(" ") }
    return when (target) {
        KitchenTarget.LIST -> shoppingFrom(text, state.known()).let { list(it.present + it.gone) }.ifEmpty { "Aucun article lu" }
        KitchenTarget.PANTRY -> parseInventory(LEFT.replace(text.trim(), ""), state.known()).let { (present, gone) ->
            listOf(list(present), gone.joinToString { "${it.name} fini" }).filter { it.isNotEmpty() }.joinToString().ifEmpty { "Aucun article lu" }
        }
        KitchenTarget.MEAL -> mealFrom(text, state.known())?.let { meal ->
            val items = meal.ingredients.ifEmpty { recipes(state).find { foodKey(it.name) == foodKey(meal.name) }?.ingredients.orEmpty() }
            "${meal.moment.label} : ${meal.name}, " + when (items.size) {
                0 -> "ingrédients à compléter dans Coursy"
                1 -> "1 ingrédient"
                else -> "${items.size} ingrédients"
            }
        } ?: "Aucun plat lu"
    }
}

internal fun stockText(text: String) = LEFT.replace(text.trim(), "")
