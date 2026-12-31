package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.kitchen.foodKey
import dev.cairn.agent.domains.kitchen.unaccented
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import java.time.LocalDate

private val COLORS = listOf("Rouge", "Blanc", "Rosé", "Bulles", "Sans alcool", "Autre")
private val BOTTLE = CardType(
    "cave.bouteille", "Bouteille", "Cave", listOf(
        Field("couleur", "Couleur", CHOICE, COLORS), Field("annee", "Année", NUMBER), Field("nombre", "Bouteilles", NUMBER), Field("place", "Où elle est rangée"), Field("avant", "À boire avant l'année", NUMBER),
    ), titleLabel = "Vin", photo = true, unique = true,
)
private val BAR = CardType("cave.bar", "Au bar", "Au bar", titleLabel = "Alcool, sirop, jus…", unique = true)
private val DRUNK = CardType("cave.bu", "Bouteille ouverte", "Bouteilles ouvertes", listOf(Field("nombre", "Combien", NUMBER)), command = true)
private val STOCKED = CardType("cave.stock", "Au bar", "Au bar", listOf(Field("quoi", "Quoi", FieldKind.LIST)), command = true)

/** Un cocktail du livre embarqué. [alcohol] faux : sans alcool. */
internal class Cocktail(val name: String, val alcohol: Boolean, val needs: List<String>, val recipe: String)

/** Cave et bar : les bouteilles, l'accord avec le dîner, et les cocktails faits avec ce qu'il y a à la maison. */
internal object CellarModule : Module(MiniApp.CELLAR, listOf(BOTTLE, BAR, DRUNK, STOCKED), "6 bouteilles de Chablis 2022, ou Au bar : gin, tonic, citron") {
    private const val COUNT = "(\\d{1,3}|une|deux|trois|quatre|cinq|six|douze)"
    private val COUNTS = mapOf("une" to 1, "deux" to 2, "trois" to 3, "quatre" to 4, "cinq" to 5, "six" to 6, "douze" to 12)
    private val BOUGHT = rx("^(?:(?:j'ai|on a) (?:acheté|reçu|rangé|mis à la cave) |ajoute (?:à la cave )?|à la cave ?:? ?)?$COUNT bouteilles? (?:de |d'|du )(.+?)(?: à la cave)?$")
    private val OPENED = rx("^(?:j'ai|on a) (?:bu|ouvert|fini|débouché) (?:$COUNT bouteilles? (?:de |d'|du )|une? |le |la |les |notre |du |l')(.+)$")
    private val AT_BAR = rx("^(?:au bar|dans le bar|mon bar|bar) ?(?::|,|il y a|j'ai) ?(.+)$|^(?:ajoute|mets) (.+) (?:au bar|dans le bar)$")
    private val NOT_WINE = word("lait|eau|jus|coca|soda|huile|gaz|shampoing|lessive|ketchup|sirop|limonade|liste|courses")
    private val YEAR = Regex("(?<!\\d)((?:19|20)\\d{2})(?!\\d)")
    private val BY_COLOR = listOf(
        "Bulles" to word("champagne|crémant|prosecco|cava|mousseux|clairette"), "Rosé" to word("rosé|tavel|bandol rosé"),
        "Blanc" to word("blanc|chablis|sancerre|muscadet|riesling|gewurztraminer|pouilly|meursault|sauvignon|chardonnay|sauternes|vouvray|entre-deux-mers|sylvaner|pinot gris|condrieu|jurançon"),
        "Rouge" to word("rouge|bordeaux|médoc|margaux|pauillac|saint-émilion|pomerol|côtes? du rhône|châteauneuf|gigondas|beaujolais|morgon|brouilly|chinon|cahors|madiran|syrah|merlot|cabernet|pinot noir|bourgogne|chianti|rioja|barolo|malbec|corbières|minervois|crozes"),
    )

    val cocktails: List<Cocktail> by lazy {
        javaClass.getResource("/modules/cocktails.txt")!!.readText().lines().filter { '|' in it && !it.startsWith("#") }.map { line ->
            val (name, kind, needs, recipe) = line.split('|').map { it.trim() }
            Cocktail(name, kind == "alcool", needs.split(',').map { it.trim() }, recipe)
        }
    }

