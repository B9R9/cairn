package dev.cairn.agent.domains.kitchen

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import dev.cairn.agent.shared.ui.Drawing
import dev.cairn.agent.shared.ui.Inks
import dev.cairn.agent.shared.ui.LocalSky
import dev.cairn.agent.shared.ui.Pen

/** La forme du plat, puis les mots de son nom qui la donnent. La première qui convient gagne. */
internal enum class DishShape(words: String) {
    SMOOTHIE("smoothie|lassi|milk-?shake"), BURGER("burgers?"), MUFFIN("muffins?"), CAKE("gateau|cake|brownie|crumble"),
    PANCAKES("pancakes?|crepes?|galettes?"), PIZZA("pizzas?"), QUICHE("quiche|tarte"), WRAP("tacos?|fajitas?|wraps?|quesadillas?|falafels?"),
    SANDWICH("sandwichs?|croque"), TOAST("tartines?|pain perdu|toasts?"), SOUP("soupe|veloute|minestrone|potage"),
    BOWL("porridge|muesli|yaourt|rahka|compote|salade de fruits|riz au lait"), OMELETTE("omelette|frittata|oeufs?"),
    GRATIN("gratins?|gratines?|parmentier|lasagnes?|makaronilaatikko|au four a la feta"), NOODLES("nouilles?|ramen"),
    PASTA("pates|spaghettis?|macaronis?|gnocchis?|bolognaise|pasta"), SALAD("salade|taboule"),
    RICE("riz|risotto|semoule|boulgour|quinoa|couscous|orge|curry|dahl|chili"), PLATE("(?!)");

    val found = Regex("(?<![a-z])(?:$words)(?![a-z])")
}

/** Un morceau posé sur le plat. */
internal enum class Bit(words: String) {
    SALMON("saumon"), SHRIMP("crevettes?"), FISH("poisson|thon|colin|cabillaud"), EGG("oeufs?"), CHICKEN("poulet|dinde|porc|escalopes?|filet"),
    MEATBALL("boeuf|boulettes|bolognaise|hache|chili"), SAUSAGE("saucisses?|pepperoni|chorizo"), HAM("jambon|bacon|lardons?"), TOFU("tofu|feta|halloumi|mozzarella|chevre"),
    TOMATO("tomates?|margherita"), CARROT("carottes?|patates? douces?"), BROCCOLI("brocolis?"), CAULIFLOWER("choux?-fleurs?|choux?"), COURGETTE("courgettes?|concombres?"),
    MUSHROOM("champignons?"), LEEK("poireaux?|haricots verts"), SPINACH("epinards?|salade|pesto"), PEPPER("poivrons?|paprika"), PEAS("petits pois"), BEANS("haricots rouges|lentilles?"), CHICKPEA("pois chiches|mais|houmous"),
    AUBERGINE("aubergines?|betteraves?"), SQUASH("courges?|butternut"), AVOCADO("avocats?"), POTATO("pommes? de terre|puree|rutabaga"),
    BERRY("fruits rouges|myrtilles?"), STRAWBERRY("fraises?"), BANANA("bananes?"), APPLE("pommes?(?! de terre)|poires?"), ORANGE("oranges?|clementines?|mandarines?"), CHOCOLATE("chocolat"), NUT("amandes?|noix|cannelle"), LEMON("citrons?");

    val found = Regex("(?<![a-z])(?:$words)(?![a-z])")
}

internal class DishLook(val shape: DishShape, val bits: List<Bit>, val tomato: Boolean, val creamy: Boolean)

/** L'allure d'un plat d'après son nom, complétée par ses [ingredients] si le nom en dit peu. */
internal fun dishLook(name: String, ingredients: List<String> = emptyList()): DishLook {
    val text = unaccented(name)
    val named = Bit.entries.filter { it.found.containsMatchIn(text) }
    val more = if (named.size >= 2) emptyList() else unaccented(ingredients.joinToString(" ; ")).let { all -> Bit.entries.filter { it.found.containsMatchIn(all) } }
    val shape = DishShape.entries.firstOrNull { it.found.containsMatchIn(text) } ?: DishShape.PLATE
    return DishLook(shape, (named + more).distinct().take(3), Regex("tomate|bolognaise|chili|rosso|pizza(?! blanche)").containsMatchIn(text), Regex("creme|cremeu|blanche|carbonara|coco|fromage|ricotta").containsMatchIn(text))
}

