package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.departure.ParseDeparture
import dev.cairn.agent.domains.home.Device
import dev.cairn.agent.domains.home.HomeRequest
import dev.cairn.agent.domains.home.readHome
import dev.cairn.agent.domains.home.readHomeQuestion
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.Importance
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.KitchenTarget
import dev.cairn.agent.domains.kitchen.SHOPPING_HEAD
import dev.cairn.agent.domains.kitchen.kitchenTarget
import dev.cairn.agent.domains.kitchen.runsOut
import dev.cairn.agent.domains.kitchen.unaccented
import dev.cairn.agent.domains.modules.ModuleReader
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Ce que la personne demande à savoir, sans rien créer. */
internal sealed interface Question {
    data class Agenda(val from: LocalDate, val to: LocalDate) : Question
    data object Meals : Question
    data object Shopping : Question
    /** Une app du catalogue a déjà la réponse. */
    data class Answer(val text: String) : Question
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
    /** Ordres et questions pour la maison. Ils se défont aussi vite, donc rien à valider. */
    val home: List<HomeRequest> = emptyList(),
    /** Un ordre pour la maison était donné pour plus tard : c'est devenu une action. */
    val homeLater: Boolean = false,
)

/** Il manque le jour ou l'heure pour l'enregistrer. */
internal val EntryForm.incomplete
    get() = (kind == EntryKind.EVENT || kind == EntryKind.DEPARTURE) && (date == null || time == null)

/**
 * Déduit les actions d'un message, par règles et sans LLM. Les mots connus sont dans [Vocabulary],
 * les dates et les heures dans [readTiming]. Ce qui n'est pas reconnu devient une note.
 */
