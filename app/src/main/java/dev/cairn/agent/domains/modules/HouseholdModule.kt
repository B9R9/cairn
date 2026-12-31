package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.LIST
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import java.time.LocalDate
import java.time.LocalTime

private val CATEGORIES = listOf("Courses", "Maison", "Transport", "Enfants", "Sorties", "Santé", "Autre")
private val CHORE = CardType(
    "foyer.tour", "Tâche partagée", "Tâches partagées", listOf(Field("tour", "Qui, chacun son tour", LIST)),
    titleLabel = "Tâche", due = "Prochaine fois", repeats = true, checkable = true, unique = true,
)
private val EXPENSE = CardType(
    "foyer.depense", "Dépense", "Dépenses", listOf(
        Field("montant", "Montant", NUMBER, unit = "€"), Field("categorie", "Catégorie", CHOICE, CATEGORIES), Field("jour", "Jour", DATE),
        Field("payeur", "Payé par"), Field("partage", "Partagé entre", LIST),
    ), titleLabel = "Quoi", photo = true,
)
private val BUDGET = CardType("foyer.budget", "Budget du mois", "Budgets", listOf(Field("montant", "Par mois", NUMBER, unit = "€")), titleLabel = "Catégorie", unique = true)
private val ROUTINE = CardType(
    "foyer.routine", "Routine", "Routines", listOf(Field("heure", "Heure"), Field("etapes", "Étapes", LIST)), titleLabel = "Routine", due = "Prochaine fois", repeats = true, checkable = true, unique = true,
)
private const val ME = "Moi"

/** Foyer : chacun son tour, les dépenses dictées, qui doit quoi, et les routines. */
internal object HouseholdModule : Module(MiniApp.HOUSEHOLD, listOf(CHORE, EXPENSE, BUDGET, ROUTINE), "42 € de courses, ou Vaisselle à tour de rôle : Paul, Léa, moi") {
    private val PAID = rx("^(?:(j'ai|on a|\\p{L}+ a) (?:payé|dépensé|réglé|avancé|mis) )?$MONEY (?:de |d'|pour |en |chez |au |à )(?:la |le |les |l')?(.+)$")
    private val PAID_FOR = rx("^(j'ai|on a|\\p{L}+ a) (?:payé|réglé|avancé) (?:la |le |les |l')?(.+?),? (?:à |pour )?$MONEY$")
    private val COLON = rx("^(\\p{L}[\\p{L}' -]{1,30}?) ?: ?$MONEY$")
    private val SHARED = rx(",? (?:à partager|partagée?|pour|à diviser|divisée?) (?:avec|entre|en) (.+)$")
    private val TURNS = rx("^(?:(?:tour de rôle|à tour de rôle|chacun son tour)(?: pour| :)? (?:la |le |les |l')?(.+?) ?: ?(.+)|(?:la |le |les |l')?(.+?) (?:à tour de rôle|chacun son tour) ?(?::|entre)? ?(.+))$")
    private val LIMIT = rx("^(?:le )?budget (?:de |d'|des |du |pour (?:les |la |le )?)?(.+?) ?(?::|est de|de|à)? ?$MONEY(?: par mois)?$")
    private val STEPS = rx("^(?:la )?routine (?:du |de la |de l'|de |d')?(.+?) ?: ?(.+)$")

    private val WORDS = mapOf(
        "Courses" to "courses|supermarché|marché|prisma|lidl|boulangerie|pain|boucherie",
        "Maison" to "loyer|électricité|eau|gaz|internet|meubles?|bricolage|ménage|chauffage|assurance",
        "Transport" to "essence|gasoil|diesel|train|bus|taxi|parking|péage|métro|garage|voiture|avion|recharge",
        "Enfants" to "cantine|école|crèche|jouets?|couches|nounou|garderie|baby-sitter",
        "Sorties" to "resto|restaurant|cinéma|ciné|bar|concert|café|musée|sortie|théâtre|spectacle",
        "Santé" to "pharmacie|médecin|dentiste|médicaments?|opticien|kiné",
    ).mapValues { word(it.value) }
    internal fun category(text: String) = WORDS.entries.firstOrNull { it.value.containsMatchIn(text) }?.key ?: "Autre"

