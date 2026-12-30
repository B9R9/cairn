package dev.cairn.agent.domains.kitchen

import dev.cairn.agent.domains.kitchen.MeasureUnit.BOTTLE
import dev.cairn.agent.domains.kitchen.MeasureUnit.CAN
import dev.cairn.agent.domains.kitchen.MeasureUnit.GRAM
import dev.cairn.agent.domains.kitchen.MeasureUnit.JAR
import dev.cairn.agent.domains.kitchen.MeasureUnit.MILLILITER
import dev.cairn.agent.domains.kitchen.MeasureUnit.PACK
import dev.cairn.agent.domains.kitchen.MeasureUnit.PIECE
import dev.cairn.agent.domains.kitchen.MeasureUnit.SLICE

private val UNITS: List<Triple<String, Double, MeasureUnit>> = listOf(
    Triple("kg|kilos?|kilogrammes?", 1000.0, GRAM),
    Triple("g|gr|grammes?", 1.0, GRAM),
    Triple("ml|millilitres?", 1.0, MILLILITER),
    Triple("cl|centilitres?", 10.0, MILLILITER),
    Triple("dl|décilitres?|decilitres?", 100.0, MILLILITER),
    Triple("l|litres?", 1000.0, MILLILITER),
    Triple("paquets?|sachets?|packs?|barquettes?|plaquettes?|briques?", 1.0, PACK),
    Triple("bottes?|rouleaux?|tubes?|têtes?|pièces?", 1.0, PIECE),
    Triple("pots?", 1.0, JAR),
    Triple("bouteilles?", 1.0, BOTTLE),
    Triple("bo[iî]tes?", 1.0, CAN),
    Triple("tranches?", 1.0, SLICE),
)
private val UNIT = UNITS.joinToString("|") { it.first }
private const val NUMBER = "\\d+(?:[.,]\\d+)?"

private val LEADING = Regex("^($NUMBER)\\s*(?:($UNIT)(?![\\p{L}]))?\\s*(?:de\\s+|d['’]\\s*)?(.*)$", RegexOption.IGNORE_CASE)
private val TRAILING = Regex("^(.*\\D)\\s+($NUMBER)\\s*($UNIT)?$", RegexOption.IGNORE_CASE)

/** Une dictée n'a pas de virgules : une nouvelle quantité commence un nouvel article. */
private val SEPARATOR = Regex("[\\n;]+|,(?!\\d)|\\s+(?:et|ni)\\s+|\\s+(?=$NUMBER\\s*\\p{L})", RegexOption.IGNORE_CASE)

private val WORDS = listOf(
    "(?:un\\s+|une\\s+)?demi[- ]?(?:e\\s+)?" to "0,5 ", "(?:une\\s+)?douzaine\\s+" to "12 ",
    "une?\\s+" to "1 ", "deux\\s+" to "2 ", "trois\\s+" to "3 ", "quatre\\s+" to "4 ", "cinq\\s+" to "5 ",
    "six\\s+" to "6 ", "sept\\s+" to "7 ", "huit\\s+" to "8 ", "neuf\\s+" to "9 ", "dix\\s+" to "10 ",
).map { (word, digits) -> Regex("^$word", RegexOption.IGNORE_CASE) to digits }

private val ARTICLE = Regex("^(?:(?:de l|d|l)['’]\\s*|(?:du|des|de la|de|le|la|les)\\s+)", RegexOption.IGNORE_CASE)
private val FILLER = Regex("^(?:il (?:nous )?reste|il y a|on a|j'ai|encore|ajoute)(?:\\s+encore)?(?:\\s+|$)", RegexOption.IGNORE_CASE)
private val GONE = Regex("^(?:(?:il|on|je|nous|y|ne|en|a|ai|avons|reste)\\s+|(?:n|j)['’])*(?:(?:plus|pas)(?:\\s+assez)?|(?:est\\s+|suis\\s+|sommes\\s+)?(?:à court|en panne|en rupture))\\s+(?:de\\s+|d['’]\\s*|du\\s+)(.+)$", RegexOption.IGNORE_CASE)