    override fun read(said: Said): Card? {
        val text = said.clause.trimEnd('.', '!')
        AT_BAR.groups(text)?.let { groups -> return Card(STOCKED.id, "Au bar").with("quoi" to groups.first { it.isNotEmpty() }.split(Regex(",| et ")).map(::bare).filter { it.isNotEmpty() }.joinToString("\n")) }
        if (said.asked) return null
        OPENED.groups(text)?.let { (count, what) ->
            val name = YEAR.replace(what, "").trim()
            val known = said.view.of(BOTTLE).find { mentions(it.title, name) || mentions(name, it.title) } ?: return null
            return Card(DRUNK.id, known.title).with("nombre" to number(count))
        }
        BOUGHT.groups(text)?.takeUnless { NOT_WINE.containsMatchIn(it[1]) }?.let { (count, what) ->
            val year = YEAR.find(what)?.value
            return Card(BOTTLE.id, title(YEAR.replace(what, "").trim())).with("nombre" to number(count), "annee" to year, "couleur" to color(what))
        }
        return null
    }

    private fun number(said: String) = said.toIntOrNull() ?: COUNTS[said.lowercase()] ?: 1
    private fun color(text: String) = BY_COLOR.firstOrNull { it.second.containsMatchIn(text) }?.first ?: ""

    override fun store(card: Card, cards: List<Card>, today: LocalDate): List<Card> = when (card.type) {
        DRUNK.id -> cards.mapNotNull {
            if (it.type != BOTTLE.id || !sameName(it.title, card.title)) it
            else ((it.number("nombre") ?: 1.0) - (card.number("nombre") ?: 1.0)).let { left -> if (left <= 0) null else it.with("nombre" to left) }
        }
        STOCKED.id -> card.list("quoi").fold(cards) { all, item -> super.store(Card(BAR.id, item, createdAt = card.createdAt), all, today) }
        BOTTLE.id -> {
            // Le même vin d'une autre année est une autre ligne.
            val same = cards.find { it.type == BOTTLE.id && sameName(it.title, card.title) && (it["annee"] == card["annee"] || card["annee"].isEmpty()) }
            if (same == null) cards + card
            else cards.map { if (it === same) same.mergedWith(card).with("nombre" to (same.number("nombre") ?: 1.0) + (card.number("nombre") ?: 1.0)) else it }
        }
        else -> super.store(card, cards, today)
    }

    /** Ce qu'il manque pour ce cocktail, d'après le bar et le placard de Coursy. */
    internal fun missing(cocktail: Cocktail, view: ModuleView): List<String> {
        val home = (view.of(BAR).map { it.title } + view.kitchen.stock.map { it.name }).map(::foodKey)
        return cocktail.needs.filter { need -> need !in BASICS && foodKey(need).let { key -> home.none { it == key || it.startsWith("$key-") || key.startsWith("$it-") } } }
    }
    private val BASICS = setOf("glaçons", "eau", "sucre", "sel")

    private val PAIRINGS = listOf(
        rx("huître|coquillage|moules|crevette|fruits de mer|sushi") to "Blanc", rx("poisson|saumon|cabillaud|thon|truite|lieu") to "Blanc",
        rx("raclette|fondue|tartiflette|fromage|quiche|gratin|crème|carbonara") to "Blanc", rx("poulet|dinde|volaille|risotto|champignon") to "Blanc",
        rx("bœuf|steak|agneau|canard|bourguignon|bolognaise|lasagne|chili|cassoulet|magret|burger|saucisse") to "Rouge", rx("pizza|barbecue|grillade|ratatouille|salade|taboulé|tajine|couscous") to "Rosé",
        rx("dessert|gâteau|tarte aux|apéritif") to "Bulles",
    )
    internal fun pairing(dish: String) = PAIRINGS.firstOrNull { it.first.containsMatchIn(dish) }?.second

