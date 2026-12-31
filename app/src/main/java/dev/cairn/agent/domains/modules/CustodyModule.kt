package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.chat.readTiming
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private const val WEEKS = "Une semaine sur deux"
private const val SPLIT = "2 jours, 2 jours, 3 jours"
private const val WEEKENDS = "Un week-end sur deux chez l'autre"
private const val HERE = "Chez moi"
private const val THERE = "Chez l'autre parent"
private val RHYTHM = CardType(
    "garde.rythme", "Rythme de garde", "Rythme", listOf(
        Field("rythme", "Rythme", CHOICE, listOf(WEEKS, SPLIT, WEEKENDS)), Field("debut", "Premier jour chez moi", DATE), Field("autre", "Prénom de l'autre parent"),
    ), titleLabel = "Enfants", unique = true,
)
private val SWAP = CardType(
    "garde.echange", "Échange ou vacances", "Échanges et vacances", listOf(Field("du", "Du", DATE), Field("au", "Au", DATE), Field("chez", "Chez", CHOICE, listOf(HERE, THERE))), titleLabel = "Quoi",
)
private val COST = CardType(
    "garde.depense", "Dépense des enfants", "Dépenses des enfants", listOf(
        Field("montant", "Montant", NUMBER, unit = "€"), Field("payeur", "Payé par", CHOICE, listOf("Moi", "L'autre parent")), Field("part", "Ma part", NUMBER, unit = "%"), Field("jour", "Jour", DATE),
    ), titleLabel = "Quoi", checkable = true, photo = true,
)
private val BAG = CardType("garde.sac", "À mettre dans le sac", "Le sac", titleLabel = "Quoi", checkable = true)

/** Garde alternée : chez qui sont les enfants, les échanges, les frais et le sac. Rien n'est envoyé à l'autre parent. */
internal object CustodyModule : Module(MiniApp.CUSTODY, listOf(RHYTHM, SWAP, COST, BAG), "Les enfants sont chez moi cette semaine") {
    private val THIS_WEEK = rx("^(?:les enfants|les petits|\\p{L}+) (?:est|sont) (?:chez|avec) (moi|nous|lui|elle|leur (?:père|mère)|son père|sa mère|l'autre parent) (?:cette semaine|la semaine prochaine)$")
    private val EXCEPTION = rx("^(?:les enfants|les petits) (?:est|sont|seront|vont|restent) (?:chez|avec) (moi|nous|lui|elle|leur (?:père|mère)|l'autre parent)(?: pour .+)?$")
    private val IN_BAG = rx("^(?:mettre |mets |ajoute )?(.+?) (?:dans le sac|dans la valise) (?:des enfants|pour (?:chez )?(?:leur|son|sa) (?:père|mère))$")
    private val COST_OF = rx("^(?:frais|dépense) (?:des |pour les )enfants ?:? ?(.+)$|^(?:j'ai|on a) (?:payé|dépensé) (.+) pour les enfants$")