internal class Understand(
    private val clock: Clock = Clock.systemDefaultZone(),
    private val parser: ParseFrenchEvent = ParseFrenchEvent(clock),
    private val departures: ParseDeparture = ParseDeparture(parser, clock),
) {
    private val now get() = LocalDateTime.now(clock)

    /**
     * [awaiting] : proposition à laquelle il manque une date ou une heure, que ce message peut donner.
     * [modules] : les apps du catalogue activées ; sans elles, rien ne change.
     */
    fun understand(message: String, source: ItemSource, kitchen: KitchenState, awaiting: EntryForm? = null, devices: List<Device> = emptyList(), modules: ModuleReader = ModuleReader.NONE): Understood {
        val text = message.trim().replace('’', '\'').replace('\u00a0', ' ')
        if (awaiting != null) {
            if (Vocabulary.CANCEL.containsMatchIn(text)) return Understood(cancels = true)
            complete(awaiting, text)?.let { return Understood(listOf(it), completes = true) }
        }
        modules.readWhole(text)?.let { cards -> return Understood(cards.map { EntryForm.of(it, source) }) }
        wholeKitchen(text, kitchen)?.let { return Understood(listOf(kitchenForm(it, text, null, source))) }

        val result = Reading(source, kitchen, modules)
        for (raw in text.split(SENTENCES)) {
            if (raw.isBlank() || Vocabulary.SMALL_TALK.matches(raw.trim())) continue
            var sentence = tidy(raw)
            if (sentence.isEmpty() || Vocabulary.SMALL_TALK.matches(sentence)) continue
            val asked = readHomeQuestion(sentence, devices)
            if (asked != null) { result.home += asked; continue }
            val orders = readHome(sentence, devices, now)
            result.home += orders.requests
            orders.later?.let { result.forms += action(it, source); result.homeLater = true }
            sentence = orders.rest
            if (sentence.isBlank()) continue
            val question = question(sentence, modules)
            if (question != null) result.questions += question else split(sentence, modules).forEach { read(it, result) }
        }
        // Une seule note par message : le reste n'a pas à se multiplier dans les listes.
        if (result.notes.isNotEmpty()) result.forms += EntryForm().withText(result.notes.joinToString("\n"), source)
        return Understood(result.forms, result.questions.distinct(), home = result.home, homeLater = result.homeLater)
    }

    private class Reading(val source: ItemSource, val kitchen: KitchenState, val modules: ModuleReader) {
        val forms = mutableListOf<EntryForm>()
        val questions = mutableListOf<Question>()
        val notes = mutableListOf<String>()
        val home = mutableListOf<HomeRequest>()
        var homeLater = false
    }

    /** Une liste ou une recette sur plusieurs lignes reste d'un seul tenant. */
    private fun wholeKitchen(text: String, kitchen: KitchenState): KitchenTarget? {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.size < 2) return null
        if (SHOPPING_HEAD.containsMatchIn(text)) return KitchenTarget.LIST
        val items = lines.drop(1).all { kitchenTarget(it, kitchen) == KitchenTarget.LIST }
        return if (items) kitchenTarget(lines.first(), kitchen)?.takeIf { it != KitchenTarget.PANTRY } else null
    }

    /** Retire les hésitations et les formules de politesse. « tu peux ajouter du café ? » est une demande, pas une question. */
    private fun tidy(sentence: String): String {
        val plain = Vocabulary.HESITATION.replace(sentence.trim(), "").replace(Vocabulary.PLEASE, " ").replace(SPACES, " ").trim(' ', ',')
        val start = Vocabulary.FILLER.replace(plain, "")
        // « et si on partait » : ce « et » ouvre une idée.
        val text = if (Vocabulary.IDEA.containsMatchIn(plain)) plain else start.replace(Vocabulary.OPINION, "")
        val polite = Vocabulary.POLITE.find(text) ?: return text
        return text.drop(polite.value.length).trimEnd(' ', '?', '.', '!')
    }

    // Découpage

    /** Une dictée n'a souvent aucune ponctuation : chaque obligation ouvre une nouvelle demande. */
    private fun split(sentence: String, modules: ModuleReader): List<String> {
        if (Vocabulary.IDEA.containsMatchIn(sentence)) return listOf(sentence)
        val cuts = mutableListOf(0)
        var end = 0
        for (cue in Vocabulary.CUE.findAll(sentence)) {
            val lead = Vocabulary.FILLER.replace(sentence.substring(maxOf(cuts.last(), end), cue.range.first).trim(' ', ',') + " ", "").trim()
            val attached = lead.isEmpty() || INTRODUCES.containsMatchIn(lead) || Vocabulary.CONDITION.containsMatchIn(lead) || Vocabulary.ORDER_NOTE.find(lead)?.value?.length == lead.length ||
                readTiming(lead, now).rest.isEmpty()
            // « des maths à faire pour lundi » : une app qui comprend toute la phrase la garde entière.
            val inside = cue.value.trim().startsWith("à faire", true) && modules.read(sentence) != null
            if (!attached && !inside) cuts += cue.range.first
            end = cue.range.last + 1
        }
        return (cuts + sentence.length).zipWithNext { from, to -> sentence.substring(from, to).trim(' ', ',') }
            .map { it.replace(LINKS_END, "") }.flatMap { splitVerbs(it, modules) }.filter { it.isNotBlank() }
    }

    /** « il faut acheter du pain et appeler Paul » : deux demandes, si la phrase en est déjà une. */
    private fun splitVerbs(part: String, modules: ModuleReader): List<String> {
        if (Vocabulary.ORDER_NOTE.containsMatchIn(part)) return listOf(part)
        val start = readTiming(part, now).rest
        val asks = Vocabulary.STARTS_WITH_CUE.containsMatchIn(start) || Vocabulary.STARTS_WITH_VERB.containsMatchIn(start) || ORDERS.containsMatchIn(start)
        // « … et de rendre les livres » : ce « de » venait de « rappelle-moi ».
        val pieces = (if (asks) part.split(NEXT_VERB) else part.split(NEXT_REQUEST)).mapIndexed { i, piece -> if (i == 0) piece else piece.replace(LINKED, "") }
        return joinDates(pieces).flatMap { it.split(NEXT_APPOINTMENT) }
            // « à 8h et 20h » : une app qui comprend toute la demande la garde entière.
            .flatMap { if (modules.read(it) != null) listOf(it) else splitMoments(it) }
            .flatMap { piece -> if (MUST_THAT.containsMatchIn(piece)) piece.split(NEXT_QUE).mapIndexed { i, p -> if (i == 0) p else "il faut $p" } else listOf(piece) }
    }

    /** « Demain, appeler Paul » : une date seule va avec la suite. */
    private fun joinDates(pieces: List<String>): List<String> = pieces.fold(emptyList()) { done, piece ->
        val before = done.lastOrNull()
        if (before != null && readTiming(before, now).let { !it.isEmpty && it.rest.isEmpty() }) done.dropLast(1) + "$before $piece" else done + piece
    }

    /** « dentiste lundi à 10h et coiffeur mardi à 11h » : deux moments, deux rendez-vous. */
    private fun splitMoments(piece: String): List<String> {
        val link = NEXT_ANY.findAll(piece).firstOrNull { link ->
            val left = readTiming(piece.take(link.range.first), now)
            val right = readTiming(piece.drop(link.range.last + 1), now)
            val core = right.rest.replace(Vocabulary.HAVE, "")
            (!left.isEmpty || core != right.rest) && !right.isEmpty && left.rest.isNotEmpty() && core.isNotEmpty() &&
                (Vocabulary.OCCASION.containsMatchIn(core) || Vocabulary.MEETS.containsMatchIn(core) || kitchenTarget(core) == KitchenTarget.MEAL)
        } ?: return listOf(piece)
        return listOf(piece.take(link.range.first)) + splitMoments(piece.drop(link.range.last + 1))
    }

    // Lecture d'une demande

    private fun read(said: String, out: Reading) {
        var clause = said.trim(' ', ',', ';').trimEnd('.', '!').trim()
        if (Vocabulary.CONDITION.containsMatchIn(clause)) {
            val cue = Vocabulary.CUE.findAll(clause).firstOrNull { it.range.first > 0 }
            val condition = cue?.let { clause.take(it.range.first).trim(' ', ',') }.orEmpty()
            // « avant demain il faut… » n'est qu'une date.
            if (cue != null && readTiming(condition, now).rest.isNotEmpty()) {
                val before = out.forms.size
                read(clause.drop(cue.range.first), out)
                val last = out.forms.lastOrNull()
                if (out.forms.size > before && last?.kind == EntryKind.ACTION) out.forms[out.forms.lastIndex] = last.copy(details = condition.capitalized())
                return
            }
        }
        if (Vocabulary.EMPTY_ORDER.matches(clause)) { out.questions += Question.What; return }

        // Un ordre qui nomme l'app l'emporte sur tout le reste.
        val agenda = Vocabulary.ORDER_AGENDA.find(clause)?.let { clause.drop(it.value.length) }
            ?: Vocabulary.ORDER_AGENDA_END.find(clause)?.let { it.groupValues[1] }
        if (agenda != null) {
            if (agenda.isBlank()) out.questions += Question.What else out.forms += event(agenda, out.source)
            return
        }
        Vocabulary.ORDER_NOTE.find(clause)?.let {
            val note = clause.drop(it.value.length).trim()
            if (note.isEmpty()) out.questions += Question.What else out.notes += note.capitalized()
            return
        }
        Vocabulary.ORDER_ACTION.find(clause)?.let {
            out.forms += action(clause.drop(it.value.length), out.source)
            return
        }
        out.modules.read(clause)?.let { out.forms += EntryForm.of(it, out.source); return }
        clause = clause.replace(Vocabulary.ORDER_EVENT, "").replace(Vocabulary.ORDER_DEPARTURE, "")
            .replace(Vocabulary.ORDER_SHOPPING, "Courses : ")
        if (Vocabulary.ORDER_SHOPPING_END.containsMatchIn(clause)) {
            clause = "Courses : " + clause.replace(Vocabulary.ORDER_SHOPPING_END, "").replace(CREATE_HEAD, "")
        }

        val timing = readTiming(clause, now)
        if (Vocabulary.IDEA.containsMatchIn(clause)) { out.notes += clause.capitalized(); return }
        Vocabulary.ORDER_MEAL.find(timing.rest)?.let {
            out.forms += kitchenForm(KitchenTarget.MEAL, "Repas : " + it.groupValues[1], timing.date, out.source)
            return
        }

        if (!timing.isEmpty && Vocabulary.ORDER_BLOCK.containsMatchIn(timing.rest)) {
            out.forms += event(clause.replace(BLOCK, ""), out.source).let { it.copy(title = it.title.replace(FOR, "").capitalized()) }
            return
        }

        val core = Vocabulary.FILLER.replace(timing.rest, "").replace(URGENCY, "")
        val occasion = core.replace(Vocabulary.HAVE, "")
        val meets = Vocabulary.APPOINTMENT.containsMatchIn(occasion) || (!timing.isEmpty && Vocabulary.OCCASION.containsMatchIn(occasion))
        val asked = Vocabulary.STARTS_WITH_CUE.containsMatchIn(core)
        if (!asked && meets && timing.time != null && !Vocabulary.PAST.containsMatchIn(clause) && !Vocabulary.FACT.containsMatchIn(clause)) {
            out.forms += event(clause, out.source)
            return
        }

        val bare = afterCue(core)
        val leaves = Vocabulary.DEPARTURE.containsMatchIn(bare) || (!timing.isEmpty && Vocabulary.WE_LEAVE.containsMatchIn(bare))
        if (leaves && !Vocabulary.PAST.containsMatchIn(clause)) { out.forms += departure(bare, timing, out.source); return }

        val refuses = Vocabulary.REFUSAL.containsMatchIn(clause)
        val target = kitchenTarget(clause, out.kitchen)?.let { it to clause } ?: kitchenTarget(core, out.kitchen)?.let { it to core }
        // Coursy ne répète rien : « acheter du pain tous les samedis » reste une action.
        if (target != null && timing.repeat != null && !refuses && !Vocabulary.PAST.containsMatchIn(clause)) { out.forms += action(clause, out.source); return }
        if (target != null && !(refuses && BUYS.containsMatchIn(clause)) && (asked || runsOut(clause) || !Vocabulary.PAST.containsMatchIn(clause))) {
            out.forms += kitchenForm(target.first, target.second, timing.date, out.source)
            return
        }
        when {
            refuses -> out.notes += clause.capitalized()
            asked -> out.forms += action(clause, out.source)
            Vocabulary.PAST.containsMatchIn(clause) || Vocabulary.FACT.containsMatchIn(clause) -> out.notes += clause.capitalized()
            meets -> out.forms += event(clause, out.source)
            Vocabulary.STARTS_WITH_VERB.containsMatchIn(core) -> out.forms += action(clause, out.source)
            // « tous les 6 mois contrôle dentaire », mais pas « je bois un café tous les matins »
            timing.repeat != null && timing.time == null && !SUBJECT.containsMatchIn(core) -> out.forms += action(clause, out.source)
            // « les poubelles jaunes c'est jeudi »
            timing.daySaid && timing.time == null && IT_IS.containsMatchIn(timing.rest) -> out.forms += action(clause, out.source).let { it.copy(title = it.title.replace(IT_IS, "")) }
            // Une heure précise, ou une rencontre un jour donné.
            timing.time != null || (timing.date != null && Vocabulary.MEETS.containsMatchIn(core)) -> out.forms += event(clause, out.source)
            else -> out.notes += clause.capitalized()
        }
    }

    /** « il faut que je pense à appeler Paul » devient « appeler Paul ». */
    private fun afterCue(core: String): String {
        var text = core
        var subjunctive = false
        while (true) {
            val cue = Vocabulary.STARTS_WITH_CUE.find(text) ?: break
            val rest = text.drop(cue.value.length).trim(' ', ',', ':')
            if (rest.isEmpty()) break
            subjunctive = Vocabulary.SUBJUNCTIVE_CUE.containsMatchIn(cue.value)
            text = Vocabulary.AFTER_CUE.replace(rest, "")
        }
        // « il faut que Paul vienne » n'a de sens qu'en entier.
        return if (text !== core && THAT.containsMatchIn(text)) core else if (subjunctive) Vocabulary.infinitive(text) else text
    }

    private fun action(text: String, source: ItemSource): EntryForm {
        val timing = readTiming(text, now)
        val title = afterCue(Vocabulary.FILLER.replace(timing.rest, "")).replace(URGENCY, "").trim(' ', ',', ':')
        return EntryForm(
            EntryKind.ACTION, title.ifEmpty { text }.capitalized(), timing.part.takeIf { timing.time == null }.orEmpty().capitalized(),
            if (Vocabulary.IMPORTANT.containsMatchIn(text)) Importance.HIGH else Importance.NORMAL, timing.date, timing.time, source = source, repeat = timing.repeat,
        )
    }

    private fun event(text: String, source: ItemSource): EntryForm {
        val timing = readTiming(text, now)
        val core = Vocabulary.FILLER.replace(timing.rest, "")
        val base = EntryForm(
            EntryKind.EVENT, (if (DONE.containsMatchIn(core)) core else core.replace(Vocabulary.HAVE, "")).ifEmpty { "Rendez-vous" }.capitalized(),
            timing.part.takeIf { timing.time == null }.orEmpty().capitalized(),
            date = timing.date, time = timing.time,
            // Le lieu reste dans le titre : « Dîner chez Paul » se lit d'un coup d'œil.
            location = runCatching { parser.parse("demain $core") }.getOrNull()?.location.orEmpty(), source = source, repeat = timing.repeat,
        )
        return timing.durationMin?.let { base.copy(durationMin = it) } ?: base
    }

    private fun departure(text: String, timing: Timing, source: ItemSource) =
        EntryForm(EntryKind.DEPARTURE, text.capitalized(), date = timing.date, time = timing.time, source = source)
            .withContext(departures.detectContext(text))
            .let { if (timing.repeat == null) it else it.copy(details = "Une seule fois : un départ ne se répète pas encore.") }

    private fun kitchenForm(target: KitchenTarget, text: String, date: LocalDate?, source: ItemSource) = EntryForm(
        kind = EntryKind.of(target), title = text.lines().first(), details = text.lines().drop(1).joinToString("\n").trim(),
        date = if (target == KitchenTarget.MEAL) date ?: readTiming(text.lines().first(), now).date else null, source = source,
    )

    // Réponse à « À quelle heure ? »

    private fun complete(form: EntryForm, answer: String): EntryForm? {
        val said = readTiming(answer.replace(BARE_HOUR) { it.groupValues[1] + "h" }, now)
        // « il faut appeler Paul demain » est une autre demande.
        if (said.isEmpty || said.rest.split(SPACES).count { it.isNotEmpty() } > MAX_EXTRA_WORDS) return null
        val evening = form.details.lowercase()
        val time = said.time?.let { if ((evening == "soir" && it.hour in 5..11) || (evening == "après-midi" && it.hour in 1..7)) it.plusHours(12) else it }
        return form.copy(date = said.date.takeIf { said.daySaid } ?: form.date ?: said.date, time = time ?: form.time)
    }

    // Questions

    private fun question(sentence: String, modules: ModuleReader): Question? {
        val text = unaccented(sentence).lowercase()
        val asks = sentence.trimEnd().endsWith("?") || Vocabulary.ASKS.containsMatchIn(text)
        // « et si on partait à vélo ? » est une idée, « quand je rentre il faut appeler Paul » une demande.
        if (!asks || Vocabulary.IDEA.containsMatchIn(sentence)) return null
        if (!sentence.trimEnd().endsWith("?") && WHEN_CLAUSE.containsMatchIn(text) && Vocabulary.CUE.containsMatchIn(sentence)) return null
        modules.answer(sentence)?.let { return Question.Answer(it) }
        return when {
            Vocabulary.UNANSWERABLE.containsMatchIn(text) -> Question.Unknown
            Vocabulary.ABOUT_MEALS.containsMatchIn(text) -> Question.Meals
            Vocabulary.ABOUT_SHOPPING.containsMatchIn(text) -> Question.Shopping
            Vocabulary.ABOUT_AGENDA.containsMatchIn(text) -> range(sentence.lowercase()).let { (from, to) -> Question.Agenda(from, to) }
            else -> Question.Unknown
        }
    }

    private fun range(text: String): Pair<LocalDate, LocalDate> {
        val today = LocalDate.now(clock)
        return when {
            "semaine prochaine" in text -> today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
            "semaine" in text -> today to today.plusDays(6)
            "mois" in text -> today to today.with(TemporalAdjusters.lastDayOfMonth())
            WEEKEND.containsMatchIn(text) ->
                if (today.dayOfWeek == DayOfWeek.SUNDAY) today to today
                else today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)).let { it to it.plusDays(1) }
            else -> wholeMonth(text, today) ?: (readTiming(text.trimEnd(' ', '?'), now).date ?: today).let { it to it }
        }
    }
}

