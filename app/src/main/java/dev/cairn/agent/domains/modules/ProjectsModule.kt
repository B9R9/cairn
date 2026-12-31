package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.longDayLabel
import dev.cairn.agent.domains.chat.readTiming
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.LIST
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val TRIP = CardType(
    "projets.voyage", "Voyage", "Voyages", listOf(
        Field("retour", "Retour", DATE), Field("avec", "Avec"), Field("budget", "Budget", NUMBER, unit = "€"), Field("transport", "Transport"), Field("logement", "Logement"),
        Field("valise", "La valise", LIST), Field("pret", "Déjà dans la valise", LIST),
    ), titleLabel = "Destination", due = "Départ", remindDays = 7, photo = true, unique = true,
)
private val PROJECT = CardType(
    "projets.projet", "Projet", "Projets", listOf(Field("etapes", "Étapes à faire", LIST), Field("faites", "Étapes faites", LIST), Field("budget", "Budget", NUMBER, unit = "€")),
    titleLabel = "Projet", due = "Objectif", remindDays = 7, checkable = true, unique = true,
)

/** Voyages et projets : la valise, les étapes, une chose à la fois. Les billets et le logement se cherchent dans le navigateur. */
internal object ProjectsModule : Module(MiniApp.PROJECTS, listOf(TRIP, PROJECT), "Voyage à Rome du 12 au 16 mai, ou Projet cabane : plan, bois, murs") {
    private val GOING = rx("^(?:(?:un )?voyage|(?:nos |mes |les )?vacances|(?:un )?séjour|(?:un )?week-end|(?:on|je) (?:part|pars) en (?:voyage|vacances)) (?:à |en |au |aux |dans (?:le |la |les |l')|chez )(.+?)(?: (?:du|à partir du|le|en|pour|à|au|de))*$")
    private val FROM_TO = rx("du (\\d{1,2}(?:er)?)(?: (\\p{L}+))? au (\\d{1,2}(?:er)?) (\\p{L}+)")
    private val PLAN = rx("^(?:nouveau )?projet (?:de |d')?(.+?) ?: ?(.+)$|^(?:nouveau |j'ai un )projet ?:? (.+)$")
    private val STEP = rx("^(?:ajoute |ajouter )?(?:l'étape |étape )(.+?) (?:au|dans le|pour le) projet (.+)$")
    private val PACK = rx("^(?:ajoute |mets |mettre |prendre )?(.+?) (?:dans (?:la|ma|les) valises?)$")

    private fun pieces(text: String) = text.split(Regex(",|;| puis | et (?=\\p{L}+(?:er|ir|re) )|\\n")).map { it.trim(' ', '-', '•').capitalized() }.filter { it.isNotEmpty() }
    private fun lines(items: List<String>) = items.distinct().joinToString("\n")

    override fun read(said: Said): Card? {
        val text = said.clause.trimEnd('.', '!')
        STEP.groups(text)?.let { (step, name) -> said.view.of(PROJECT).find { mentions(name, it.title) || mentions(it.title, name) }?.let { return Card(PROJECT.id, it.title).with("etapes" to lines(it.list("etapes") + title(step))) } }
        PACK.groups(text)?.let { (what) -> next(said.view)?.let { trip -> return Card(TRIP.id, trip.title).with("valise" to lines(trip.list("valise") + bare(what))) } }
        PLAN.groups(text)?.let { (name, steps, alone) -> return Card(PROJECT.id, title(name.ifEmpty { alone })).with("etapes" to lines(pieces(steps))) }
        val span = FROM_TO.groups(text)
        if (span == null && said.date == null) return null
        val (from, to) = if (span == null) said.date to null else {
            val (first, month, last, end) = span
            val until = readTiming("le $last $end", said.view.now).date
            val start = readTiming("le $first ${month.ifEmpty { end }}", said.view.now).date
            // « du 28 décembre au 3 janvier » : le retour suit toujours le départ.
            start to if (until != null && start != null && until < start) until.plusYears(1) else until
        }
        val where = GOING.groups(if (span == null) said.rest else text.replace(FROM_TO, "").replace(Regex("\\s+"), " ").trim())?.get(0) ?: return null
        if (said.time != null) return null
        return Card(TRIP.id, title(where), due = from).with("retour" to to)
    }