private fun chunks(text: String): List<String> = text.split(SEPARATOR).map { it.trim(' ', '.', '\t') }.filter { it.isNotEmpty() }
    // « lait 1 l » a été coupé en « lait » et « 1 l ».
    .fold(emptyList()) { done, chunk ->
        val lone = LEADING.matchEntire(chunk)?.let { it.groupValues[3].isBlank() } == true
        val before = done.lastOrNull()
        if (lone && before != null && LEADING.matchEntire(before) == null) done.dropLast(1) + "$before $chunk" else done + chunk
    }

private fun measure(number: String, unit: String): Pair<Double?, MeasureUnit> {
    val (_, factor, measured) = UNITS.find { Regex(it.first, RegexOption.IGNORE_CASE).matches(unit) } ?: Triple("", 1.0, PIECE)
    return number.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { (it * factor).tidy() } to measured
}

/** [known] : aliments déjà utilisés, pour garder leur nom et leur rayon. */
private fun ingredient(chunk: String, known: List<Ingredient>): Ingredient? {
    var text = FILLER.replace(chunk, "")
    WORDS.firstOrNull { it.first.containsMatchIn(text) }?.let { (word, digits) -> text = word.replace(text, digits) }
    val leading = LEADING.matchEntire(text)
    val trailing = if (leading == null) TRAILING.matchEntire(text) else null
    val (quantity, unit) = when {
        leading != null -> measure(leading.groupValues[1], leading.groupValues[2])
        trailing != null -> measure(trailing.groupValues[2], trailing.groupValues[3])
        else -> null to PIECE
    }
    val raw = leading?.groupValues?.get(3) ?: trailing?.groupValues?.get(1) ?: text
    val name = ARTICLE.replace(raw.trim(), "").trim().take(60)
    return if (name.none { it.isLetter() }) null else named(name, quantity, unit, known)
}

/** Reprend le nom et le rayon d'un aliment déjà connu : « pomme » et « Pommes » s'additionnent. */
internal fun named(name: String, quantity: Double?, unit: MeasureUnit, known: List<Ingredient>): Ingredient {
    val food = foodKey(name)
    val book = FOODS[food]
    val before = known.find { it.food == food }
    return Ingredient(
        book?.name ?: before?.name ?: name.replaceFirstChar { it.uppercase() }, quantity, unit,
        book?.aisle ?: before?.aisle ?: Aisle.OTHER,
    )
}

/** « 4 œufs, 20 cl de crème et du sel ». */
internal fun parseIngredients(text: String, known: List<Ingredient> = emptyList()): List<Ingredient> =
    chunks(text).mapNotNull { ingredient(it, known) }

/** Inventaire dicté d'un coup : « 3 œufs, un demi-litre de lait, plus de beurre ». */
internal data class Inventory(val present: List<Ingredient>, val gone: List<Ingredient>)

internal fun parseInventory(text: String, known: List<Ingredient> = emptyList()): Inventory {
    val (gone, present) = chunks(text).map { chunk -> chunk to GONE.matchEntire(chunk)?.groupValues?.get(1) }
        .partition { it.second != null }
    return Inventory(
        present.mapNotNull { ingredient(it.first, known) },
        gone.mapNotNull { ingredient(it.second!!, known) },
    )
}

/**
 * « Quiche : 4 œufs, 20 cl de crème », ou dicté : « quiche avec 4 œufs 20 cl de crème ».
 * Sans ingrédients, la liste est vide.
 */
internal fun parseRecipe(text: String, known: List<Ingredient> = emptyList()): Pair<String, List<Ingredient>> {
    val clean = text.trim().replace(Regex("^(?:recette (?:de |d['’])?)", RegexOption.IGNORE_CASE), "")
    val cut = Regex("\\s*[:\\n]\\s*|\\s+avec\\s+|\\s+(?=$NUMBER\\s*\\p{L})", RegexOption.IGNORE_CASE).find(clean)
    val name = (cut?.let { clean.take(it.range.first) } ?: clean).trim().take(80).replaceFirstChar { it.uppercase() }
    return name to (cut?.let { parseIngredients(clean.drop(it.range.last + 1), known) } ?: emptyList())
}