    private fun people(text: String) = text.split(Regex(",| et |;|/")).map { it.trim() }.filter { it.isNotEmpty() }.map { if (it.lowercase() in setOf("moi", "je", "nous")) ME else it.capitalized() }.distinct()

    override fun read(said: Said): Card? {
        val whole = said.clause.trimEnd('.', '!')
        LIMIT.groups(whole)?.let { return Card(BUDGET.id, CATEGORIES.find { name -> sameName(name, it[0]) } ?: title(it[0])).with("montant" to money(whole)) }
        TURNS.groups(said.rest)?.let { groups ->
            val names = people(groups[1].ifEmpty { groups[3] })
            if (names.size > 1) return Card(CHORE.id, title(groups[0].ifEmpty { groups[2] }), due = said.date ?: said.today, repeat = said.repeat).with("tour" to names.joinToString("\n"))
        }
        STEPS.groups(whole)?.let { (name, steps) ->
            return Card(ROUTINE.id, title(name), due = said.today, repeat = said.repeat ?: dev.cairn.agent.domains.items.Repeat(dev.cairn.agent.domains.items.RepeatUnit.DAY))
                .with("etapes" to steps.split(Regex(",|;| puis | et ")).map { it.trim().capitalized() }.filter { it.isNotEmpty() }.joinToString("\n"), "heure" to said.time)
        }
        if (said.asked || said.date != null && said.date > said.today) return null
        val shared = SHARED.find(said.rest)
        val text = if (shared == null) said.rest else said.rest.removeRange(shared.range)
        val amount = money(text) ?: return null
        val (who, what) = PAID.groups(text)?.let { it[0] to it[3] } ?: PAID_FOR.groups(text)?.let { it[0] to it[1] } ?: COLON.groups(text)?.let { "" to it[0] } ?: return null
        val payer = who.removeSuffix(" a").takeUnless { it.isEmpty() || it.lowercase() in setOf("j'ai", "on") }?.capitalized() ?: ME
        val split = shared?.groupValues?.get(1)?.let { rest -> if (rest.trim().lowercase() in setOf("deux", "2")) emptyList() else (people(rest) + ME + payer).distinct() }.orEmpty()
        return Card(EXPENSE.id, title(what)).with("montant" to amount, "categorie" to category(what), "jour" to (said.date ?: said.today), "payeur" to payer, "partage" to split.joinToString("\n"))
    }

    /** Fait : au suivant de la liste. */
    override fun checked(card: Card, today: LocalDate): Card {
        val next = super.checked(card, today)
        val turns = card.list("tour")
        if (turns.size < 2) return next
        return next.copy(done = false).with("tour" to (turns.drop(1) + turns.first()).joinToString("\n"))
    }

    override fun alarms(card: Card, day: LocalDate): List<LocalTime> {
        if (card.type != ROUTINE.id) return super.alarms(card, day)
        val time = runCatching { LocalTime.parse(card["heure"]) }.getOrNull() ?: return emptyList()
        return if (card.repeat?.on(card.due ?: day)?.first(day) == day) listOf(time) else emptyList()
    }

    private fun month(view: ModuleView) = view.of(EXPENSE).filter { it.date("jour")?.let { day -> day.year == view.today.year && day.month == view.today.month } == true }
    private fun total(cards: List<Card>) = cards.mapNotNull { it.number("montant") }.sum()

    /** Ce que chacun a avancé, moins sa part. Positif : on lui doit. */
    internal fun balance(expenses: List<Card>): Map<String, Double> {
        val sums = mutableMapOf<String, Double>()
        for (card in expenses) {
            val people = card.list("partage")
            if (people.isEmpty()) continue
            val amount = card.number("montant") ?: continue
            val payer = card["payeur"].ifEmpty { ME }
            sums.merge(payer, amount, Double::plus)
            people.forEach { sums.merge(it, -amount / people.size, Double::plus) }
        }
        return sums.filterValues { kotlin.math.abs(it) >= 0.01 }
    }