    private fun next(view: ModuleView) = view.of(TRIP).filter { (it.date("retour") ?: it.due)?.let { day -> day >= view.today } == true }.minByOrNull { it.due ?: LocalDate.MAX }

    /** Une valise de départ, à compléter : elle dépend de la durée et de la saison. */
    internal fun suitcase(trip: Card, today: LocalDate): List<String> {
        val start = trip.due ?: today
        val nights = ChronoUnit.DAYS.between(start, trip.date("retour") ?: start.plusDays(3)).toInt().coerceIn(1, 60)
        // Au-delà d'une semaine, on lave le linge sur place.
        val changes = minOf(nights + 1, 8)
        val season = when (start.monthValue) { 12, 1, 2 -> listOf("Manteau", "Bonnet et gants", "Pulls chauds"); in 6..8 -> listOf("Maillot de bain", "Crème solaire", "Chapeau"); else -> listOf("Veste", "Un pull", "Parapluie") }
        return listOf("Papiers d'identité", "Billets et réservations", "Carte bancaire", "Chargeur", "Trousse de toilette", "Médicaments", "$changes hauts", "$changes sous-vêtements et chaussettes", "${(changes + 1) / 2} bas", "Pyjama") + season
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val trip = next(view)
        val projects = view.open(PROJECT).filter { it.list("etapes").isNotEmpty() }
        return listOfNotNull(
            trip?.let { card ->
                val left = card.list("valise") - card.list("pret").toSet()
                val back = card.date("retour")
                Highlight("${card.title}, ${inDays(maxOf(card.due!!, view.today), view.today)}", listOfNotNull(
                    shortDay(card.due, view.today) + (back?.let { " au ${shortDay(it, view.today)}" } ?: ""),
                    left.takeIf { it.isNotEmpty() }?.let { "Dans la valise : ${it.take(3).joinToString()}" + if (it.size > 3) "…" else "" }, "La valise est prête.".takeIf { left.isEmpty() && card.list("pret").isNotEmpty() },
                ), if (card.list("valise").isEmpty()) listOf(HighlightAction("Préparer la valise", Does.Save(card.with("valise" to lines(suitcase(card, view.today))))))
                    else left.take(3).map { thing -> HighlightAction("$thing ✓", Does.Save(card.with("pret" to lines(card.list("pret") + thing)))) })
            },
        ) + projects.take(3).map { card ->
            val step = card.list("etapes").first()
            val rest = card.with("etapes" to lines(card.list("etapes").drop(1)), "faites" to lines(card.list("faites") + step))
            Highlight(card.title, listOf("Prochaine étape : $step"), listOf(HighlightAction("C'est fait", Does.Save(if (rest.list("etapes").isEmpty()) rest.copy(done = true) else rest))))
        } + listOfNotNull(trip?.let { card ->
            val dates = listOfNotNull(card.due, card.date("retour")).joinToString(" au ") { longDayLabel(it) }
            Highlight("Préparer ${card.title}", listOf("La recherche s'ouvre dans ton navigateur, avec le lieu et les dates."), listOf(webSearch("Trajet", "billets ${card.title} $dates"), webSearch("Logement", "logement ${card.title} $dates"), webSearch("À voir", "que voir ${card.title}")))
        })
    }

    override fun answer(question: String, view: ModuleView): String? = when {
        Regex("valise").containsMatchIn(question) -> next(view)?.let { trip -> (trip.list("valise") - trip.list("pret").toSet()).joinToString("\n") { "• $it" }.ifEmpty { "Rien ne manque dans la valise." } }
        Regex("prochain voyage|quand .*(?:part|pars|vacances|voyage)|on part quand").containsMatchIn(question) -> next(view)?.let { "${it.title} : départ ${shortDay(it.due!!, view.today)}, ${inDays(it.due, view.today)}." }
        "projet" in question -> view.open(PROJECT).joinToString("\n") { "• ${it.title}" + (it.list("etapes").firstOrNull()?.let { step -> " : ${step.lowercase()}" } ?: "") }.ifEmpty { null }
        else -> null
    }
}
