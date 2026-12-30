package dev.cairn.agent.domains.kitchen

import dev.cairn.agent.domains.kitchen.MeasureUnit.GRAM
import dev.cairn.agent.domains.kitchen.MeasureUnit.MILLILITER
import dev.cairn.agent.domains.kitchen.MeasureUnit.PIECE

/** Morceau de texte lu sur la photo, une fois celle-ci redressée. [x] : bord gauche, [y] : milieu. */
data class TextBox(val text: String, val x: Float, val y: Float, val height: Float)

/** Article du ticket, à vérifier avant d'entrer au placard. */
data class ReceiptLine(
    val id: Int,
    /** Texte exact du ticket. */
    val ticket: String,
    val name: String,
    /** Tel que saisi ; vide si on ne compte pas. */
    val amount: String,
    val unit: MeasureUnit,
    /** La quantité n'est pas écrite sur le ticket. */
    val estimated: Boolean,
    /** L'article n'a pas été reconnu : le nom est celui du ticket. */
    val unknown: Boolean,
    /** Le nom proposé, avant correction. */
    val read: String = name,
)

/** Le nom à gauche et le prix à droite sont lus séparément : on les remet sur la même ligne. */
internal fun receiptRows(boxes: List<TextBox>): List<String> {
    val rows = mutableListOf<MutableList<TextBox>>()
    boxes.sortedBy { it.y }.forEach { box ->
        val row = rows.lastOrNull()
        val middle = row?.map { it.y }?.average()
        if (row != null && middle != null && box.y - middle < 0.5 * minOf(box.height, row.first().height)) row += box
        else rows += mutableListOf(box)
    }
    return rows.map { row -> row.sortedBy { it.x }.joinToString(" ") { it.text.trim() } }
}

/** Ce que le ticket dit d'un article : son nom et la quantité en grammes, millilitres ou unités. */
private class Purchase(val text: String, var count: Double = 1.0, var grams: Double? = null)

private val PRICE = Regex("\\s(-?)\\s?\\d{1,4}\\s?[.,]\\s?\\d{2}\\s?(-?)(?:\\s?[A-Z€])?$")
private val DATE = Regex("\\d{1,2}[./-]\\d{1,2}[./-]\\d{2,4}|\\d{1,2}:\\d{2}")
private val END = Regex("^(yhteensa|summa|loppusumma|total|totalt|a payer)\\b")
private val IGNORED = Regex("pantti|kassi\\b|muovipussi|alennus|normaalihinta|bonus|etukortti|kortti|valisumma|\\balv\\b|veroton|remise|consigne|sous-total|\\btva\\b|rabatt|\\bpant\\b")
private val WEIGHED = Regex("^(\\d+[.,]\\d+)\\s*kg\\b")
private val COUNTED = Regex("^(\\d{1,3})\\s*(?:kpl|st|x|pcs)\\b")
private val SIZE = Regex("(?:(\\d{1,2})\\s*x\\s*)?(\\d+(?:[.,]\\d+)?)\\s*(kg|g|l|dl|cl|ml|kpl)\\b")

/** Poids moyen d'une pièce, en grammes : le magasin pèse, les recettes comptent. */
private val PIECE_WEIGHT = mapOf(
    "Oignons" to 100, "Carottes" to 80, "Pommes" to 180, "Bananes" to 170, "Tomates" to 100, "Poivrons" to 180,
    "Courgettes" to 250, "Concombre" to 300, "Poireaux" to 200, "Citrons" to 120, "Avocats" to 200, "Courge" to 1000,
    "Brocoli" to 350, "Chou" to 1000, "Salade" to 200, "Poires" to 170, "Oranges" to 200, "Mandarines" to 80,
).mapKeys { foodKey(it.key) }

private val BOOK_USE: Map<String, Ingredient> by lazy {
    RECIPE_BOOK.flatMap { book -> book.facts.map { it.key }.zip(book.recipe.ingredients) }.filter { it.second.quantity != null }.distinctBy { it.first }.toMap()
}

private fun String.number() = replace(" ", "").replace(',', '.').toDoubleOrNull()

private fun purchases(rows: List<String>): List<Purchase> {
    val found = mutableListOf<Purchase>()
    for (row in rows) {
        val plain = unaccented(row).trim()
        if (END.containsMatchIn(plain)) {
            if (found.isEmpty()) continue else break
        }
        // « 0,585 KG 1,49 €/KG » et « 2 KPL 1,99 €/KPL » précisent l'article du dessus.
        val weighed = WEIGHED.find(plain)
        val counted = COUNTED.find(plain)
        if (weighed != null || (counted != null && (PRICE.containsMatchIn(row) || '/' in row))) {
            found.lastOrNull()?.let { last ->
                if (weighed != null) last.grams = weighed.groupValues[1].number()?.times(1000)
                else last.count = counted!!.groupValues[1].toDouble()
            }
            continue
        }
        val price = PRICE.find(row) ?: continue
        val name = row.take(price.range.first).trim()
        val discount = price.groupValues[1].isNotEmpty() || price.groupValues[2].isNotEmpty()
        if (discount || IGNORED.containsMatchIn(plain) || DATE.containsMatchIn(name) || name.count { it.isLetter() } < 2) continue
        found += Purchase(name)
    }
    return found
}

