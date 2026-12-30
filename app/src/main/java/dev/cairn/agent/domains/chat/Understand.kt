package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.agenda.Confidence
import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.brainstorm.ExtractIdeas
import dev.cairn.agent.domains.brainstorm.Idea
import dev.cairn.agent.domains.brainstorm.IdeaExtractor
import dev.cairn.agent.domains.brainstorm.normalizeHours
import dev.cairn.agent.domains.departure.ParseDeparture
import dev.cairn.agent.domains.departure.ParsedDeparture
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.Importance
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.KitchenTarget
import dev.cairn.agent.domains.kitchen.SHOPPING_HEAD
import dev.cairn.agent.domains.kitchen.kitchenTarget
import dev.cairn.agent.domains.kitchen.unaccented
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** Ce que la personne demande à savoir, sans rien créer. */
internal sealed interface Question {
    data class Agenda(val from: LocalDate, val to: LocalDate) : Question
    data object Meals : Question
    data object Shopping : Question
    /** « Ajoute une note », sans dire laquelle. */
    data object What : Question
    /** Question hors de portée : le dire, plutôt que d'en faire une note. */
    data object Unknown : Question
}

/** Ce que Cairn a compris d'un message. Rien n'est enregistré tant que la personne n'a pas validé. */
internal data class Understood(
    val forms: List<EntryForm> = emptyList(),
    val questions: List<Question> = emptyList(),
    /** [forms] contient la proposition en attente, complétée par ce message. */
    val completes: Boolean = false,
    /** La personne renonce à la proposition en attente. */
    val cancels: Boolean = false,
)

/** Il manque le jour ou l'heure pour l'enregistrer. */
internal val EntryForm.incomplete
    get() = (kind == EntryKind.EVENT || kind == EntryKind.DEPARTURE) && (date == null || time == null)

