package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.LIST
import java.time.LocalDate
import java.time.LocalTime

private val MEDICINE = CardType(
    "sante.medicament", "Médicament", "Médicaments", listOf(
        Field("personne", "Pour qui"), Field("dose", "Dose, telle qu'écrite sur l'ordonnance"), Field("heures", "Heures de prise, une par ligne", LIST),
        Field("fin", "Jusqu'au", DATE), Field("pris", "Dernière prise notée"),
    ), titleLabel = "Médicament", photo = true,
)
private val VACCINE = CardType("sante.vaccin", "Vaccin", "Vaccins", listOf(Field("personne", "Pour qui"), Field("fait", "Fait le", DATE)), titleLabel = "Vaccin", due = "Rappel", remindDays = 30, photo = true)
private val QUESTION = CardType("sante.question", "Question pour le médecin", "Questions pour le médecin", listOf(Field("personne", "Pour qui")), titleLabel = "Question", checkable = true)
private val RECORD = CardType("sante.carnet", "Page du carnet de santé", "Carnet de santé", listOf(Field("personne", "Pour qui"), Field("jour", "Date", DATE)), titleLabel = "Quoi", photo = true)

/** Santé de la famille : rien que des rappels et des notes. Cairn ne donne aucun conseil et ne change jamais une dose. */
internal object HealthModule : Module(MiniApp.HEALTH, listOf(MEDICINE, VACCINE, QUESTION, RECORD), "Amoxicilline à 8h et 20h pendant 7 jours pour Tom") {
    private const val FORM = "comprimés?|cachets?|gélules?|cuillères?|gouttes?|doses?|sachets?|ampoules?|bouffées?|pipettes?|ml|mg"
    private val TAKES = rx("^(?:$ARTICLE(?:médicament|traitement) ?:? ?)(.+)$|^(?:prendre |donner )?((?:\\d+|une?|deux|demi) (?:$FORM) (?:de |d'|du )?.+)$")
    private val HOURS = Regex("(\\d{1,2}) ?h(?:eures?)? ?(\\d{2})?(?!\\d)", RegexOption.IGNORE_CASE)
    private val DURING = rx("(?:pendant|durant) (\\d{1,3}) ?(jours?|semaines?|mois)")
    private val FOR = rx(" (?:pour|à) ((?:mon |ma )?\\p{L}+)$")
    private val TIMES = mapOf("matin" to "08:00", "midi" to "12:00", "soir" to "20:00", "coucher" to "22:00")
    private val PER_DAY = listOf(rx("(?:3|trois) fois par jour") to "matin, midi et soir", rx("(?:2|deux) fois par jour") to "matin et soir", rx("(?:1|une) fois par jour") to "matin", rx("tous les (matin|midi|soir)s") to "$1")
    private val VACCINATED = rx("^(?:(?:le )?vaccin (?:de |d'|du )?|(\\p{L}+) (?:a eu|a fait|est vacciné(?:e)? contre) (?:son |le |la |l')?(?:vaccin|rappel)? ?(?:de |du |contre )?(?:le |la |l')?)(.+)$")
    private val VACCINE_DUE = rx("^(?:le )?rappel (?:du |de |de la |d')(?:vaccin (?:de |du |contre )?(?:le |la |l')?)?(tétanos|dtp|grippe|covid|rougeole|coqueluche|hépatite [abc]|méningite|ror|fièvre jaune|rage|zona)(?: (?:de |d'|pour )(\\p{L}+))?(?: (?:est|c'est))?(?: (?:en|le|pour))?$")
    private val ASK_DOCTOR = rx("^(?:question(?:s)? pour le (?:médecin|docteur|pédiatre|dentiste) ?:? ?|demander (?:au |à la |à mon )(?:médecin|docteur|pédiatre|dentiste|sage-femme) (?:si |pourquoi |comment |pour )?)(.+)$")

