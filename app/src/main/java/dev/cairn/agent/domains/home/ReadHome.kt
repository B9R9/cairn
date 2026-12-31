package dev.cairn.agent.domains.home

import dev.cairn.agent.domains.chat.NUMBER
import dev.cairn.agent.domains.chat.Vocabulary
import dev.cairn.agent.domains.chat.number
import dev.cairn.agent.domains.chat.readTiming
import dev.cairn.agent.domains.home.DeviceKind.HEATING
import dev.cairn.agent.domains.home.DeviceKind.LIGHT
import dev.cairn.agent.domains.home.DeviceKind.PLUG
import dev.cairn.agent.domains.home.DeviceKind.SHUTTER
import dev.cairn.agent.domains.kitchen.unaccented
import java.time.LocalDateTime

/** [later] : ordre donné pour plus tard, que la maison ne sait pas encore programmer. [rest] : la suite, qui ne la concerne pas. */
internal data class HomeReading(val requests: List<HomeRequest> = emptyList(), val later: String? = null, val rest: String = "")

/**
 * Lit les ordres au début d'une phrase : « éteins la lumière du salon et ferme les volets ».
 * Un ordre s'exécute sans validation, alors le moindre mot inconnu suffit à ne rien faire.
 * Une obligation (« il faut éteindre… ») reste une action à noter.
 */
internal fun readHome(sentence: String, devices: List<Device>, now: LocalDateTime): HomeReading {
    val requests = mutableListOf<HomeRequest>()
    var kinds = emptySet<DeviceKind>()
    var timed = false
    var end = 0
    for (clause in clauses(sentence, now)) {
        val text = sentence.substring(clause).replace(NOW, " ").trim(' ', ',', '.', '!', '?')
        val timing = readTiming(text, now)
        val untimed = timing.isEmpty && timing.repeat == null
        val (request, about) = readOrder(if (untimed) text else timing.rest, devices, kinds) ?: break
        requests += request
        kinds = about
        timed = timed || !untimed
        end = clause.last + 1
    }
    if (end == 0) return HomeReading(rest = sentence)
    val rest = sentence.substring(end).replace(LINK_START, "")
    // « éteins la lumière et ferme les volets à 22h » : l'heure vaut peut-être pour tout, donc rien ne part maintenant.
    return if (timed) HomeReading(later = sentence.take(end).trim(' ', ',', '.', '!', '?'), rest = rest) else HomeReading(requests, rest = rest)
}

/** « Les volets sont fermés ? », ou null si la question ne porte pas que sur la maison. */
internal fun readHomeQuestion(sentence: String, devices: List<Device>): HomeRequest? {
    val text = unaccented(sentence)
    if (!text.trimEnd().endsWith("?") && !Vocabulary.ASKS.containsMatchIn(text)) return null
    val target = readTarget(text.replace(QUESTION_WORDS, " "), devices)
    if (target.unknown.isNotEmpty() || (target.names.isEmpty() && target.kinds.isEmpty() && !(target.everything && STATE.containsMatchIn(text)))) return null
    val found = target.select(devices, setOf(LIGHT, PLUG)).ifEmpty { return null }
    val on = if (!WHICH.containsMatchIn(text)) null else if (IS_ON.containsMatchIn(text)) true else if (IS_OFF.containsMatchIn(text)) false else null
    return HomeRequest.Ask(found.ids(), on)
}

private enum class Verb(pattern: String, val kinds: Set<DeviceKind>) {
    ON("r?allume[rsz]?|r?allumez|active[rz]?", setOf(LIGHT, HEATING, PLUG)),
    OFF("etein(?:s|t|ts|ds|dre|gnez)|coupe[rz]?|desactive[rz]?", setOf(LIGHT, HEATING, PLUG)),
    OPEN("(?:r|re)?ouvr(?:e|es|ez|ir)", setOf(SHUTTER)),
    CLOSE("(?:re)?ferme[rsz]?", setOf(SHUTTER, LIGHT)),
    UP("(?:re)?monte[rsz]?|r?augmente[rsz]?", setOf(LIGHT, SHUTTER, HEATING)),
    DOWN("r?baisse[rsz]?|descend(?:s|re|ez)?|diminue[rsz]?|redui(?:s|t|re|sez)", setOf(LIGHT, SHUTTER, HEATING)),
    SET("met(?:s|tre|tez)?|regle[rsz]?|passe[rsz]?", setOf(LIGHT, SHUTTER, HEATING));

    val regex = Regex("^(?:$pattern)(?:[- ]moi)?$END_WORD")
}

/** Les morceaux de phrase qui commencent chacun par un verbe. */
private fun clauses(sentence: String, now: LocalDateTime): List<IntRange> {
    val cuts = mutableListOf(0)
    for (link in LINK.findAll(sentence)) {
        val next = sentence.substring(link.range.last + 1)
        val opens = Verb.entries.any { it.regex.containsMatchIn(unaccented(next)) } ||
            Vocabulary.STARTS_WITH_VERB.containsMatchIn(next) || Vocabulary.STARTS_WITH_CUE.containsMatchIn(next)
        // « demain, ferme les volets » : la date va avec la suite.
        if (opens && readTiming(sentence.substring(cuts.last(), link.range.first), now).rest.isNotBlank()) cuts += link.range.last + 1
    }
    return (cuts + sentence.length).zipWithNext { from, to -> from until to }
}