/** Mots finnois, et leur version française pour un ticket français. */
private val WORDS: List<Pair<String, Food>> = RECEIPT_FOODS.values.flatMap { food ->
    (listOf(food.finnish) + food.aliases).map { unaccented(it) to food }
}.sortedByDescending { it.first.length }

/**
 * En finnois, le dernier mot d'un mot composé dit ce que c'est : « omenamehu » est un jus, pas une pomme.
 * Un mot ne compte donc que s'il termine le composé, à une terminaison près.
 */
internal fun recognizeFood(ticket: String): Food? {
    val text = unaccented(ticket).replace(Regex("[^a-z0-9 ]"), " ")
    val words = text.split(' ').filter { it.isNotEmpty() }
    val finnish = WORDS.firstOrNull { (alias, _) ->
        if (' ' in alias) alias in text
        else words.any { word ->
            val at = word.lastIndexOf(alias)
            at >= 0 && when {
                alias.length <= 3 -> word == alias
                alias.length == 4 -> word.endsWith(alias)
                else -> word.length - at - alias.length <= 3
            }
        }
    }?.second
    return finnish ?: run {
        val key = "-${foodKey(ticket)}-"
        RECEIPT_FOODS.entries.filter { "-${it.key}-" in key }.maxByOrNull { it.key.length }?.value
    }
}

/** Le même article d'un ticket à l'autre, quels que soient le format et la quantité. */
internal fun ticketKey(ticket: String) = unaccented(ticket).replace(Regex("\\d+([.,]\\d+)?\\s*(kg|g|l|dl|cl|ml|kpl)\\b"), " ")
    .replace(Regex("[^a-z ]"), " ").split(' ').filter { it.length > 1 }.joinToString(" ")

/** Les noms à retenir : ceux que la relecture a changés, ou confirmés faute de les reconnaître. */
internal fun learnedFrom(lines: List<ReceiptLine>): Map<String, String> =
    lines.filter { it.name.isNotBlank() && (it.unknown || it.name.trim() != it.read) }.associate { ticketKey(it.ticket) to it.name.trim() } - ""

/** Lit les lignes d'un ticket finlandais (ou français) et les ramène aux unités de la liste. Rien n'est inventé. */
internal fun parseReceipt(rows: List<String>, state: KitchenState): List<ReceiptLine> {
    val wanted = shoppingList(state).toBuy.associateBy { it.item.food }
    return purchases(rows).mapIndexed { index, purchase ->
        val plain = unaccented(purchase.text)
        val taught = state.learned[ticketKey(purchase.text)]
        val food = if (taught != null) RECEIPT_FOODS[foodKey(taught)] else recognizeFood(purchase.text)
        val key = (food?.name ?: taught)?.let(::foodKey)
        val line = wanted[key]
        val example = line?.item?.copy(quantity = line.quantity) ?: BOOK_USE[key]

        val size = SIZE.find(plain)
        val packs = size?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
        val each = size?.groupValues?.get(2)?.number()?.times(packs)?.times(purchase.count)
        var grams = purchase.grams
        var milliliters: Double? = null
        var pieces: Double? = null
        when (size?.groupValues?.get(3)) {
            "kg" -> grams = grams ?: each?.times(1000)
            "g" -> grams = grams ?: each
            "l" -> milliliters = each?.times(1000)
            "dl" -> milliliters = each?.times(100)
            "cl" -> milliliters = each?.times(10)
            "ml" -> milliliters = each
            "kpl" -> pieces = each
        }
        // Boîtes d'œufs : « M10 », « L15 ».
        if (key == EGGS && pieces == null) {
            pieces = Regex("\\b[ml]\\s?(\\d{1,2})\\b").find(plain)?.groupValues?.get(1)?.toDouble()?.times(purchase.count)
        }
        val unit = example?.unit ?: when { grams != null -> GRAM; milliliters != null -> MILLILITER; else -> PIECE }
        val weight = key?.let(PIECE_WEIGHT::get)
        val (quantity, estimated) = when (unit) {
            GRAM -> (grams ?: example?.quantity) to (grams == null)
            MILLILITER -> (milliliters ?: grams ?: example?.quantity) to (milliliters == null)
            PIECE -> when {
                pieces != null -> pieces to false
                grams != null && weight != null -> maxOf(1.0, Math.round(grams / weight).toDouble()) to true
                else -> purchase.count to (key == EGGS)
            }
            MeasureUnit.SLICE -> (pieces ?: example?.quantity) to (pieces == null)
            else -> purchase.count to false
        }
        ReceiptLine(
            index, purchase.text, taught ?: food?.name ?: purchase.text.lowercase().replaceFirstChar { it.uppercase() },
            quantity?.let(::plainNumber).orEmpty(), unit, estimated, unknown = food == null && taught == null,
        )
    }
}

private val EGGS = foodKey("Œufs")

internal fun plainNumber(value: Double): String = value.tidy().let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.replace('.', ',')

/** La ligne vérifiée, ou null si elle n'a plus de nom. */
internal fun ReceiptLine.toIngredient(known: List<Ingredient>): Ingredient? =
    name.trim().takeIf { text -> text.any { it.isLetter() } }
        ?.let { named(it, amount.trim().number()?.takeIf { n -> n > 0 }, unit, known) }