private val INKS = Inks(Color(0xFF4A3340), Color(0xFFB9805A), Color(0xFFF0CE8C), Color(0xFFFFFBF2), Color(0xFFE66A4E), Color(0xFFFFC95C))
private fun Color.dim() = lerp(this, Color(0xFF2A2250), 0.22f)
private val NIGHT_INKS = with(INKS) { Inks(dark, mid.dim(), light.dim(), paper.dim(), coral.dim(), gold.dim()) }

/** Le dessin d'un plat. Son nom est toujours écrit à côté : le dessin n'est pas lu à voix haute. */
@Composable
internal fun DishArt(name: String, ingredients: List<Ingredient>, size: Dp, modifier: Modifier = Modifier) {
    val look = remember(name, ingredients) { dishLook(name, ingredients.map { it.name }) }
    Drawing(if (LocalSky.current.night) NIGHT_INKS else INKS, modifier.size(size)) { dish(look) }
}

private val GREEN = Color(0xFF6FA65A)
private val LEAF = Color(0xFF3F7D4B)
private val BLUE = Color(0xFF9CC4D8)
private val SLOTS = listOf(38f to 42f, 60f to 40f, 50f to 60f, 34f to 59f, 66f to 58f, 50f to 34f)

private fun Pen.dish(look: DishLook) {
    val sauce = when { look.tomato -> Color(0xFFE2664A); look.creamy -> Color(0xFFFBE9C4); else -> light }
    when (look.shape) {
        DishShape.SOUP -> { bowl(soup(look)); bits(look, 0.8f, 3); steam() }
        DishShape.BOWL -> { bowl(paper); bits(look, 0.95f, 5) }
        DishShape.RICE -> { bowl(Color(0xFFFDF3DA)); grains(); bits(look, 0.9f, 5) }
        DishShape.SALAD -> { bowl(GREEN); listOf(32f to 44f, 62f to 36f, 66f to 62f, 40f to 66f, 50f to 48f).forEach { (x, y) -> dot(x, y, 11f, if (x > 45f) LEAF else Color(0xFF93C46F), 7f) }; bits(look, 0.9f, 5) }
        DishShape.NOODLES -> { bowl(light); strands(mid); bits(look, 0.9f, 4); line("M58 34 L96 8 M64 38 L99 16", dark, 3f) }
        DishShape.PASTA -> { plate(); dot(50f, 50f, 27f, light); strands(gold); if (look.tomato || look.creamy) dot(50f, 48f, 15f, sauce, 13f); bits(look, 0.85f, 4) }
        DishShape.GRATIN -> {
            box(2f, 40f, 96f, 20f, dark, 8f); box(9f, 22f, 82f, 56f, coral, 12f); box(15f, 28f, 70f, 44f, gold, 8f)
            listOf(26f to 38f, 46f to 34f, 70f to 40f, 34f to 60f, 58f to 64f, 76f to 60f).forEach { (x, y) -> dot(x, y, 6f, mid, 3.5f) }; bits(look, 0.8f, 4)
        }
        DishShape.QUICHE -> { dot(50f, 50f, 44f, mid); dot(50f, 50f, 37f, if (look.tomato) coral else gold); bits(look, 1f, 6); line("M50 50 L50 8 M50 50 L88 68", mid, 2f) }
        DishShape.PIZZA -> { dot(50f, 50f, 45f, mid); dot(50f, 50f, 39f, if (look.creamy && !look.tomato) paper else coral); listOf(30f to 34f, 66f to 30f, 70f to 66f, 34f to 70f, 50f to 50f).forEach { (x, y) -> dot(x, y, 10f, gold, 8f) }; bits(look, 0.9f, 6); line("M50 50 L16 24 M50 50 L84 24 M50 50 L50 94", mid, 1.6f) }
        DishShape.OMELETTE -> { plate(); fill("M20 52 C20 30 80 30 80 52 C80 70 20 70 20 52 Z", gold); line("M26 56 C40 64 60 64 74 56", mid, 2.4f); bits(look, 0.8f, 4) }
        DishShape.PANCAKES -> {
            dot(50f, 84f, 44f, BLUE, 8f)
            for (i in 0..3) { box(18f, 68f - 11 * i, 64f, 12f, mid, 6f); box(18f, 66f - 11 * i, 64f, 8f, light, 4f) }
            box(42f, 24f, 16f, 9f, gold, 2f); fill("M30 36 L70 36 C70 44 62 40 62 50 C62 56 56 56 56 48 C54 40 40 44 40 40 Z", mid)
            look.bits.firstOrNull()?.let { bit(it, 30f, 28f, 0.8f); bit(it, 70f, 28f, 0.8f) }
        }
        DishShape.CAKE -> {
            val brown = Bit.CHOCOLATE in look.bits; val crumb = if (brown) Color(0xFF7A4A36) else light
            dot(50f, 88f, 46f, BLUE, 7f); fill("M8 48 L74 30 L92 46 L92 84 L8 84 Z", crumb); fill("M8 48 L74 30 L92 46 Z", if (brown) dark else coral)
            box(8f, 62f, 84f, 6f, paper); look.bits.firstOrNull { it != Bit.CHOCOLATE }?.let { bit(it, 60f, 32f, 0.9f) } ?: dot(62f, 30f, 6f, coral)
        }
        DishShape.MUFFIN -> { fill("M26 54 L74 54 L66 92 L34 92 Z", coral); line("M38 58 L42 90 M50 58 L50 90 M62 58 L58 90", paper, 2f); fill("M18 56 C12 40 26 36 30 28 C38 12 62 12 70 28 C74 36 88 40 82 56 Z", light); look.bits.take(2).forEachIndexed { i, one -> bit(one, 40f + 20 * i, 38f, 0.7f) } }
        DishShape.BURGER -> { fill("M12 46 C12 14 88 14 88 46 Z", mid); listOf(34f to 32f, 50f to 26f, 66f to 32f).forEach { (x, y) -> dot(x, y, 2.4f, paper, 1.6f) }; box(8f, 48f, 84f, 7f, GREEN, 3.5f); box(12f, 54f, 76f, 7f, coral, 3f); box(10f, 61f, 80f, 11f, dark, 5f); fill("M14 60 L70 60 L56 70 Z", gold); box(12f, 73f, 76f, 14f, mid, 7f) }
        DishShape.WRAP -> { listOf(30f to 40f, 44f to 32f, 58f to 32f, 72f to 40f).forEach { (x, y) -> dot(x, y, 11f, GREEN) }; look.bits.forEachIndexed { i, one -> bit(one, 36f + 15 * i, 32f, 1f) }; fill("M6 80 C6 26 94 26 94 80 Z", gold); listOf(28f to 62f, 48f to 52f, 70f to 64f, 52f to 70f).forEach { (x, y) -> dot(x, y, 3f, mid, 2f) } }
        DishShape.SANDWICH -> { fill("M8 40 L50 16 L92 40 Z", light); box(8f, 40f, 84f, 8f, mid, 3f); fill("M6 50 C18 60 28 48 38 56 C50 64 60 48 70 56 C80 62 88 54 94 50 Z", GREEN); box(10f, 57f, 80f, 7f, look.bits.firstOrNull()?.let(::tint) ?: coral, 3f); box(12f, 64f, 76f, 6f, gold, 2f); box(8f, 70f, 84f, 14f, light, 5f); box(8f, 79f, 84f, 5f, mid, 2.5f) }
        DishShape.TOAST -> { fill("M18 30 C8 14 34 10 50 14 C66 10 92 14 82 30 L82 80 C82 86 78 88 74 88 L26 88 C22 88 18 86 18 80 Z", mid); fill("M25 32 C18 20 38 17 50 20 C62 17 82 20 75 32 L75 78 C75 80 74 81 72 81 L28 81 C26 81 25 80 25 78 Z", light); bits(look, 1f, 5) }
        DishShape.SMOOTHIE -> { line("M56 60 L66 6", coral, 4f); fill("M24 24 L76 24 L68 90 L32 90 Z", paper); fill("M26 36 L74 36 L67 86 L33 86 Z", look.bits.firstOrNull { it != Bit.BANANA }?.let(::tint) ?: gold); look.bits.firstOrNull()?.let { bit(it, 76f, 24f, 1f) } }
        DishShape.PLATE -> { plate(); fill("M28 44 C30 30 52 28 56 40 C60 52 32 60 28 44 Z", if (look.creamy) sauce else light); bits(look, 1.1f, 5) }
    }
}