private enum class Unit { PERCENT, DEGREES }

/** [before] : ce dont parlait l'ordre précédent, pour « et allume celle du salon ». */
private fun readOrder(clause: String, devices: List<Device>, before: Set<DeviceKind>): Pair<HomeRequest, Set<DeviceKind>>? {
    val text = unaccented(clause).trim(' ', ',')
    val verb = Verb.entries.find { it.regex.containsMatchIn(text) } ?: return null
    var rest = text.replace(verb.regex, " ")
    if (NOT.containsMatchIn(rest)) return null

    var amount: Double? = null
    var unit: Unit? = null
    var relative = false
    fun take(regex: Regex, read: (MatchResult) -> kotlin.Unit) {
        if (amount == null) regex.find(rest)?.let { read(it); rest = rest.replaceRange(it.range, " ") }
    }
    take(AMOUNT) {
        amount = value(it.groupValues[2])?.plus(if (it.groupValues[3].isEmpty() && it.groupValues[5].isEmpty()) 0.0 else 0.5)
        unit = if (it.groupValues[4].startsWith("d") || it.groupValues[4].startsWith("°")) Unit.DEGREES else Unit.PERCENT
        relative = it.groupValues[1].startsWith("d")
    }
    take(HALF) { amount = 50.0; unit = Unit.PERCENT }
    take(FULL) { amount = 100.0; unit = Unit.PERCENT }
    take(BARE) { amount = value(it.groupValues[1]) }

    val (said, spared) = rest.split(EXCEPT, limit = 2).let { it[0] to it.getOrNull(1) }
    val target = readTarget(said, devices)
    val named = target.names.isNotEmpty()
    val kinds = when {
        named || target.kinds.isNotEmpty() -> target.kinds
        target.pronoun && before.isNotEmpty() -> before
        target.everything -> when (verb) { Verb.OFF -> setOf(LIGHT, PLUG); Verb.ON -> setOf(LIGHT); else -> return null }
        // « allume le salon », « mets le salon à 20 degrés »
        target.rooms.isNotEmpty() && (verb == Verb.ON || verb == Verb.OFF) -> setOf(LIGHT)
        unit == Unit.DEGREES && verb in setOf(Verb.SET, Verb.UP, Verb.DOWN) -> setOf(HEATING)
        else -> return null
    }
    if (target.unknown.isNotEmpty()) {
        // « monte la lampe au grenier », « active la prise de rendez-vous » : il ne s'agit pas de la maison.
        val clear = (named || target.kinds.isNotEmpty() && PLUG !in target.kinds) && verb.ordinal <= Verb.CLOSE.ordinal
        return if (clear) unknown(target.unknown) to kinds else null
    }

    var found = target.copy(kinds = kinds).select(devices, kinds)
    val asked = found.map { it.kind }.toSet().ifEmpty { kinds }
    found = found.filter { it.kind in verb.kinds }
    if (asked.none { it in verb.kinds }) return null
    if (spared != null) {
        val except = readTarget(spared, devices)
        if (except.unknown.isNotEmpty() || except.isEmpty) return unknown(except.unknown.ifEmpty { spared.trim() }) to kinds
        found = found - except.select(found, asked).toSet()
    }
    if (found.isEmpty()) return HomeRequest.Refuse("Je ne trouve pas cet appareil dans la maison, alors je n'ai rien changé.") to kinds

    val heats = found.any { it.kind == HEATING }
    amount?.let { value ->
        when {
            verb == Verb.OFF || found.any { it.kind == PLUG } -> return null
            heats && unit == Unit.PERCENT -> return HomeRequest.Refuse("Le chauffage se règle en degrés : dis-moi par exemple « mets le chauffage à 19 degrés ».") to asked
            !heats && unit == Unit.DEGREES -> return HomeRequest.Refuse("Les lumières et les volets se règlent en %, pas en degrés.") to asked
            heats && !relative && value !in HEATING.levels -> return HomeRequest.Refuse("Je règle le chauffage entre 5 et 30 degrés, alors je n'ai rien changé.") to asked
            !heats && value > 100 -> return HomeRequest.Refuse("Je règle les lumières et les volets entre 0 et 100 %.") to asked
        }
    }
    val change = when (verb) {
        Verb.OFF -> HomeChange.Switch(false)
        Verb.CLOSE -> amount?.let { HomeChange.Level(100 - it) } ?: HomeChange.Switch(false)
        Verb.ON, Verb.OPEN, Verb.SET -> amount?.let { HomeChange.Level(it) } ?: HomeChange.Switch(true)
        Verb.UP, Verb.DOWN -> {
            val by = amount
            if (by != null && !relative) HomeChange.Level(by) else (by ?: found.first().kind.step).let { HomeChange.Step(if (verb == Verb.UP) it else -it) }
        }
    }
    return HomeRequest.Do(found.ids(), change) to asked
}