    private fun forDish(dish: String, view: ModuleView): String? {
        val color = pairing(dish) ?: return null
        val ours = view.of(BOTTLE).filter { it["couleur"] == color }.sortedBy { it.number("avant") ?: 9999.0 }
        return "Avec « ${dish.lowercase()} », plutôt un vin ${if (color == "Bulles") "à bulles" else color.lowercase()}" +
            if (ours.isEmpty()) ", mais il n'y en a pas à la cave." else " : ${ours.take(2).joinToString(" ou ") { listOf(it.title, it["annee"]).filter(String::isNotEmpty).joinToString(" ") }}."
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val dinner = view.kitchen.planned.firstOrNull { it.day == view.today && it.moment == dev.cairn.agent.domains.kitchen.Moment.DINNER }
        val soon = view.of(BOTTLE).filter { it.number("avant")?.let { year -> year <= view.today.year } == true }
        val ready = cocktails.map { it to missing(it, view) }.sortedBy { it.second.size }
        val possible = ready.filter { it.second.isEmpty() }.ifEmpty { ready.filter { it.second.size == 1 } }
        val pick = possible.takeIf { view.of(BAR).isNotEmpty() && it.isNotEmpty() }?.let { it[view.turn.mod(it.size)] }
        return listOfNotNull(
            dinner?.let { forDish(it.name, view) }?.let { Highlight("Avec le dîner", listOf(it)) },
            pick?.let { (drink, lacks) ->
                Highlight(drink.name + if (drink.alcohol) "" else " (sans alcool)", listOfNotNull(drink.recipe, lacks.takeIf { it.isNotEmpty() }?.let { "Il manque : ${it.joinToString()}" }), listOf(HighlightAction("Un autre", Does.Next)).filter { possible.size > 1 }, drink = drinkLook(drink))
            } ?: Highlight("Cocktails", listOf("Dis ce que tu as, par exemple « au bar : gin, tonic, citron ». Je te dirai quoi faire, avec ou sans alcool.")),
            Highlight("À boire sans trop attendre", soon.map { listOf(it.title, it["annee"]).filter(String::isNotEmpty).joinToString(" ") }).takeIf { soon.isNotEmpty() },
        )
    }

    override fun answer(question: String, view: ModuleView): String? {
        if (Regex("cocktail|boisson|a boire|mocktail").containsMatchIn(question)) {
            val sober = "sans alcool" in question || "mocktail" in question
            val named = cocktails.find { mentions(question, it.name) }
            if (named != null) return "${named.name} : ${named.recipe}"
            val list = cocktails.filter { (!sober || !it.alcohol) && missing(it, view).isEmpty() }.take(6)
            return if (list.isEmpty()) "Rien de complet avec ce que je connais de ton bar. Dis-moi ce que tu as : « au bar : gin, tonic »." else "Avec ce que tu as : " + list.joinToString { it.name } + "."
        }
        if (!Regex("(?<!\\p{L})(?:vin|bouteille|cave)s?(?!\\p{L})").containsMatchIn(question)) return null
        Regex("avec (?:le |la |les |l'|du |de la |des |un |une )?(.+)$").find(question)?.groupValues?.get(1)?.let { dish -> forDish(dish, view)?.let { return it } }
        val count = view.of(BOTTLE).sumOf { it.number("nombre") ?: 1.0 }.toInt()
        return if (count == 0) "La cave est vide, d'après tes fiches." else "$count bouteilles à la cave :\n" + view.of(BOTTLE).take(8).joinToString("\n") { "• ${it.title} ${it["annee"]}".trim() }
    }

    override fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card {
        if (card.type != BOTTLE.id) return card
        val text = lines.joinToString(" ")
        return card.copy(title = card.title.ifBlank { printedTitle(lines).orEmpty() })
            .let { it.with("annee" to it["annee"].ifEmpty { YEAR.findAll(text).map { y -> y.value }.firstOrNull { y -> y.toInt() <= today.year } }, "couleur" to it["couleur"].ifEmpty { color(unaccented(text)).ifEmpty { color(text) } }) }
    }
}