private fun Pen.plate() { dot(50f, 50f, 46f, BLUE); dot(50f, 50f, 42f, paper); dot(50f, 50f, 32f, Color(0xFFEDE6DA)) }
private fun Pen.bowl(inside: Color) { dot(50f, 52f, 46f, dark); dot(50f, 50f, 45f, BLUE); dot(50f, 50f, 38f, inside) }
private fun Pen.steam() = line("M38 24 C32 17 44 12 38 5 M52 22 C46 15 58 10 52 3 M66 24 C60 17 72 12 66 5", paper, 3f)
private fun Pen.strands(color: Color) = line("M28 44 C36 30 60 30 70 42 M26 54 C36 42 62 42 74 54 M30 64 C42 52 58 54 68 64 M38 34 C30 46 34 60 46 68 M60 32 C70 44 68 58 58 68", color, 3f)
private fun Pen.grains() { for (i in 0 until 26) dot(24f + 52 * ((i * 0.7549f) % 1f), 24f + 52 * ((i * 0.5698f) % 1f), 2.4f, light, 1.4f) }
private fun Pen.bits(look: DishLook, scale: Float, count: Int) { if (look.bits.isNotEmpty()) SLOTS.take(count).forEachIndexed { i, (x, y) -> bit(look.bits[i % look.bits.size], x, y, scale) } }