private fun unknown(what: String) = HomeRequest.Refuse("Je ne connais pas « $what » dans la maison, alors je n'ai rien changé.")

private data class Target(
    val names: Set<String>, val kinds: Set<DeviceKind>, val rooms: Set<String>, val everything: Boolean, val pronoun: Boolean, val unknown: String,
) {
    val isEmpty get() = names.isEmpty() && kinds.isEmpty() && rooms.isEmpty()

    fun select(devices: List<Device>, otherwise: Set<DeviceKind>) = devices.filter { device ->
        (rooms.isEmpty() || device.room in rooms) &&
            (device.name in names || device.kind in kinds || (names.isEmpty() && kinds.isEmpty() && device.kind in otherwise))
    }
}

private fun readTarget(said: String, devices: List<Device>): Target {
    var left = said
    fun take(pattern: String): Boolean {
        val regex = Regex("$START_WORD(?:$pattern)$END_WORD")
        return regex.containsMatchIn(left).also { if (it) left = left.replace(regex, " ") }
    }
    fun phrase(name: String) = Regex.escape(unaccented(name)) + "s?"
    // « Volet » désigne tous les volets, pas un appareil. Le nom le plus long d'abord : « lampe de chevet » avant « lampe ».
    val names = devices.filter { !Regex(NOUNS.getValue(it.kind)).matches(unaccented(it.name)) }.map { it.name }.distinct()
        .sortedByDescending { it.length }.filter { take(phrase(it)) }
    val rooms = devices.map { it.room }.distinct().sortedByDescending { it.length }.filter { take(phrase(it)) }
    val kinds = NOUNS.filterValues { take(it) }.keys
    val pronoun = take("celles?|celui|ceux")
    val everything = take("tout")
    val unknown = left.split(Regex("[^a-z0-9%°]+")).filter { it.isNotEmpty() && it !in SMALL_WORDS }.joinToString(" ")
    return Target(names.toSet(), kinds, rooms.toSet(), everything, pronoun, unknown)
}

private fun List<Device>.ids() = map { it.id }.toSet()
private fun value(text: String): Double? = text.replace(',', '.').toDoubleOrNull() ?: number(text)?.toDouble()

private const val START_WORD = "(?<![a-z0-9])"
private const val END_WORD = "(?![a-z0-9])"
private val NOUNS = mapOf(
    LIGHT to "lumieres?|lampes?|eclairages?|spots?|ampoules?",
    SHUTTER to "volets?|stores?",
    HEATING to "chauffages?|radiateurs?|thermostats?|temperatures?",
    PLUG to "prises?",
)
private val SMALL_WORDS = (
    "le la les l un une de du des d dans au aux a en sur et mon ma mes notre nos toute toutes tous maison partout peu bien vite completement entierement " +
        "piece pieces ici legerement encore"
    ).split(' ').toSet()

private val I = RegexOption.IGNORE_CASE
private val LINK = Regex("\\s*,\\s*(?:et puis |et |puis |ensuite )?|\\s+(?:et puis|et ensuite|et aussi|et|puis|ensuite)\\s+", I)
private val LINK_START = Regex("^(?:\\s*,)?\\s*(?:et puis|et ensuite|et aussi|et|puis|ensuite)?\\s+", I)
private val NOW = Regex("(?<!\\p{L})(?:maintenant|tout de suite|immédiatement)(?!\\p{L})", I)
private val NOT = Regex("$START_WORD(?:pas|plus|jamais|si|quand)$END_WORD")
private val EXCEPT = Regex("$START_WORD(?:sauf|a part|excepte|hormis)$END_WORD")
private val AMOUNT = Regex("$START_WORD(de |d'|a )?(\\d{1,3}(?:[.,]\\d)?|$NUMBER)( et demie?)? ?(%|pour ?cents?|degres?|°c?)(?![a-z0-9])( et demie?)?")
private val HALF = Regex("$START_WORD(?:a (?:la )?moitie|a mi-hauteur)$END_WORD")
private val FULL = Regex("$START_WORD(?:a fond|au max(?:imum)?)$END_WORD")
private val BARE = Regex("${START_WORD}a (\\d{1,3}(?:[.,]\\d)?|$NUMBER)$END_WORD")

private val WHICH = Regex("${START_WORD}(?:quels?|quelles?|lesquels|lesquelles)$END_WORD")
private val IS_ON = Regex("$START_WORD(?:allume|ouvert|marche)")
private val IS_OFF = Regex("$START_WORD(?:eteint|ferme)")
private val STATE = Regex("$START_WORD(?:allume|ouvert|eteint|ferme)")
private val QUESTION_WORDS = Regex(
    "$START_WORD(?:est-ce qu(?:e|')|qu'est-ce qui|quels?|quelles?|lesquels|lesquelles|combien|il reste|il y a|est-il|est-elle|sont-ils|sont-elles|" +
        "est|sont|etat|reste|bien|encore|regle(?:e|s|es)?|allume(?:e|s|es)?|eteint(?:e|s|es)?|ouvert(?:e|s|es)?|ferme(?:e|s|es)?|en marche)(?![a-z])",
)
