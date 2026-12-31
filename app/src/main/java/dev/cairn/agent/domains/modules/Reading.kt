package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.chat.END
import dev.cairn.agent.domains.chat.START
import dev.cairn.agent.domains.chat.Vocabulary
import dev.cairn.agent.domains.chat.readTiming
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.kitchen.unaccented
import java.time.LocalDate
import java.time.LocalDateTime

/** Une expression sans tenir compte des majuscules, sauf \p{Lu} qui en exige une. Pas de \b : son sens diffère entre la JVM et Android devant un accent. */
internal fun rx(pattern: String) = Regex(pattern.replace("\\p{Lu}", "(?-i:\\p{Lu})"), RegexOption.IGNORE_CASE)
/** Le mot entier, n'importe où dans la phrase. */
internal fun word(pattern: String) = rx("$START(?:$pattern)$END")

internal const val ARTICLE = "(?:(?:le|la|les|un|une|des|du|de la|mon|ma|mes|notre|nos|son|sa|ses|ce|cet|cette) |de l'|l'|d')?"
internal const val PHONE = "(?:\\+|0)\\d(?:[ .-]?\\d){7,12}"
internal const val MONEY = "(\\d+(?:[.,]\\d{1,2})?) ?(?:€|euros?|eur)(?!\\p{L})(?: ?(\\d{2})(?!\\d))?"

/** Les groupes trouvés, sans la phrase entière, ou null. */
internal fun Regex.groups(text: String): List<String>? = find(text)?.groupValues?.drop(1)?.map { it.trim(' ', ',', ':', '.') }

private val LEADING_ARTICLE = rx("^$ARTICLE")
/** « la voiture » devient « Voiture ». */
internal fun bare(text: String) = LEADING_ARTICLE.replace(text.trim(' ', ',', ':', '.', '!', '?', '«', '»', '"'), "").trim().capitalized()

/** Majuscules, accents et articles ne comptent pas. */
internal fun nameKey(name: String) = unaccented(bare(name)).replace(Regex("[^a-z0-9]+"), " ").trim()
internal fun sameName(a: String, b: String) = nameKey(a) == nameKey(b)
/** [question] parle de [name]. */
internal fun mentions(question: String, name: String) =
    nameKey(name).let { it.length > 1 && Regex("(?<![a-z0-9])${Regex.escape(it)}s?(?![a-z0-9])").containsMatchIn(unaccented(question).replace(Regex("[^a-z0-9]+"), " ")) }

private val NOT_NAMES = setOf(
    "il", "elle", "on", "je", "tu", "nous", "vous", "ils", "elles", "ca", "cela", "ce", "qui", "tout", "rien", "le", "la", "les", "un", "une", "des", "y",
    "aujourd'hui", "demain", "hier", "c'est", "j'ai", "est", "et",
)
/** Un prénom commence par une majuscule, ou c'est une personne déjà connue, ou « mon frère ». */
internal fun personName(text: String, view: ModuleView): String? {
    val name = text.trim(' ', ',')
    if (name.isEmpty() || name.split(' ').size > 3 || unaccented(name) in NOT_NAMES) return null
    view.of(PeopleModule.PERSON).find { sameName(it.title, name) }?.let { return it.title }
    if (Regex("^(?:mon|ma|notre) \\p{L}+$", RegexOption.IGNORE_CASE).matches(name)) return bare(name)
    return name.takeIf { it.split(' ').all { word -> word.first().isUpperCase() } && unaccented(it.substringBefore(' ')) !in NOT_NAMES }
}

/** « 42,50 € », « 12 euros 30 ». */
internal fun money(text: String): Double? = rx(MONEY).groups(text)?.let { (whole, cents) ->
    whole.replace(',', '.').toDouble() + (cents.toIntOrNull() ?: 0) / 100.0
}

internal fun euros(value: Double) = String.format(java.util.Locale.FRANCE, if (value % 1.0 == 0.0) "%.0f €" else "%.2f €", value)

