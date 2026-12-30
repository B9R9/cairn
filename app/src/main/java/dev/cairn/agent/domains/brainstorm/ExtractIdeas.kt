package dev.cairn.agent.domains.brainstorm

import dev.cairn.agent.domains.agenda.Confidence
import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.kitchen.KitchenTarget
import dev.cairn.agent.domains.kitchen.kitchenTarget
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale

/** Proposition tirée de la conversation. Elle ne devient un item qu'après validation. */
data class Idea(
    val kind: ItemKind,
    val title: String,
    /** Phrase d'origine, pour garder le contexte. */
    val details: String,
    val important: Boolean = false,
    val dueAt: Long? = null,
    val dueHasTime: Boolean = false,
    /** Rangée dans Coursy plutôt que dans les notes et actions. */
    val kitchen: KitchenTarget? = null,
    /** Faux : seule l'heure l'a fait remarquer, comme « dentiste demain à 9h ». */
    val asked: Boolean = true,
)

data class Extraction(
    val ideas: List<Idea>,
    /** Phrases sans tournure reconnue : montrées à l'utilisateur, jamais perdues en silence. */
    val others: List<String>,
)

/** Point de branchement du futur LLM local (C11). */
fun interface IdeaExtractor {
    fun extract(speech: String): Extraction
}

/** Repère les idées et les actions par tournures françaises et dates, sans LLM. */
class ExtractIdeas(private val clock: Clock = Clock.systemDefaultZone()) : IdeaExtractor {
    private val parser = ParseFrenchEvent(clock)

    override fun extract(speech: String): Extraction {
        val ideas = mutableListOf<Idea>()
        val others = mutableListOf<String>()
        for (sentence in normalizeHours(speech).split(SENTENCE_END).map(::clean)) {
            if (sentence.isEmpty()) continue
            for (part in splitOnCues(sentence)) {
                val idea = toIdea(part, sentence)
                if (idea != null) ideas += idea
                else if (part.text.count { it == ' ' } >= MIN_SPACES_KEPT) others += part.text
            }
        }
        return Extraction(ideas, others)
    }

    /** Une dictée n'a souvent aucune ponctuation : chaque tournure ouvre une nouvelle idée. */
    private fun splitOnCues(sentence: String): List<Part> {
        val lower = sentence.lowercase(Locale.FRENCH)
        val cues = CUES.flatMap { cue -> cue.pattern.findAll(lower).map { Hit(cue, it.range.first, it.range.last + 1) } }
            .sortedWith(compareBy({ it.start }, { -it.end }))
            .fold(emptyList<Hit>()) { kept, hit ->
                val previous = kept.lastOrNull()
                when {
                    previous == null -> kept + hit
                    hit.start < previous.end -> kept
                    // « il faut penser à… » : une seule idée, la dernière tournure donne le titre.
                    lower.substring(previous.end, hit.start).isBlank() ->
                        kept.dropLast(1) + hit.copy(start = previous.start)
                    else -> kept + hit
                }
            }
        if (cues.isEmpty()) return listOf(Part(sentence, null, 0))

        val parts = mutableListOf<Part>()
        val lead = clean(sentence.substring(0, cues.first().start))
        // « demain il faut… » : un début court appartient à la première idée.
        val leadIsShort = lead.split(' ').size <= MAX_LEAD_WORDS
        if (!leadIsShort) parts += Part(lead, null, 0)
        cues.forEachIndexed { i, hit ->
            val from = if (i == 0 && leadIsShort) 0 else hit.start
            val to = cues.getOrNull(i + 1)?.start ?: sentence.length
            parts += Part(sentence.substring(from, to).trim(), hit.cue, hit.end - from)
        }
        return parts
    }

    private fun toIdea(part: Part, sentence: String): Idea? {
        val due = findDue(part.text)
        val cue = part.cue
        if (cue == null && due?.hasTime != true && kitchenTarget(part.text) == null) return null

        val afterCue = if (cue == null) "" else clean(part.text.drop(part.cueEnd))
        if (cue != null && afterCue.isEmpty()) return null
        val keepsCue = cue == null || !cue.strip || afterCue.lowercase(Locale.FRENCH).startsWith("qu")
        val text = if (keepsCue) clean(part.text) else afterCue
        // L'urgence devient l'importance de l'item : inutile de la répéter en tête du titre.
        val title = shorten(clean(text.replace(LEADING_URGENCY, "")))
        return Idea(
            kind = cue?.kind ?: ItemKind.ACTION,
            title = title,
            details = sentence.takeIf { !it.equals(title, ignoreCase = true) }.orEmpty(),
            important = IMPORTANT.containsMatchIn(part.text.lowercase(Locale.FRENCH)),
            dueAt = due?.millis,
            dueHasTime = due?.hasTime ?: false,
            kitchen = kitchenTarget(title),
            asked = cue != null,
        )
    }