    override fun read(said: Said): Card? {
        THIS_WEEK.groups(said.clause.trimEnd('.'))?.let { (who) ->
            val next = said.clause.contains("prochaine", true)
            val monday = said.today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).plusWeeks(if (next) 1 else 0)
            return Card(RHYTHM.id, "Les enfants").with("rythme" to WEEKS, "debut" to if (mine(who)) monday else monday.plusWeeks(1))
        }
        COST_OF.groups(said.rest)?.let { (listed, paid) ->
            val what = listed.ifEmpty { paid }
            val amount = money(what) ?: return null
            return Card(COST.id, title(what.replace(rx(MONEY), "").replace(rx("^ ?(?:de|d'|pour) "), ""))).with("montant" to amount, "payeur" to "Moi", "part" to 50, "jour" to said.today)
        }
        IN_BAG.groups(said.rest)?.let { return Card(BAG.id, bare(it[0])) }
        if (said.date != null && said.time == null) EXCEPTION.groups(said.rest)?.let { (who) ->
            val until = rx("(?:au|jusqu'au) (.+)$").groups(said.clause)?.let { readTiming(it[0], said.view.now).date }
            val weekend = said.clause.contains("week", true)
            return Card(SWAP.id, "Échange").with("du" to said.date, "au" to (until?.takeIf { it >= said.date } ?: said.date.plusDays(if (weekend) 1 else 0)), "chez" to if (mine(who)) HERE else THERE)
        }
        return null
    }
    private fun mine(who: String) = who.lowercase() in setOf("moi", "nous")

    /** Vrai si les enfants sont chez moi ce jour-là ; null sans rythme connu. */
    internal fun atHome(day: LocalDate, view: ModuleView): Boolean? {
        view.of(SWAP).lastOrNull { card -> val from = card.date("du"); from != null && day in from..(card.date("au") ?: from) }?.let { return it["chez"] != THERE }
        val rhythm = view.of(RHYTHM).firstOrNull() ?: return null
        val start = rhythm.date("debut") ?: return null
        val days = Math.floorMod(ChronoUnit.DAYS.between(start, day), 14L).toInt()
        return when (rhythm["rythme"]) {
            // Lundi et mardi, puis le week-end, puis l'inverse la semaine suivante.
            SPLIT -> days in setOf(0, 1, 4, 5, 6, 9, 10)
            // Avec le vendredi soir : un week-end sur deux ailleurs, à partir de la deuxième semaine.
            WEEKENDS -> !(day.dayOfWeek.value >= 6 && days >= 7)
            else -> days < 7
        }
    }

    internal fun changes(view: ModuleView, count: Int): List<Pair<LocalDate, Boolean>> {
        var home = atHome(view.today, view) ?: return emptyList()
        return generateSequence(view.today.plusDays(1)) { it.plusDays(1) }.take(120).mapNotNull { day ->
            val now = atHome(day, view)!!
            if (now == home) null else { home = now; day to now }
        }.take(count).toList()
    }

    private fun other(view: ModuleView) = view.of(RHYTHM).firstOrNull()?.get("autre").orEmpty().let { if (it.isEmpty()) "chez l'autre parent" else "chez $it" }
    private fun where(home: Boolean, view: ModuleView) = if (home) "chez toi" else other(view)

    /** Positif : l'autre parent me doit. */
    internal fun owed(view: ModuleView) = view.open(COST).sumOf { card ->
        val amount = card.number("montant") ?: 0.0
        val share = (card.number("part") ?: 50.0) / 100
        if (card["payeur"] == "L'autre parent") -amount * share else amount * (1 - share)
    }

    override fun answer(question: String, view: ModuleView): String? {
        if (!Regex("enfants|petits|garde").containsMatchIn(question) || !Regex("(?<!\\p{L})(?:ou|chez|avec|garde)(?!\\p{L})").containsMatchIn(question)) return null
        val day = readTiming(question, view.now).date ?: view.today
        val home = atHome(day, view) ?: return null
        return "${dev.cairn.agent.domains.items.dayLabel(day, view.today)}, les enfants sont ${where(home, view)}."
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val home = atHome(view.today, view) ?: return listOf(Highlight("Pour commencer", listOf("Dis « les enfants sont chez moi cette semaine », ou ajoute ton rythme de garde.")))
        val next = changes(view, 4)
        val balance = owed(view)
        return listOfNotNull(
            Highlight("Aujourd'hui, ${where(home, view)}", next.map { (day, there) -> "À partir de ${shortDay(day, view.today)} : ${where(there, view)}" }),
            view.open(BAG).takeIf { it.isNotEmpty() && next.firstOrNull()?.first?.let { day -> day <= view.today.plusDays(2) } == true }
                ?.let { Highlight("Le sac à préparer", it.map { thing -> thing.title }) },
            Highlight("Frais des enfants", listOf(if (balance > 0) "On te doit ${euros(balance)}" else "Tu dois ${euros(-balance)}"), listOf(HighlightAction("C'est réglé", Does.Save(view.open(COST).map { it.copy(done = true) }))))
                .takeIf { kotlin.math.abs(balance) >= 0.01 },
        )
    }

    override fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card =
        if (card.type != COST.id) card else card.copy(title = card.title.ifBlank { printedTitle(lines).orEmpty() }).let { it.with("montant" to it["montant"].ifEmpty { printedPrices(lines).maxOrNull() }) }
}