private val I = RegexOption.IGNORE_CASE
private const val MAX_EXTRA_WORDS = 2

private val SPACES = Regex("\\s+")
private val SENTENCES = Regex("(?<=[.!?;…])\\s+|\\n+")
private val LINKS_END = Regex("[\\s,]+(?:et puis|et aussi|et|puis|mais|donc|ensuite|sinon|car|alors|après|après ça)$", I)
/** « je pense qu'il faut… » : ce début ne dit rien de plus. */
private val INTRODUCES = Regex("(?:^| )(?:que?|qu'il|qu'elle|si|quand|ce|parce|dont|où)$", I)
private const val NEXT = "(?:\\s*,\\s*(?:et puis |et |puis |ensuite )?|\\s+(?:et puis|et ensuite|et aussi|et|puis|ensuite)\\s+)"
private val NEXT_VERB = Regex("$NEXT(?=(?:d'|de |à )?(?:${Vocabulary.INFINITIVE}|${Vocabulary.IMPERATIVE}|${Vocabulary.CREATE}(?!\\p{L})))", I)
/** Après autre chose qu'une demande, seul un ordre net ouvre une nouvelle demande. */
private val NEXT_REQUEST = Regex("$NEXT(?=(?:appelle|envoie|achète|réserve|ajoute|note|crée|mets|programme|planifie|rappeler|appeler|acheter|envoyer|réserver|payer)(?!\\p{L}))", I)
private val NEXT_APPOINTMENT = Regex("$NEXT(?=(?:un |une |le |la )?(?:rdv|rendez-vous|réunion)(?!\\p{L}))", I)
private val SUBJECT = Regex("^(?:je|tu|il|elle|on|nous|vous|ils|elles|ça|ce|cela|y|le|la|les|mon|ma|mes|son|sa|ses|notre|nos|leurs?)(?!\\p{L})|^(?:j|c|l)'", I)
private val IT_IS = Regex("(?<=\\p{L}{3}),? c'est(?: pour)?$", I)
private val LINKED = Regex("^(?:d'|de |à )(?=${Vocabulary.INFINITIVE})", I)
private val NEXT_ANY = Regex(NEXT, I)
private val DONE = Regex("^(?:j'ai|on a|nous avons) (?!(?:kiné|ciné)(?!\\p{L}))\\p{L}+(?:é|is)(?!\\p{L})", I)
private val BLOCK = Regex("^(?:bloque|cale|réserve)[rz]?(?:[- ]moi)?(?: (?:du temps|un créneau))? ", I)
private val FOR = Regex("^pour (?:la |le |les |l')?", I)
private val ORDERS = Regex("^${Vocabulary.CREATE}(?!\\p{L})", I)
private val CREATE_HEAD = Regex("^${Vocabulary.CREATE}(?!\\p{L}) ?", I)
private val BUYS = Regex("(?<!\\p{L})(?:faut|faudra|dois|doit|achet|prendre)", I)

/** « il faut que je dorme et que je lise » : la seconde demande n'a pas répété « il faut ». */
private val NEXT_QUE = Regex("\\s+et (?=que (?:je|nous) |qu'on |que j')", I)
private val MUST_THAT = Regex("(?<!\\p{L})(?:faut|faudra|faudrait) qu", I)
private val THAT = Regex("^(?:que |qu')", I)
private val URGENCY = Regex("^(?:c'est )?(?:urgent|important|absolument|impérativement)(?!\\p{L})[ :,]*|[ ,]*(?:c'est |très )*(?:urgent|en urgence|en priorité|au plus vite|dès que possible|asap)$", I)

/** « 14 » répond à « À quelle heure ? ». */
private val BARE_HOUR = Regex("^(?:à |vers )?(\\d{1,2})$")
private val WHEN_CLAUSE = Regex("^(?:quand|comment|qui)(?!\\p{L})")
private val WEEKEND = Regex("week[- ]?end")