/** Déduit les actions d'un message, par règles et sans LLM. Un modèle local pourra remplacer [ideas]. */
internal class Understand(
    private val clock: Clock = Clock.systemDefaultZone(),
    private val parser: ParseFrenchEvent = ParseFrenchEvent(clock),
    private val departures: ParseDeparture = ParseDeparture(parser, clock),
    private val ideas: IdeaExtractor = ExtractIdeas(clock),
) {
    /** [awaiting] : proposition à laquelle il manque une date ou une heure, que ce message peut donner. */
    fun understand(message: String, source: ItemSource, kitchen: KitchenState, awaiting: EntryForm? = null): Understood {
        val text = message.trim()
        if (awaiting != null) {
            if (CANCEL.containsMatchIn(text)) return Understood(cancels = true)
            complete(awaiting, text)?.let { return Understood(listOf(it), completes = true) }
        }

        val sentences = text.split(SENTENCES).map { polite(it.trim()) }.filter { it.isNotEmpty() }
        val request = if (sentences.size == 1) sentences.single() else text
        val whole = if (sentences.any { question(it) != null }) null else kitchenTarget(request, kitchen)
        if (whole != null && (sentences.size == 1 && splitVerbs(request).size == 1 || SHOPPING_HEAD.containsMatchIn(text))) {
            return Understood(listOf(kitchenForm(whole, request, source)))
        }

        val forms = mutableListOf<EntryForm>()
        val questions = mutableListOf<Question>()
        val notes = mutableListOf<String>()
        for (sentence in sentences) {
            if (SMALL_TALK.matches(sentence)) continue
            val question = question(sentence)
            if (question != null) questions += question
            else for (clause in splitVerbs(sentence)) if (!read(clause, source, kitchen, forms, notes)) questions += Question.What
        }
        // Une seule note par message : le reste n'a pas à se multiplier dans les listes.
        if (notes.isNotEmpty()) forms += EntryForm().withText(notes.joinToString("\n"), source)
        return Understood(forms, questions.distinct())
    }

    /** Renvoie faux si la demande est vide : « ajoute une note ». */
    private fun read(
        said: String, source: ItemSource, kitchen: KitchenState, forms: MutableList<EntryForm>, notes: MutableList<String>,
    ): Boolean {
        val clause = ORDER_SHOPPING.replace(said.trim(), "Courses : ").let { ORDER_EVENT.replace(it, "Rendez-vous ") }
        for (head in listOf(NOTE_HEAD, ORDER_ACTION, SHOPPING_HEAD)) {
            if (head.find(clause)?.value?.length == clause.length || clause == "Courses :") return false
        }
        val note = NOTE_HEAD.find(clause)
        if (note != null) {
            notes += clause.drop(note.value.length).trim().capitalized()
            return true
        }
        // « dans 20 minutes » : le parseur de dates ne connaît que les heures et les jours nommés.
        val delay = DELAY.find(clause)
        if (delay != null) {
            val found = mutableListOf<EntryForm>()
            readClause(clause.removeRange(delay.range).replace(WORD_BREAK, " ").trim(), source, kitchen, found, mutableListOf())
            val dated = found.singleOrNull()?.takeIf { it.kind.kitchen == null && it.kind != EntryKind.NOTE }
            val at = after(delay)
            if (dated != null && at != null) {
                forms += dated.copy(date = at.first, time = at.second ?: dated.time)
                return true
            }
        }
        readClause(clause, source, kitchen, forms, notes)
        return true
    }

    /** L'heure n'est donnée que pour un délai en minutes ou en heures. */
    private fun after(delay: MatchResult): Pair<LocalDate, LocalTime?>? {
        val (amount, unit) = delay.destructured
        val count = amount.toLongOrNull() ?: 1
        val now = ZonedDateTime.now(clock).withSecond(0).withNano(0)
        val name = unit.lowercase()
        return when {
            name.startsWith("min") -> now.plusMinutes(count).let { it.toLocalDate() to it.toLocalTime() }
            name.startsWith("h") -> now.plusHours(count).let { it.toLocalDate() to it.toLocalTime() }
            name.startsWith("j") -> now.toLocalDate().plusDays(count) to null
            name.startsWith("s") -> now.toLocalDate().plusWeeks(count) to null
            else -> null
        }
    }

    private fun readClause(
        clause: String, source: ItemSource, kitchen: KitchenState, forms: MutableList<EntryForm>, notes: MutableList<String>,
    ) {
        if (DEPARTURE_HEAD.containsMatchIn(clause)) {
            forms += departure(normalizeHours(clause), source)
            return
        }
        kitchenTarget(clause, kitchen)?.let {
            forms += kitchenForm(it, clause, source)
            return
        }
        // « appeler Paul » et « appelle Paul » demandent la même chose que « il faut appeler Paul ».
        val order = ORDER_ACTION.find(clause)
        val request = when {
            order != null -> "il faut " + clause.drop(order.value.length)
            VERB_FIRST.containsMatchIn(clause) || IMPERATIVE.containsMatchIn(clause) -> "il faut $clause"
            else -> clause
        }
        val found = ideas.extract(request)
        forms += found.ideas.map { form(it, source) }
        if (found.ideas.isEmpty()) {
            if (APPOINTMENT.containsMatchIn(clause) && !PAST.containsMatchIn(clause)) forms += appointment(clause, source)
            else notes += clause.trimEnd('.', ';').capitalized()
        } else notes += found.others
    }

    private fun form(idea: Idea, source: ItemSource): EntryForm {
        idea.kitchen?.let { return kitchenForm(it, idea.title, source) }
        val at = idea.dueAt?.let { Instant.ofEpochMilli(it).atZone(clock.zone) }
        val base = EntryForm(
            kind = when {
                idea.kind == ItemKind.NOTE -> EntryKind.NOTE
                !idea.asked && idea.dueHasTime -> EntryKind.EVENT
                else -> EntryKind.ACTION
            },
            title = idea.title,
            // La phrase d'origine n'apporte rien si le titre l'a gardée en entier.
            details = if (idea.title.endsWith("…")) idea.details else "",
            importance = if (idea.important) Importance.HIGH else Importance.NORMAL,
            date = at?.toLocalDate() ?: dateIn(idea.title).takeIf { THIS_DAY.containsMatchIn(idea.title) }, time = at?.toLocalTime()?.takeIf { idea.dueHasTime }, source = source,
        )
        // La date est rangée à part : elle quitte le titre, sauf celui d'une note.
        val draft = if (at == null || base.kind == EntryKind.NOTE) null else parse(idea.title)
        if (draft == null) return base
        val place = draft.location
        return if (base.kind == EntryKind.EVENT) {
            base.copy(title = draft.title.capitalized(), durationMin = draft.durationMin, location = place.orEmpty())
        } else base.copy(title = (draft.title.replace(DANGLING, "") + place?.let { " chez $it" }.orEmpty()).capitalized())
    }

    private fun kitchenForm(target: KitchenTarget, text: String, source: ItemSource) = EntryForm(
        kind = EntryKind.of(target), title = text.lines().first(), details = text.lines().drop(1).joinToString("\n").trim(),
        date = if (target == KitchenTarget.MEAL) dateIn(text) else null, source = source,
    )

    private fun departure(text: String, source: ItemSource): EntryForm {
        val context = departures.detectContext(text)
        val base = EntryForm(EntryKind.DEPARTURE, source = source).withContext(context)
        val parsed = runCatching { departures.parse(text) }.getOrNull()
        if (parsed is ParsedDeparture.Ready) {
            val at = Instant.ofEpochMilli(parsed.plan.departureTimeMillis).atZone(clock.zone)
            return base.copy(title = parsed.plan.label, date = at.toLocalDate(), time = at.toLocalTime())
        }
        return base.copy(title = titleWithoutDate(text), date = dateIn(text))
    }

    private fun appointment(text: String, source: ItemSource) = EntryForm(
        EntryKind.EVENT, titleWithoutDate(text), date = dateIn(text), location = parse(text)?.location.orEmpty(), source = source,
    )

    private fun complete(form: EntryForm, answer: String): EntryForm? {
        if (answer.split(WORD_BREAK).size > MAX_ANSWER_WORDS) return null
        val text = answer.lowercase().replace(BARE_HOUR) { it.groupValues[1] + "h" }
        val time = timeIn(text)
        val said = dateIn(text)
        if (time == null && said == null) return null
        val now = ZonedDateTime.now(clock)
        val at = time ?: form.time
        val passed = at != null && !now.toLocalDate().atTime(at).isAfter(now.toLocalDateTime())
        val date = said ?: form.date ?: at?.let { now.toLocalDate().plusDays(if (passed) 1 else 0) }
        return form.copy(date = date, time = at)
    }

    /** « tu peux ajouter du café ? » est une demande, pas une question. */
    private fun polite(sentence: String): String {
        val head = POLITE.find(sentence) ?: return sentence
        return sentence.drop(head.value.length).trimEnd(' ', '?', '.', '!')
    }

    private fun question(sentence: String): Question? {
        val text = unaccented(sentence).lowercase().replace('’', '\'')
        val asks = sentence.trimEnd().endsWith("?") || ASKS.containsMatchIn(text)
        if (!asks) return null
        return when {
            // « et si on partait à vélo ? » est une idée.
            IDEA.containsMatchIn(text) -> null
            ABOUT_MEALS.containsMatchIn(text) -> Question.Meals
            ABOUT_SHOPPING.containsMatchIn(text) -> Question.Shopping
            ABOUT_AGENDA.containsMatchIn(text) -> range(text).let { (from, to) -> Question.Agenda(from, to) }
            else -> Question.Unknown
        }
    }

    private fun range(text: String): Pair<LocalDate, LocalDate> {
        val today = LocalDate.now(clock)
        return when {
            "semaine prochaine" in text -> today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
            "semaine" in text -> today to today.plusDays(6)
            "week-end" in text || "weekend" in text ->
                if (today.dayOfWeek == DayOfWeek.SUNDAY) today to today
                else today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)).let { it to it.plusDays(1) }
            else -> (dateIn(text) ?: today).let { it to it }
        }
    }

    /** Une heure impossible (« 25h ») ou une phrase sans date donnent null. */
    private fun parse(text: String) = runCatching { parser.parse(normalizeHours(text)) }.getOrNull()

    /** Le parseur suppose aujourd'hui : seule une date dite compte. Il exige aussi un titre. */
    private fun dateIn(text: String): LocalDate? =
        if (DATE.containsMatchIn(text)) parse("x $text")?.let { OffsetDateTime.parse(it.startIso).toLocalDate() }
        else if (THIS_DAY.containsMatchIn(text)) LocalDate.now(clock) else null

    private fun timeIn(text: String): LocalTime? =
        if (TIME.containsMatchIn(normalizeHours(text))) {
            parse("x $text")?.takeIf { it.confidence == Confidence.FULL }
                ?.let { OffsetDateTime.parse(it.startIso).toLocalTime() }
        } else null

    private fun titleWithoutDate(text: String) =
        (parse(text)?.title ?: text).trim().trimEnd('.', '!').capitalized()

    /** « il faut acheter du pain et appeler Paul » : deux demandes, si la phrase en est déjà une. */
    private fun splitVerbs(sentence: String): List<String> =
        (if (MUST_THAT.containsMatchIn(sentence)) sentence.split(NEXT_QUE) else listOf(sentence)).mapIndexed { i, part -> if (i == 0) part else "il faut $part" }.flatMap { part ->
            if (REQUEST.containsMatchIn(part)) part.split(NEXT_VERB).filter { it.isNotBlank() } else listOf(part)
        }
}

