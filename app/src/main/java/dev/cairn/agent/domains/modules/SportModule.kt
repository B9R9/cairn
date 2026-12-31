package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.durationLabel
import dev.cairn.agent.domains.kitchen.decimal
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import dev.cairn.agent.domains.modules.FieldKind.STARS
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

private val SPORTS = listOf("Course", "Vélo", "Marche", "Natation", "Musculation", "Yoga", "Autre")
private val WORKOUT = CardType(
    "sport.seance", "Séance", "Séances", listOf(
        Field("sport", "Sport", CHOICE, SPORTS), Field("km", "Distance", NUMBER, unit = "km"), Field("minutes", "Durée", NUMBER, unit = "min"),
        Field("forme", "Ressenti", STARS), Field("jour", "Jour", DATE),
    ), titleLabel = "Séance",
)
private val WEIGHT = CardType("sport.poids", "Pesée", "Pesées", listOf(Field("kg", "Poids", NUMBER, unit = "kg"), Field("jour", "Jour", DATE)))
private val FOOD = CardType("sport.repas", "Repas noté", "Repas notés", listOf(Field("jour", "Jour", DATE)), titleLabel = "Ce que j'ai mangé", photo = true)
private val GOAL = CardType("sport.objectif", "Objectif", "Objectifs", listOf(Field("fois", "Séances par semaine", NUMBER)), titleLabel = "Objectif", unique = true)

/** Sport et bien-être : les séances dictées après l'effort. Ces données ne quittent jamais le téléphone. */
internal object SportModule : Module(MiniApp.SPORT, listOf(WORKOUT, WEIGHT, FOOD, GOAL), "5 km en 28 minutes") {
    private val KINDS = listOf(
        "Vélo" to word("vélo|gravel|vtt|roulé|cyclisme|home trainer"), "Marche" to word("à pied|marche|marché|rando|randonnée|balade|promenade"),
        "Natation" to word("natation|nagé|nage|piscine|crawl"), "Musculation" to word("muscu|musculation|gainage|renforcement|pompes|squats|haltères|salle de sport"),
        "Yoga" to word("yoga|pilates|étirements|stretching"), "Autre" to word("tennis|foot|football|basket|judo|danse|ski|escalade|badminton|padel|boxe|hand|volley|rameur|aviron|hockey|patin|squash|escrime|surf|kayak"),
        "Course" to word("course|couru|footing|jogging|running|courir|fractionné"),
    )
    private val KM = rx("(\\d{1,3}(?:[.,]\\d{1,2})?) ?(?:km|kilomètres?|bornes)(?!\\p{L}|/)")
    private val TIME = rx("(?:(\\d{1,2}) ?(?:h|heures?)(?!\\p{L}) ?(\\d{1,2})?|(\\d{1,3}) ?(?:min|minutes?|mn)(?!\\p{L}))")
    private val WEIGHS = rx("^(?:je (?:pèse|fais)|poids ?:?|pesée ?:?|ce matin je pèse) (?:du )?(\\d{2,3}(?:[.,]\\d{1,2})?) ?(?:kg|kilos?)(?: (\\d{3}))?$")
    private val ATE = rx("^(?:j'ai mangé|repas mangé ?:?|(?:ce midi|ce soir|ce matin) j'ai mangé) (.+)$")
    private val TARGET = rx("^(?:objectif|je veux faire|mon objectif est de faire) ?:? ?(\\d) (?:séances?|fois|entraînements?|sorties?)(?: de sport| de course)? par semaine$")
    private val FUTURE = word("courir|nager|marcher|faire|rouler|pédaler|demain|prochaine?|prévu|je vais|on va|faut|voudrais")

