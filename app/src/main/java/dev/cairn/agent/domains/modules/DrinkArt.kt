package dev.cairn.agent.domains.modules

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.cairn.agent.domains.kitchen.unaccented
import dev.cairn.agent.shared.ui.Drawing
import dev.cairn.agent.shared.ui.Inks
import dev.cairn.agent.shared.ui.Pen

internal enum class Glass { TALL, TUMBLER, COUPE, FLUTE, WINE, MUG, BOTTLE, SPIRIT }

/** Une boisson à dessiner. [garnish] : citron, menthe, orange, fraise ou rien. */
internal class DrinkLook(val glass: Glass, val color: Long, val garnish: Long? = null, val mint: Boolean = false, val cream: Boolean = false)

private const val LEMON = 0xFFFFDC5CL
private const val LIME = 0xFF9CCB5AL
private const val ORANGE = 0xFFF79A3CL
private const val RED = 0xFFD9483BL

private val GLASSES = listOf(
    Glass.MUG to "vin chaud|grog|irish|chaude?", Glass.FLUTE to "royal|mimosa|bellini|french 75", Glass.WINE to "spritz|sangria|kir",
    Glass.COUPE to "margarita|daiquiri|cosmopolitan|martini|colada", Glass.TUMBLER to "negroni|americano|russian|sour|old fashioned|caipirinha",
).map { (glass, words) -> glass to Regex(words) }

/** La couleur vient du premier ingrédient qui teinte la boisson. */
private val TINTS = listOf(
    "chocolat|liqueur de cafe|cafe|cola" to 0xFF6B4032, "tomate" to 0xFFD94B36, "vin rouge" to 0xFF9C2F4A, "campari|grenadine|cassis|cranberry" to 0xFFE2476A, "aperol" to 0xFFFF8A3D,
    "fraise" to 0xFFF27C8C, "sirop de menthe" to 0xFF58BE8A, "pamplemousse" to 0xFFFF9E8A, "carotte|orange|mangue" to 0xFFFFA63D, "peche|(?<![a-z])the(?![a-z])" to 0xFFE79A52,
    "coco|yaourt|banane" to 0xFFFFF1CC, "whisky|jus de pomme|rhum, citron, miel|biere de gingembre" to 0xFFE3A44C, "menthe|concombre" to 0xFFD3EBB4, "citron" to 0xFFFBF0A6,
).map { (words, color) -> Regex(words) to color }

internal fun drinkLook(drink: Cocktail): DrinkLook {
    val name = unaccented(drink.name)
    val needs = unaccented(drink.needs.joinToString())
    val garnish = when {
        "citron vert" in needs || "concombre" in needs -> LIME
        "citron" in needs -> LEMON
        "orange" in needs || "campari" in needs || "aperol" in needs -> ORANGE
        "fraise" in needs || "grenadine" in needs -> RED
        else -> null
    }
    return DrinkLook(
        GLASSES.firstOrNull { it.second.containsMatchIn(name) }?.first ?: Glass.TALL, TINTS.firstOrNull { it.first.containsMatchIn(needs) }?.second ?: 0xFFFBF0A6,
        garnish, Regex("menthe|romarin").containsMatchIn(needs), Regex("creme(?! de)").containsMatchIn(needs),
    )
}

/** Le dessin d'une fiche de la cave ou du bar, ou rien pour les autres fiches. */
internal fun drinkLook(card: Card): DrinkLook? = when (card.type) {
    "cave.bouteille" -> DrinkLook(Glass.BOTTLE, when (card["couleur"]) {
        "Rouge" -> 0xFF9C2F4A; "Blanc" -> 0xFFF3DF8A; "Rosé" -> 0xFFF7A9A0; "Bulles" -> 0xFFF6CF63; else -> 0xFF8CC0A0
    })
    "cave.bar" -> DrinkLook(Glass.SPIRIT, unaccented(card.title).let { name -> (BOTTLES + TINTS).firstOrNull { it.first.containsMatchIn(name) }?.second ?: 0xFFCFE6EE })
    else -> null
}
private val BOTTLES = listOf(Regex("rhum|cognac|triple sec|vermouth") to 0xFFD9964AL, Regex("gin|vodka|tonic|eau") to 0xFFCFE6EEL)

private val INKS = Inks(Color(0xFF3F3450), Color(0xFF7FA8BD), Color(0xFFCFE6EE), Color(0xFFFFFDF6), Color(0xFFE66A4E), Color(0xFFFFC95C))

@Composable
internal fun DrinkArt(look: DrinkLook, size: Dp, modifier: Modifier = Modifier) = Drawing(INKS, modifier.size(size)) { drink(look) }