    override fun read(said: Said): Card? {
        val text = said.clause.trimEnd('.', '!')
        ASK_DOCTOR.groups(text)?.let { return Card(QUESTION.id, title(it[0])) }
        VACCINE_DUE.groups(said.rest)?.takeIf { said.date != null && said.time == null }?.let { (what, who) ->
            return Card(VACCINE.id, title(what), due = said.date).with("personne" to who)
        }
        val takes = TAKES.groups(text) ?: return null
        val dictated = PER_DAY.fold(takes[0].ifEmpty { takes[1] }) { said, (often, times) -> often.replace(said, times) }
        val evening = word("soir").containsMatchIn(dictated) && !word("matin").containsMatchIn(dictated)
        val exact = HOURS.findAll(dictated).mapNotNull { m -> runCatching { LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toIntOrNull() ?: 0) }.getOrNull() }.toList()
        // « le soir à 8h » : une seule prise, à 20h.
        val hours = exact.map { if (evening && it.hour in 5..11) it.plusHours(12) else it }.map { it.toString() }.ifEmpty { TIMES.filterKeys { word(it).containsMatchIn(dictated) }.values }
        // Sans heure, « deux cuillères de sirop » peut être une recette.
        if (hours.isEmpty() && takes[0].isEmpty()) return null
        val length = DURING.groups(dictated)
        val end = length?.let { (count, unit) ->
            when { unit.startsWith("j", true) -> said.today.plusDays(count.toLong() - 1); unit.startsWith("s", true) -> said.today.plusWeeks(count.toLong()).minusDays(1); else -> said.today.plusMonths(count.toLong()).minusDays(1) }
        }
        var name = DURING.replace(dictated, "").trim()
        val who = FOR.groups(name)?.get(0)?.let { personName(it, said.view) }
        if (who != null) name = FOR.replace(name, "")
        name = name.replace(rx("(?:,|(?<!\\p{L})(?:à|et|le|au|matin|midi|soir|coucher|tous les jours|chaque jour|par jour)(?!\\p{L})|\\d{1,2} ?h(?:eures?)? ?\\d{0,2})"), " ").replace(Regex("\\s+"), " ")
        val dose = rx("(?:\\d+|une?|deux|demi) (?:$FORM)(?!\\p{L})").find(name)?.value.orEmpty()
        val medicine = title(name.replace(dose, "").trim().replace(rx("^(?:de |d'|du )"), "")).ifEmpty { return null }
        return Card(MEDICINE.id, medicine).with("personne" to who, "dose" to dose, "heures" to hours.distinct().sorted().joinToString("\n"), "fin" to end)
    }

    private fun active(card: Card, day: LocalDate) = card.type == MEDICINE.id && card.date("fin")?.let { it >= day } != false
    private fun times(card: Card) = card.list("heures").mapNotNull { runCatching { LocalTime.parse(it.replace('h', ':').let { t -> if (t.endsWith(":")) t + "00" else t }.padStart(5, '0')) }.getOrNull() }

    override fun alarms(card: Card, day: LocalDate): List<LocalTime> =
        if (card.type != MEDICINE.id) super.alarms(card, day) else if (active(card, day)) times(card) else emptyList()

    override fun highlights(view: ModuleView): List<Highlight> {
        val doses = view.of(MEDICINE).filter { active(it, view.today) }.flatMap { card ->
            times(card).filter { "${view.today}T$it" > card["pris"] }.map { it to card }
        }.sortedBy { it.first }
        val questions = view.open(QUESTION)
        return listOfNotNull(
            doses.firstOrNull()?.let { (time, card) ->
                Highlight(
                    "À prendre aujourd'hui", doses.map { (at, it) -> "$at : ${it.title}" + listOf(it["dose"], it["personne"]).filter(String::isNotEmpty).joinToString(", ").let { more -> if (more.isEmpty()) "" else " ($more)" } },
                    listOf(HighlightAction("Pris : ${card.title}, $time", Does.Save(card.with("pris" to "${view.today}T$time")))),
                )
            },
            Highlight("Pour le prochain rendez-vous", questions.map { it.title }).takeIf { questions.isNotEmpty() },
        )
    }

    override fun answer(question: String, view: ModuleView): String? = when {
        Regex("medicament|traitement|a prendre").containsMatchIn(question) -> highlights(view).find { it.title.startsWith("À prendre") }?.lines?.joinToString("\n") ?: "Plus rien à prendre aujourd'hui, d'après tes fiches."
        "vaccin" in question -> view.of(VACCINE).joinToString("\n") { "${it.title} : ${it.line(view.today)}" }.ifEmpty { null }
        else -> null
    }

    override fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card =
        // Une dose mal lue serait dangereuse : seul le nom est repris, à relire.
        card.copy(title = card.title.ifBlank { printedTitle(lines).orEmpty() })
}