private val I = RegexOption.IGNORE_CASE
private const val MAX_ANSWER_WORDS = 7

private const val NOT_VERBS =
    "hier|premier|dernier|d[îi]ner|déjeuner|dejeuner|souper|goûter|cher|fer|hiver|courrier|papier|cahier|fichier|janvier|février|fevrier|soir|noir|loisir|plaisir|souvenir|atelier|quartier|chantier|panier|dossier|escalier|calendrier|beurrer"
private const val VERB = "(?!(?:$NOT_VERBS)(?!\\p{L}))(?:(?:me|te|se|le|la|les|lui|leur) |[slmt]['’])?" +
    "(?:\\p{L}{2,}(?:er|ir)|prendre|faire|mettre|écrire|rendre|vendre|répondre|lire|inscrire|relire|refaire|attendre)(?!\\p{L})"

private val WORD_BREAK = Regex("\\s+")
private val SENTENCES = Regex("(?<=[.!?;…])\\s+|\\n+")
private val VERB_FIRST = Regex("^$VERB\\s", I)
private val REQUEST = Regex("^(?:$VERB\\s|(?:il )?(?:faut|faudra|faudrait)(?!\\p{L})|(?:je|on) (?:dois|doit)(?!\\p{L})|pense[rz]? à|n['’]oublie|ne pas oublier|rappelle)", I)
private val NEXT_VERB = Regex("(?:\\s*,\\s*(?:et puis |et |puis )?|\\s+(?:et puis|et|puis)\\s+)(?=(?:d['’]|de |à )?$VERB\\s)", I)