@Composable
internal fun CardDrawing(card: Card, size: Dp, modifier: Modifier = Modifier) {
    remember(card) { drinkLook(card) }?.let { DrinkArt(it, size, modifier) }
}

private fun Pen.drink(look: DrinkLook) {
    val color = Color(look.color)
    val glass = light.copy(alpha = 0.75f)
    fun slice(x: Float, y: Float) = look.garnish?.let { dot(x, y, 11f, Color(it)); dot(x, y, 8.4f, paper); dot(x, y, 7f, Color(it).copy(alpha = 0.7f)); line("M${x - 7} $y L${x + 7} $y M$x ${y - 7} L$x ${y + 7}", paper, 1.4f) }
    fun ice(x: Float, y: Float) { box(x, y, 12f, 12f, paper.copy(alpha = 0.6f), 3f); box(x + 15, y + 6, 12f, 12f, paper.copy(alpha = 0.6f), 3f) }
    fun mint(x: Float, y: Float) { if (look.mint) { dot(x - 6, y, 8f, Color(0xFF3F7D4B), 5f); dot(x + 6, y - 3, 8f, Color(0xFF6FA65A), 5f) } }
    when (look.glass) {
        Glass.TALL -> {
            line("M54 50 L66 4", coral, 3.6f); fill("M26 18 L74 18 L68 92 L32 92 Z", glass); fill("M27.5 32 L72.5 32 L67.5 88 L32.5 88 Z", color)
            ice(36f, 38f); ice(40f, 58f); if (look.cream) box(28f, 27f, 44f, 9f, paper, 4f); slice(74f, 20f); mint(40f, 18f)
        }
        Glass.TUMBLER -> { fill("M16 34 L84 34 L77 90 L23 90 Z", glass); fill("M18 48 L82 48 L76 85 L24 85 Z", color); ice(34f, 52f); if (look.cream) box(18f, 44f, 64f, 10f, paper, 4f); slice(80f, 34f) }
        Glass.COUPE -> { line("M50 58 L50 88", mid, 3.4f); box(31f, 87f, 38f, 5f, mid, 2.5f); fill("M10 20 L90 20 L50 62 Z", glass); fill("M18 28 L82 28 L50 60 Z", color); slice(82f, 19f) }
        Glass.FLUTE -> { line("M50 66 L50 88", mid, 3.4f); box(33f, 87f, 34f, 5f, mid, 2.5f); fill("M34 8 L66 8 C68 44 62 68 50 68 C38 68 32 44 34 8 Z", glass); fill("M34 20 L66 20 C67 48 61 65 50 65 C39 65 33 48 34 20 Z", color); listOf(44f to 52f, 52f to 42f, 46f to 33f, 56f to 28f).forEach { (x, y) -> dot(x, y, 1.8f, paper) }; slice(68f, 12f) }
        Glass.WINE -> { line("M50 60 L50 88", mid, 3.4f); box(31f, 87f, 38f, 5f, mid, 2.5f); fill("M24 12 L76 12 C82 44 70 62 50 62 C30 62 18 44 24 12 Z", glass); fill("M22 28 L78 28 C78 48 67 59 50 59 C33 59 22 48 22 28 Z", color); ice(36f, 32f); slice(76f, 16f) }
        Glass.MUG -> { line("M72 46 C92 42 92 74 70 72", mid, 6f); fill("M20 34 L76 34 L72 90 L24 90 Z", glass); fill("M22 44 L74 44 L71 85 L25 85 Z", color); if (look.cream) box(21f, 36f, 54f, 13f, paper, 6f); line("M36 26 C30 19 42 14 36 6 M52 26 C46 19 58 14 52 6", mid, 3f); slice(28f, 40f) }
        Glass.BOTTLE -> { box(42f, 4f, 16f, 26f, dark, 3f); fill("M42 24 L58 24 C58 36 70 38 70 52 L70 90 C70 93 68 95 66 95 L34 95 C32 95 30 93 30 90 L30 52 C30 38 42 36 42 24 Z", color); box(30f, 58f, 40f, 22f, paper); dot(50f, 69f, 5f, coral); box(41f, 4f, 18f, 8f, gold, 2f) }
        Glass.SPIRIT -> { box(40f, 6f, 20f, 10f, dark, 3f); box(42f, 14f, 16f, 16f, glass); box(24f, 28f, 52f, 66f, light, 9f); box(28f, 44f, 44f, 46f, color, 6f); box(28f, 54f, 44f, 20f, paper); line("M36 61 L64 61 M42 67 L58 67", mid, 2f) }
    }
}