    /** Le moins de virements possible, du plus grand écart au plus petit. */
    internal fun settle(balance: Map<String, Double>): List<Triple<String, String, Double>> {
        val left = balance.toMutableMap()
        return buildList {
            while (true) {
                val from = left.minByOrNull { it.value }?.takeIf { it.value < -0.01 } ?: break
                val to = left.maxByOrNull { it.value }?.takeIf { it.value > 0.01 } ?: break
                val amount = minOf(-from.value, to.value)
                add(Triple(from.key, to.key, amount))
                left[from.key] = from.value + amount
                left[to.key] = to.value - amount
            }
        }
    }

    private fun spending(view: ModuleView): Highlight? {
        val cards = month(view).ifEmpty { return null }
        val top = cards.groupBy { it["categorie"].ifEmpty { "Autre" } }.mapValues { total(it.value) }.entries.sortedByDescending { it.value }
        val limits = view.of(BUDGET).mapNotNull { limit ->
            val spent = if (sameName(limit.title, "total")) total(cards) else total(cards.filter { sameName(it["categorie"], limit.title) || sameName(it.title, limit.title) })
            limit.number("montant")?.let { "${limit.title} : ${euros(spent)} sur ${euros(it)}" + if (spent < it) ", reste ${euros(it - spent)}" else "" }
        }
        return Highlight("Ce mois-ci", listOf("${euros(total(cards))} en tout, surtout ${top.first().key.lowercase()} (${euros(top.first().value)})") + limits)
    }

    private fun debts(view: ModuleView): Highlight? {
        val moves = settle(balance(view.of(EXPENSE).filter { !it.done }))
        if (moves.isEmpty()) return null
        val paid = view.of(EXPENSE).filter { !it.done && it.list("partage").isNotEmpty() }.map { it.copy(done = true) }
        return Highlight("Pour être quittes", moves.map { (from, to, amount) -> "$from → $to : ${euros(amount)}" }, listOf(HighlightAction("C'est réglé", Does.Save(paid))))
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val chores = view.of(CHORE).filter { it.due == null || it.due <= view.today.plusDays(7) }.sortedWith(compareBy(nullsLast()) { it.due }).take(5)
        val routine = view.of(ROUTINE).filter { it.due == null || it.due <= view.today }.minByOrNull { kotlin.math.abs((runCatching { LocalTime.parse(it["heure"]).toSecondOfDay() }.getOrDefault(0)) - view.now.toLocalTime().toSecondOfDay()) }
        return listOfNotNull(
            Highlight("Chacun son tour", chores.map { "${it.title} : ${it.list("tour").firstOrNull() ?: "à décider"}" + (it.due?.let { day -> ", ${inDays(maxOf(day, view.today), view.today)}" } ?: "") }).takeIf { chores.isNotEmpty() },
            routine?.let { Highlight("Routine ${it.title.lowercase()}", it.list("etapes"), listOf(HighlightAction("C'est fait", Does.Save(checked(it, view.today))))) },
            spending(view), debts(view),
        )
    }

    override fun answer(question: String, view: ModuleView): String? = when {
        Regex("depense|budget|combien .*(?:courses|mois)").containsMatchIn(question) -> spending(view)?.lines?.joinToString("\n") ?: "Aucune dépense notée ce mois-ci."
        Regex("qui doit|on se doit|quittes|ardoise").containsMatchIn(question) -> debts(view)?.lines?.joinToString("\n") ?: "Vous êtes quittes."
        Regex("(?:a qui|c'est) (?:le |son )?tour|qui (?:fait|sort|doit faire)").containsMatchIn(question) ->
            view.of(CHORE).find { mentions(question, it.title) }?.let { "${it.title} : c'est le tour de ${it.list("tour").firstOrNull() ?: "personne"}." }
        else -> null
    }

    override fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card = if (card.type != EXPENSE.id) card else card
        .copy(title = card.title.ifBlank { printedTitle(lines).orEmpty() })
        .let { it.with("montant" to it["montant"].ifEmpty { printedPrices(lines).maxOrNull() }, "jour" to it["jour"].ifEmpty { printedDates(lines).filter { day -> day <= today }.maxOrNull() ?: today }, "categorie" to it["categorie"].ifEmpty { category(it.title) }) }
}