/** « il faut que je dorme et que je lise » : la seconde demande n'a pas répété « il faut ». */
private val NEXT_QUE = Regex("\\s+et (?=que (?:je|nous) |qu['’]on |que j['’])", I)
private val MUST_THAT = Regex("(?<!\\p{L})(?:faut|faudra|faudrait) qu", I)

private const val CREATE = "(?:ajoute|crée|cré|mets|mettre|fais|faire|prévois|planifie|note|enregistre)[rz]?(?:[- ]moi)?"
private const val AFTER = "(?:\\s*:|\\s+pour|\\s+que|\\s+de(?!\\p{L})|\\s+d['’])?\\s*"
private val NOTE_HEAD = Regex("^(?:$CREATE (?:une |la |cette )?note(?!\\p{L})(?:\\s*:|\\s+que(?!\\p{L}))?|(?:prends )?note[rz]?(?: que(?!\\p{L})|\\s*:)|idée\\s*:)\\s*", I)
private val ORDER_ACTION = Regex("^$CREATE (?:une |un )?(?:nouvelle |nouveau )?(?:action|tâche|rappel)(?!\\p{L})$AFTER", I)
private val ORDER_EVENT = Regex("^$CREATE (?:un |le )?(?:rendez-vous|rdv)(?!\\p{L})(?:\\s*:)?\\s*", I)
private val ORDER_SHOPPING = Regex("^$CREATE (?:des |les |aux |sur les |dans les |à mes )?courses(?!\\p{L})\\s*[:,]?\\s*", I)
private val IMPERATIVE = Regex(
    "^(?:appelle|rappelle(?![- ]moi)|prends|réserve|achète|envoie|paie|paye|écris|réponds|demande|vérifie|passe|fais|sors|range|lave|" +
        "récupère|cherche|commande|finis|termine|prépare|contacte|relance|imprime|inscris|répare|nettoie)\\s", I,
)
private val DELAY = Regex("(?<!\\p{L})dans (\\d{1,3}|une?) ?(minutes?|mins?|heures?|h|jours?|semaines?)(?![\\p{L}\\d])", I)
private val THIS_DAY = Regex("(?<!\\p{L})(?:ce soir|ce matin|ce midi|cet après-midi|tout à l['’]heure)(?!\\p{L})", I)
/** Ce qui introduisait la date retirée du titre. */
private val DANGLING = Regex("\\s+(?:avant|pour|d['’]ici|vers|dès|au plus tard)$", I)
private val DEPARTURE_HEAD = Regex("^(?:départ|depart|partir|je pars)(?!\\p{L})", I)
private val APPOINTMENT = Regex(
    "(?<!\\p{L})(?:rdv|rendez-vous|réunion|visio|entretien|consultation|dentiste|médecin|(?:déjeuner|dîner|diner) avec)(?!\\p{L})", I,
)
private val PAST = Regex("(?<!\\p{L})(?:hier|derni(?:er|ère)|était|c'était)(?!\\p{L})", I)