/** « 4 sur 5 », « 4/5 », « 4 étoiles », « 8 sur 10 ». */
private val RATING = rx(",? ?(?:note |avec )?(\\d{1,2})(?:[,.]5)?(?: ?(?:/|sur) ?(5|10|20)(?!\\d)| étoiles?$END)")
internal fun rating(text: String): Pair<Int, String>? {
    val match = RATING.find(text) ?: return null
    val (value, scale) = match.destructured
    val stars = value.toInt() * 5 / (scale.toIntOrNull() ?: 5)
    return stars.coerceIn(1, 5) to text.removeRange(match.range).trim(' ', ',')
}

/** Un titre lisible : majuscule, sans ponctuation autour. */
internal fun title(text: String) = text.trim(' ', ',', ':', '.', ';', '«', '»', '"').capitalized()

private val PHOTO_DATE = Regex("(?<!\\d)(\\d{1,2})[./ -](\\d{1,2})[./ -](20\\d{2}|\\d{2})(?!\\d)")
/** Les dates imprimées sur un document : 31/12/2026, 31.12.26. */
internal fun printedDates(lines: List<String>): List<LocalDate> = lines.flatMap { line ->
    PHOTO_DATE.findAll(line).mapNotNull { match ->
        val (day, month, year) = match.destructured
        runCatching { LocalDate.of(if (year.length == 2) 2000 + year.toInt() else year.toInt(), month.toInt(), day.toInt()) }.getOrNull()
    }
}
private val PHOTO_PRICE = Regex("(?<![\\d,.])(\\d{1,5})[.,](\\d{2})(?![\\d,.])")
internal fun printedPrices(lines: List<String>): List<Double> =
    lines.flatMap { line -> PHOTO_PRICE.findAll(line).map { (it.groupValues[1] + "." + it.groupValues[2]).toDouble() } }
/** La première ligne qui ressemble à un nom. */
internal fun printedTitle(lines: List<String>): String? =
    lines.map { it.trim() }.firstOrNull { line -> line.count { it.isLetter() } >= 4 && line.count { it.isDigit() } < 4 }?.lowercase()?.let(::title)

private val YESTERDAY = word("hier(?: soir| matin)?")

/** Ce que les apps activées comprennent d'un message. */
internal class ModuleReader(private val modules: List<Module>, val view: ModuleView) {
    fun read(clause: String): Card? {
        if (modules.isEmpty()) return null
        val plain = Phrasebook.durations(clause)
        val said = said(plain)
        return modules.firstNotNullOfOrNull { it.read(said) }
            ?: Phrasebook.others(plain, modules).firstNotNullOfOrNull { (module, text) -> module.read(said(text)) }
    }

    private fun said(clause: String): Said {
        val yesterday = YESTERDAY.containsMatchIn(clause)
        val timing = readTiming(YESTERDAY.replace(clause, " ").replace("  ", " ").trim(), view.now)
        val rest = Vocabulary.FILLER.replace(timing.rest, "").trim()
        return Said(clause, rest, if (yesterday) view.today.minusDays(1) else timing.date, timing.time, timing.repeat, Vocabulary.STARTS_WITH_CUE.containsMatchIn(rest), view)
    }

    fun readWhole(text: String): List<Card>? = modules.firstNotNullOfOrNull { it.readWhole(text, view.now)?.takeIf(List<Card>::isNotEmpty) }

    fun answer(question: String): String? {
        val plain = unaccented(question).replace('’', '\'').trimEnd(' ', '?', '.', '!')
        return modules.firstNotNullOfOrNull { it.answer(plain, view) }
    }

    companion object {
        val NONE = ModuleReader(emptyList(), ModuleView(emptyList(), LocalDateTime.MIN))
    }
}

/** Dans l'ordre où le chat les consulte : les plus précises d'abord. */
internal val MODULES: List<Module> by lazy {
    listOf(
        MusicModule, HealthModule, SchoolModule, CustodyModule, PapersModule, CoupleModule, PeopleModule, CellarModule, WardrobeModule,
        SportModule, LibraryModule, ScreenModule, HomeworkModule, ProjectsModule, OutingsModule, EldersModule, HouseholdModule,
    )
}
internal val MiniApp.module: Module? get() = MODULES.find { it.app == this }
private val TYPES by lazy { MODULES.flatMap { module -> module.types.map { it to module } }.associateBy { it.first.id } }
internal fun typeOf(id: String): CardType? = TYPES[id]?.first
internal fun moduleOf(card: Card): Module? = TYPES[card.type]?.second