private fun Pen.soup(look: DishLook) = when {
    look.tomato -> Color(0xFFE2664A)
    look.bits.any { it == Bit.CARROT || it == Bit.SQUASH || it == Bit.BEANS } -> Color(0xFFF2A048)
    look.bits.any { it == Bit.BROCCOLI || it == Bit.PEAS || it == Bit.SPINACH || it == Bit.COURGETTE } -> Color(0xFFA9C86B)
    else -> Color(0xFFF6DFA0)
}

private fun tint(bit: Bit): Color = when (bit) {
    Bit.SALMON, Bit.SHRIMP, Bit.HAM -> Color(0xFFF59A82)
    Bit.FISH, Bit.TOFU, Bit.CAULIFLOWER, Bit.EGG -> Color(0xFFFFF6E4)
    Bit.CHICKEN, Bit.NUT -> Color(0xFFD99A5B)
    Bit.MEATBALL, Bit.CHOCOLATE -> Color(0xFF7A4A36)
    Bit.SAUSAGE, Bit.TOMATO, Bit.STRAWBERRY, Bit.APPLE, Bit.PEPPER -> Color(0xFFD9483B)
    Bit.CARROT, Bit.SQUASH, Bit.ORANGE -> Color(0xFFF08A3C)
    Bit.BROCCOLI, Bit.SPINACH, Bit.LEEK, Bit.PEAS, Bit.COURGETTE, Bit.AVOCADO -> Color(0xFF6FA65A)
    Bit.MUSHROOM, Bit.POTATO, Bit.CHICKPEA -> Color(0xFFE8C48A)
    Bit.BEANS -> Color(0xFF94403C)
    Bit.AUBERGINE, Bit.BERRY -> Color(0xFF6B4A8C)
    Bit.BANANA, Bit.LEMON -> Color(0xFFFFDC6B)
}