private val POLITE = Regex("^(?:est-ce que )?(?:tu peux|tu pourrais|peux[- ]tu|pourrais[- ]tu|je veux|je voudrais|j['’]aimerais que tu)(?: me)? (?=$VERB(?!\\p{L}))", I)
private val CANCEL = Regex("^(?:non(?: merci)?|annule[rz]?|laisse(?: tomber)?|oublie|rien|tant pis)[.! ]*$", I)
private val SMALL_TALK = Regex(
    "(?:bonjour|bonsoir|salut|coucou|hello|merci(?: beaucoup| cairn)?|ok|d['’]accord|oui|non|super|parfait|top|euh|ça va|cairn)(?: cairn)?[ .!?,…]*", I,
)

private const val DAYS = "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche"
private const val MONTHS = "janvier|février|fevrier|mars|avril|mai|juin|juillet|août|aout|septembre|octobre|novembre|décembre|decembre"
private val DATE = Regex("(?<!\\p{L})(?:aujourd['’]hui|demain|$DAYS)(?!\\p{L})|\\d{1,2}/\\d{1,2}|\\d{1,2}\\s+(?:$MONTHS)(?!\\p{L})", I)
private val TIME = Regex("\\d{1,2}h|\\d{1,2}:\\d{2}|(?<!\\p{L})(?:midi|minuit)(?!\\p{L})", I)
/** « 14 » répond à « À quelle heure ? ». */
private val BARE_HOUR = Regex("^(?:à |vers )?(\\d{1,2})$")

// Comparés à un texte en minuscules et sans accents.
private val ASKS = Regex("^(?:et )?(?:qu'est-ce|est-ce|qu'ai-je|ai-je|quoi|quel|c'est quoi|j'ai quoi|on (?:a|mange) quoi|montre|affiche|dis[- ]moi (?:ce|quel)|(?:mon|le) programme|mon agenda)(?!\\p{L})")
private val IDEA = Regex("^(?:et si|pourquoi (?:ne )?pas|on pourrait|ca serait|ce serait)")
private val ABOUT_MEALS = Regex("(?<!\\p{L})(?:mange|manger|repas|menu)(?!\\p{L})")
private val ABOUT_SHOPPING = Regex("(?<!\\p{L})(?:courses|acheter)(?!\\p{L})")
private val ABOUT_AGENDA = Regex(
    "(?<!\\p{L})(?:libre|dispo|disponible|prevue?s?|programme|agenda|planning|rendez-vous|rdv|a faire|j'ai quoi|on a quoi|ai-je|qu'est-ce (?:que j'ai|qu'on a|qu'il y a)|quoi (?:demain|aujourd'hui))(?!\\p{L})",
)
