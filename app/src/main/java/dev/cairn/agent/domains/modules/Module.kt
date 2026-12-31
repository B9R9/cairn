package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.domains.items.Repeat
import dev.cairn.agent.domains.items.RepeatUnit
import dev.cairn.agent.domains.items.dayLabel
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.weather.City
import dev.cairn.agent.domains.weather.Weather
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Tout ce qu'une app du catalogue peut savoir au moment d'afficher ou de répondre. */
internal class ModuleView(
    val cards: List<Card>,
    val now: LocalDateTime,
    /** Avance quand la personne demande une autre proposition. */
    val turn: Int = 0,
    val kitchen: KitchenState = KitchenState(),
    val weather: Weather? = null,
    /** Soirs où l'agenda a déjà quelque chose. */
    val busyEvenings: Set<LocalDate> = emptySet(),
    /** La ville choisie pour la météo. */
    val city: City? = null,
    val online: Map<MiniApp, Online> = emptyMap(),
) {
    val today: LocalDate get() = now.toLocalDate()
    fun at(moment: LocalDateTime) = ModuleView(cards, moment, turn, kitchen, weather, busyEvenings, city, online)
    fun of(type: CardType) = cards.filter { it.type == type.id }
    fun open(type: CardType) = of(type).filter { !it.done }
}

/** Ce que l'app a déduit des fiches, en haut de son écran. */
internal data class Highlight(
    val title: String,
    val lines: List<String> = emptyList(),
    val actions: List<HighlightAction> = emptyList(),
    /** Montré seulement après un tap, comme la réponse d'une question. */
    val hidden: String? = null,
    /** Une courbe simple, du plus ancien au plus récent. */
    val chart: List<Double> = emptyList(),
    /** La boisson à dessiner à côté. */
    val drink: DrinkLook? = null,
)

internal class HighlightAction(val label: String, val does: Does, /** Visible seulement une fois la réponse montrée. */ val afterReveal: Boolean = false)

internal sealed interface Does {
    /** Enregistre ces fiches : nouvelles si leur id vaut 0. */
    class Save(val cards: List<Card>) : Does { constructor(card: Card) : this(listOf(card)) }
    data object Next : Does
    class Open(val link: QuickLink) : Does
    class Search(val ask: OnlineAsk) : Does
    /** La suite des résultats en ligne. */
    class More(val app: MiniApp) : Does
    class Say(val text: String) : Does
    class Play(val order: Card) : Does
    /** L'écran à gros boutons pour un proche âgé. */
    data object Simple : Does
}

/** Une app du catalogue : ses sortes de fiches, ce qu'elle comprend d'une phrase et ce qu'elle en déduit. */
internal abstract class Module(val app: MiniApp, val types: List<CardType>, /** Exemple montré dans le champ de saisie. */ val hint: String) {
    /** La fiche que cette phrase décrit, ou null. Dans le doute, null : la phrase suit alors le chemin habituel du chat. */
    open fun read(said: Said): Card? = null
    /** Un message entier, sur plusieurs phrases ou plusieurs lignes. */
    open fun readWhole(text: String, now: LocalDateTime): List<Card>? = null
    /** [question] : en minuscules, sans accents ni point d'interrogation. */
    open fun answer(question: String, view: ModuleView): String? = null
    open fun highlights(view: ModuleView): List<Highlight> = emptyList()
    /** Enregistre [card] parmi [cards] : la complète si une fiche du même nom existe déjà. */
    open fun store(card: Card, cards: List<Card>, today: LocalDate): List<Card> {
        val same = if (typeOf(card.type)?.unique == true) cards.find { it.type == card.type && sameName(it.title, card.title) } else null
        return if (same == null) cards + card else cards.map { if (it === same) same.mergedWith(card) else it }
    }
    /** La fiche une fois cochée : la date suivante si elle se répète. */
    open fun checked(card: Card, today: LocalDate): Card {
        val next = card.repeat?.let { rule -> rule.next(card.due ?: today, today) } ?: return card.copy(done = !card.done)
        return card.copy(due = next)
    }
    /** Les heures où prévenir pour cette fiche ce jour-là. */
    open fun alarms(card: Card, day: LocalDate): List<LocalTime> {
        val type = typeOf(card.type) ?: return emptyList()
        val due = card.nextDue(day)?.takeIf { !card.done && type.due != null } ?: return emptyList()
        return when (day) {
            due -> listOf(LocalTime.of(9, 0))
            // La veille, le soir : c'est le moment de sortir la poubelle ou de préparer le sac.
            due.minusDays(1) -> if (type.remindDays == 1) listOf(LocalTime.of(18, 30)) else emptyList()
            due.minusDays(type.remindDays.toLong()) -> listOf(LocalTime.of(9, 0))
            else -> emptyList()
        }
    }
    /** Complète [card] avec ce que le téléphone a lu sur la photo. */
    open fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card = card
}

/** Une phrase du chat, déjà débarrassée de sa date et des formules de politesse. */
internal class Said(
    /** La demande entière. */
    val clause: String,
    /** Sans la date ni l'heure. */
    val rest: String,
    val date: LocalDate?, val time: LocalTime?, val repeat: Repeat?,
    /** « il faut… », « rappelle-moi… » : une tâche, sauf si l'app est sûre d'elle. */
    val asked: Boolean,
    val view: ModuleView,
) {
    val today: LocalDate get() = view.today
}

internal val YEARLY = Repeat(RepeatUnit.YEAR)

internal fun shortDay(day: LocalDate, today: LocalDate) = dayLabel(day, today).replaceFirstChar { it.lowercase() }

/** « dans 3 jours », « demain », « il y a 2 semaines ». */
internal fun inDays(day: LocalDate, today: LocalDate): String {
    val days = day.toEpochDay() - today.toEpochDay()
    val far = kotlin.math.abs(days)
    val length = when {
        far < 14 -> "$far jours"
        far < 60 -> "${far / 7} semaines"
        far < 730 -> "${far / 30} mois"
        else -> "${far / 365} ans"
    }
    return when {
        days == 0L -> "aujourd'hui"
        days == 1L -> "demain"
        days == -1L -> "hier"
        days > 0 -> "dans $length"
        else -> "il y a $length"
    }
}