    override fun read(said: Said): Card? {
        val text = said.clause.trimEnd('.', '!')
        TARGET.groups(text)?.let { return Card(GOAL.id, "${it[0]} séances par semaine").with("fois" to it[0]) }
        if (said.asked || said.repeat != null || FUTURE.containsMatchIn(text) || said.date != null && said.date > said.today && said.time == null) return null
        val day = if (word("hier").containsMatchIn(text)) said.today.minusDays(1) else said.date?.takeIf { it <= said.today } ?: said.today
        WEIGHS.groups(text)?.let { (kilos, grams) ->
            val value = kilos.replace(',', '.').toDouble() + (grams.toIntOrNull() ?: 0) / 1000.0
            return Card(WEIGHT.id, "${decimal(value)} kg").with("kg" to value, "jour" to day)
        }
        ATE.groups(text)?.let { return Card(FOOD.id, title(it[0])).with("jour" to day) }
        val sport = KINDS.firstOrNull { it.second.containsMatchIn(text) }?.first
        val km = KM.groups(text)?.get(0)?.replace(',', '.')?.toDouble()
        val minutes = TIME.groups(text)?.let { (h, m, only) -> only.toIntOrNull() ?: h.toIntOrNull()?.let { it * 60 + (m.toIntOrNull() ?: 0) } }
        // « 5 km » seul ou « yoga à 18h » ne racontent pas une séance.
        if (minutes == null && (km == null || sport == null) || km == null && sport == null) return null
        if (said.time != null && minutes != null && !rx("(?:pendant|en|de|durant) ?\\d|\\d+ ?(?:min|mn)|\\d ?h(?:eures?)? ?(?:\\d{2} )?(?:de|d')|\\p{L} [1-5] ?h(?:eures?)?(?: ?\\d{2})?$").containsMatchIn(text)) return null
        if (rx("(?:^|\\s)(?:à|vers|dès) \\d{1,2} ?h").containsMatchIn(text) || rx("de route|de trajet|en voiture").containsMatchIn(text)) return null
        val kind = sport ?: "Course"
        val name = if (kind == "Autre") title(KINDS.first { it.first == "Autre" }.second.find(text)!!.value) else kind
        return Card(WORKOUT.id, name).with("sport" to kind, "km" to km, "minutes" to minutes, "jour" to day)
    }

    private fun pace(card: Card): Double? = card.number("minutes")?.let { m -> card.number("km")?.takeIf { it > 0 }?.let { m / it } }
    private fun paceLabel(pace: Double) = "%d:%02d par km".format(pace.toInt(), ((pace - pace.toInt()) * 60).toInt())
    private fun sorted(view: ModuleView, type: CardType) = view.of(type).filter { it.date("jour") != null }.sortedBy { it["jour"] }

    override fun highlights(view: ModuleView): List<Highlight> {
        val all = sorted(view, WORKOUT)
        val monday = view.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = all.filter { it.date("jour")!! >= monday }
        val goal = view.of(GOAL).lastOrNull()?.number("fois")?.toInt()
        val runs = all.filter { it["sport"] == "Course" && pace(it) != null }
        val weights = sorted(view, WEIGHT).mapNotNull { it.number("kg") }
        return listOfNotNull(
            Highlight("Cette semaine", listOfNotNull(
                "${week.size} séance${if (week.size > 1) "s" else ""}" + (goal?.let { " sur $it" } ?: ""),
                week.mapNotNull { it.number("km") }.sum().takeIf { it > 0 }?.let { "${decimal(it)} km" },
                week.mapNotNull { it.number("minutes") }.sum().toLong().takeIf { it > 0 }?.let(::durationLabel),
            )).takeIf { all.isNotEmpty() || goal != null },
            runs.takeIf { it.size >= 2 }?.let { list ->
                Highlight("Course", listOf("Dernière : ${paceLabel(pace(list.last())!!)}", "Ta plus rapide : ${paceLabel(list.minOf { pace(it)!! })}"), chart = list.takeLast(20).map { 60 / pace(it)!! })
            },
            // Une courbe, sans commentaire : à chacun d'en penser ce qu'il veut.
            weights.takeIf { it.size >= 2 }?.let { Highlight("Poids", listOf("${decimal(it.last())} kg"), chart = it.takeLast(30)) },
        )
    }

    override fun answer(question: String, view: ModuleView): String? =
        if (!Regex("sport|seance|couru|entraine|kilometres").containsMatchIn(question)) null
        else highlights(view).firstOrNull { it.title == "Cette semaine" }?.let { "Cette semaine : " + it.lines.joinToString(", ") + "." } ?: "Aucune séance notée."
}