    private fun findDue(text: String): Due? {
        val lower = text.lowercase(Locale.FRENCH)
        if (PAST.containsMatchIn(lower)) return null
        // « dans 2h » et « depuis 2h » ne sont pas des heures, contrairement à ce que lirait le parseur.
        val draft = parser.parse(lower.replace(DURATION, " ")) ?: return null
        val hasTime = draft.confidence == Confidence.FULL
        var start = OffsetDateTime.parse(draft.startIso).atZoneSameInstant(clock.zone)
        val today = LocalDate.now(clock)
        val saysToday = "aujourd" in lower
        if (hasTime && !saysToday && start.toLocalDate() == today && start.toInstant() < clock.instant()) {
            start = start.plusDays(1)
        }
        if (!hasTime) start = start.toLocalDate().atStartOfDay(clock.zone)
        return Due(start.toInstant().toEpochMilli(), hasTime)
    }

    private data class Part(val text: String, val cue: Cue?, val cueEnd: Int)
    private data class Hit(val cue: Cue, val start: Int, val end: Int)
    private data class Due(val millis: Long, val hasTime: Boolean)
}

/** [strip] : la tournure est retirée du titre (« il faut appeler Paul » devient « Appeler Paul »). */
private class Cue(val kind: ItemKind, val strip: Boolean, pattern: String) {
    // Pas de \b : son sens diffère entre la JVM et Android devant une lettre accentuée.
    val pattern = Regex("(?<![\\p{L}'’-])(?:$pattern)(?:(?<=['’])|(?![\\p{L}]))")
}

private const val WHO = "(?: que (?:je|tu|nous)| que j['’]| qu['’]on)?"

private val CUES = listOf(
    Cue(ItemKind.ACTION, true, "(?:il )?(?:ne )?(?:faut|faudra|faudrait) (?:surtout )?pas (?:que (?:je|tu|nous) |qu['’]on )?oubli(?:er|e|es|ions)(?: de| d['’])?"),
    Cue(ItemKind.ACTION, true, "(?<!ne )(?<!est-ce qu['’]il )(?:il )?(?:faut|faudra|faudrait)(?! pas(?!\\p{L}))$WHO"),
    Cue(ItemKind.ACTION, true, "(?:je|tu) dois(?! dire| avouer| pas(?!\\p{L}))|on doit(?! dire| pas(?!\\p{L}))|nous devons"),
    Cue(ItemKind.ACTION, true, "(?:penser|pense|pensez|pensons) à(?! rien)"),
    Cue(ItemKind.ACTION, true, "(?:n['’]oublie|n['’]oublions|n['’]oubliez|ne pas oublier)(?: pas)?(?: de| d['’])?"),
    Cue(ItemKind.ACTION, true, "(?:rappelle[- ]moi|(?:il )?faut (?:me )?rappeler(?= d))(?: de| d['’])?|à faire(?= ?:)"),
    Cue(ItemKind.NOTE, true, "(?:j['’]ai une |une autre |autre |nouvelle )?idée ?:|j['’]ai une idée|(?:on|je|tu) (?:pourrait|pourrais)"),
    Cue(ItemKind.NOTE, false, "et si (?:on|je|nous)|pourquoi (?:ne )?pas|(?:ce|ça) serait (?:bien|cool|super|sympa)|j['’]aimerais|j['’]aimerai"),
)

private val SENTENCE_END = Regex("[.!?;](?=\\s|$)|[\\n…]+")
private val DURATION = Regex("(?:pendant|dans|durant|depuis) \\d+ ?(?:h|min|jour|semaine|mois)\\p{L}*(?:\\d{2})?")
private val PAST = Regex("(?<!\\p{L})(?:hier|derni(?:er|ère)|passée?)(?!\\p{L})")
private val IMPORTANT = Regex("(?<!\\p{L})(?:urgent|urgente|important|importante|absolument|impérativement|en priorité)(?!\\p{L})")
private val LEADING_URGENCY = Regex("^(?:absolument|impérativement) ", RegexOption.IGNORE_CASE)
private val SPOKEN_HOUR = Regex("(\\d{1,2}) ?(?:heures?|h)(?: ?(\\d{2}))?(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
private val EDGES = Regex(
    "^(?:[\\s,:-]+|(?:euh|heu|bah|ben|bon|alors|donc|voilà|du coup|en fait|et puis|et|ok|ouais|oui)(?=[\\s,]|$))+" +
        "|(?:[\\s,:-]+(?:euh|heu|et puis|et|donc|puis|ensuite|que|mais|hein|voilà|aussi|je pense qu['’]?))*[\\s,:-]*$",
    RegexOption.IGNORE_CASE,
)

private const val MIN_SPACES_KEPT = 2
private const val MAX_LEAD_WORDS = 4
private const val MAX_TITLE = 80

/** « 14 heures 30 » et « 14 h 30 » deviennent « 14h30 », la forme connue du parseur. */
internal fun normalizeHours(text: String) =
    SPOKEN_HOUR.replace(text) { "${it.groupValues[1]}h${it.groupValues[2]}" }

/** « et si » ouvre une idée : ce « et » n'est pas un mot de liaison. */
private fun clean(text: String): String {
    val trimmed = text.trim()
    val result = if (trimmed.startsWith("et si ", ignoreCase = true)) trimmed else trimmed.replace(EDGES, "")
    return result.trim().replaceFirstChar { it.titlecase(Locale.FRENCH) }
}

private fun shorten(title: String): String {
    if (title.length <= MAX_TITLE) return title
    return title.take(MAX_TITLE - 1).substringBeforeLast(' ').trimEnd(',', ' ') + "…"
}