/** Un morceau de 18 de large environ, autour de ([x], [y]). */
private fun Pen.bit(bit: Bit, x: Float, y: Float, s: Float) {
    val color = tint(bit)
    val pale = lerp(color, Color.White, 0.45f)
    when (bit) {
        Bit.SALMON, Bit.FISH, Bit.HAM -> { box(x - 9 * s, y - 6 * s, 18 * s, 12 * s, color, 4 * s); for (i in -1..1) box(x + i * 5 * s - 0.8f * s, y - 5 * s, 1.6f * s, 10 * s, if (bit == Bit.FISH) Color(0xFFD9C9B0) else pale, 0.8f * s) }
        Bit.SHRIMP -> { dot(x, y, 8 * s, color); dot(x + 3 * s, y + 3 * s, 5 * s, light); dot(x - 7 * s, y + 5 * s, 3 * s, Color(0xFFE66A4E)) }
        Bit.EGG -> { dot(x, y, 10 * s, color, 9 * s); dot(x + s, y, 4.6f * s, Color(0xFFFFB93C)) }
        Bit.CHICKEN, Bit.TOFU, Bit.POTATO, Bit.CHOCOLATE -> { box(x - 7 * s, y - 6 * s, 14 * s, 12 * s, lerp(color, Color.Black, 0.18f), 3.5f * s); box(x - 7 * s, y - 7 * s, 14 * s, 10 * s, color, 3.5f * s) }
        Bit.MEATBALL -> { dot(x, y, 7.5f * s, color); dot(x - 2 * s, y - 2.5f * s, 2.2f * s, pale) }
        Bit.SAUSAGE -> { dot(x, y, 7.5f * s, color); dot(x - 2.5f * s, y - 2 * s, 1.4f * s, pale); dot(x + 2.5f * s, y + 2 * s, 1.4f * s, pale) }
        Bit.TOMATO, Bit.ORANGE, Bit.LEMON -> { dot(x, y, 8 * s, color); dot(x, y, 6 * s, pale); for (i in 0..1) { box(x - 6 * s, y - 0.8f * s + 0 * i, 12 * s, 1.6f * s, color); box(x - 0.8f * s, y - 6 * s, 1.6f * s, 12 * s, color) } }
        Bit.CARROT, Bit.SQUASH -> { dot(x, y, 7.5f * s, color); dot(x, y, 4 * s, pale) }
        Bit.COURGETTE -> { dot(x, y, 8 * s, Color(0xFF3F7D4B)); dot(x, y, 6.4f * s, Color(0xFFD5E8A8)); dot(x, y, 2 * s, color) }
        Bit.BROCCOLI, Bit.CAULIFLOWER -> { box(x - 2.4f * s, y, 4.8f * s, 9 * s, if (bit == Bit.BROCCOLI) Color(0xFFA9C86B) else Color(0xFFCFDDA6), 2 * s); dot(x - 5 * s, y - s, 5 * s, color); dot(x + 5 * s, y - s, 5 * s, color); dot(x, y - 5 * s, 6 * s, color) }
        Bit.MUSHROOM -> { box(x - 2.5f * s, y, 5 * s, 8 * s, Color(0xFFFFF6E4), 2 * s); dot(x, y - 2 * s, 8 * s, Color(0xFFB9805A), 5.5f * s) }
        Bit.LEEK -> for (i in -1..1) box(x - 8 * s, y + i * 4.6f * s - 1.5f * s, 16 * s, 3 * s, if (i == 0) pale else color, 1.5f * s)
        Bit.SPINACH -> { dot(x - 3 * s, y, 7 * s, LEAF, 4.5f * s); dot(x + 4 * s, y - 2 * s, 6 * s, color, 4 * s) }
        Bit.PEPPER -> { box(x - 8 * s, y - 5 * s, 16 * s, 3.6f * s, color, 1.8f * s); box(x - 6 * s, y + s, 15 * s, 3.6f * s, Color(0xFFFFC95C), 1.8f * s) }
        Bit.PEAS, Bit.BEANS, Bit.CHICKPEA, Bit.BERRY -> { dot(x - 4.5f * s, y + 2 * s, 4 * s, color); dot(x + 4.5f * s, y + 2.5f * s, 4 * s, color); dot(x, y - 4 * s, 4 * s, color); dot(x - s, y - 5 * s, 1.2f * s, pale) }
        Bit.AUBERGINE -> { dot(x, y, 8 * s, color); dot(x, y, 6.2f * s, Color(0xFFF1E4C8)) }
        Bit.AVOCADO -> { dot(x, y, 9 * s, LEAF, 7 * s); dot(x, y, 7.4f * s, Color(0xFFDDE89A), 5.4f * s); dot(x + 2 * s, y, 3 * s, mid) }
        Bit.STRAWBERRY -> { heart(x, y, 7 * s, color); dot(x, y - 5 * s, 4 * s, LEAF, 1.8f * s) }
        Bit.BANANA -> { dot(x, y, 7 * s, color); dot(x, y, 5.4f * s, Color(0xFFFFF3C4)); dot(x, y, 1.4f * s, mid) }
        Bit.APPLE -> { dot(x, y, 8 * s, color); dot(x, y, 6.4f * s, Color(0xFFFFF3D0)); dot(x, y, 1.6f * s, dark) }
        Bit.NUT -> { dot(x - 3 * s, y, 5 * s, color, 3 * s); dot(x + 5 * s, y + 3 * s, 4.4f * s, mid, 2.8f * s) }
    }
}
