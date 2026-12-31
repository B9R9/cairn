package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import dev.cairn.agent.shared.ui.SkyMood

private const val ALONE = "Pour moi"
private const val TWO = "À deux"
private const val FAMILY = "En famille"
private const val INSIDE = "Dedans"
private const val OUTSIDE = "Dehors"
private val OUTING = CardType(
    "sorties.idee", "Idée de sortie", "Idées de sorties", listOf(
        Field("pour", "Pour", CHOICE, listOf(ALONE, TWO, FAMILY)), Field("abri", "Dedans ou dehors", CHOICE, listOf(INSIDE, OUTSIDE)), Field("ou", "Où"), Field("prix", "Prix", NUMBER, unit = "€"),
    ), titleLabel = "Sortie", due = "Jusqu'au", remindDays = 7, checkable = true, photo = true, unique = true,
)

/** Sorties : trois idées pour la semaine, selon la météo et les soirs libres. Le programme de la région se cherche en ligne, d'un tap. */
internal object OutingsModule : Module(MiniApp.OUTINGS, listOf(OUTING), "Sortie en famille : le musée des sciences") {
    private val IDEA = rx("^(?:(?:une )?(?:idée de )?sorties?|à faire un jour)(?: (en famille|avec les enfants|à deux|en amoureux|pour moi|tout seul|toute seule|en solo))? ?: ?(.+)$|^(?:aller voir|on devrait aller|il faudrait aller|j'aimerais aller) (?:à |au |aux |voir )?(?:l'|la |le |les )?((?:expo|exposition|musée|parc|zoo|festival|marché|château|aquarium|spectacle|concert|fête).+)$")
    private val INDOORS = rx("musée|expo|ciné|théâtre|concert|spectacle|aquarium|piscine|bowling|escape|bibliothèque|médiathèque|resto|restaurant|opéra|sauna|patinoire|atelier")
    private val OUTDOORS = rx("parc|rando|balade|plage|pique-nique|forêt|vélo|zoo|marché|château|jardin|lac|kayak|ski|luge|brocante|festival|accrobranche|île")

    override fun read(said: Said): Card? {
        val (who, what, wish) = IDEA.groups(said.rest) ?: return null
        val name = what.ifEmpty { wish }
        val company = when {
            rx("famille|enfants").containsMatchIn(who) -> FAMILY
            rx("deux|amoureux").containsMatchIn(who) -> TWO
            who.isNotEmpty() -> ALONE
            else -> null
        }
        return Card(OUTING.id, title(name.replace(rx(",? (?:jusqu'(?:au|à|en))$"), "").replace(rx(MONEY), "")), due = said.date).with("pour" to company, "abri" to shelter(name), "prix" to money(name))
    }
    internal fun shelter(text: String) = if (INDOORS.containsMatchIn(text)) INSIDE else if (OUTDOORS.containsMatchIn(text)) OUTSIDE else null

    /** Ce qui finit bientôt d'abord ; dehors seulement s'il ne pleut pas. */
    internal fun pick(company: String, view: ModuleView, taken: List<Long> = emptyList()): Card? {
        val wet = view.weather?.let { it.mood in setOf(SkyMood.RAIN, SkyMood.STORM) || (it.rainChance ?: 0) >= 60 } == true
        val all = view.open(OUTING).filter { it.id !in taken && (it.due == null || it.due >= view.today) && (it["pour"].isEmpty() || it["pour"] == company) }
        val good = all.filter { !wet || it["abri"] != OUTSIDE }.sortedWith(compareBy<Card, java.time.LocalDate?>(nullsLast()) { it.due }.thenByDescending { it["pour"] == company }.thenBy { it.id })
        return if (good.isEmpty()) null else good[view.turn.mod(good.size)]
    }

    private fun choices(view: ModuleView) = listOf(ALONE, TWO, FAMILY).fold(emptyList<Pair<String, Card>>()) { picked, company -> pick(company, view, picked.map { it.second.id })?.let { picked + (company to it) } ?: picked }

    override fun highlights(view: ModuleView): List<Highlight> {
        val picks = choices(view)
        val free = (0L..6L).map { view.today.plusDays(it) }.filter { it !in view.busyEvenings }
        return listOfNotNull(
            Highlight("Cette semaine", picks.map { (company, card) -> "$company : ${card.title}" + (card.due?.let { ", jusqu'à ${shortDay(it, view.today)}" } ?: "") } + listOfNotNull(free.takeIf { it.size < 7 && it.isNotEmpty() }?.let { "Soirs libres : ${it.take(3).joinToString { day -> shortDay(day, view.today) }}" }),
                listOf(HighlightAction("D'autres idées", Does.Next)).filter { view.open(OUTING).size > picks.size }).takeIf { picks.isNotEmpty() },
            around(view),
        ) + view.found(MiniApp.OUTINGS)
    }

    private fun around(view: ModuleView): Highlight {
        val city = view.city ?: return Highlight("Près de chez toi", listOf("Choisis ta ville dans Réglages > Météo pour chercher les concerts, les expos et les films."))
        if (!covered(city)) return Highlight("${city.name} et alentours", listOf("L'agenda en ligne ne couvre que la région d'Helsinki pour l'instant."), listOf(webSearch("Chercher sur le web", "que faire à ${city.name} cette semaine")))
        return Highlight(
            "${city.name} et alentours", listOf("Deux semaines de programme, d'après l'agenda ouvert d'Helsinki (Linked Events, CC BY 4.0). Les séances des grands cinémas n'y sont pas."),
            Theme.entries.map { HighlightAction(it.label, Does.Search(eventsAsk(it, city, view.today))) } + webSearch("Séances de cinéma", "séances cinéma ${city.name} aujourd'hui"),
        )
    }

    override fun answer(question: String, view: ModuleView): String? {
        if (!Regex("sortie|on (?:peut faire|sort)|faire (?:ce week|en famille|avec les enfants|a deux)|ou (?:sortir|aller) ").containsMatchIn(question)) return null
        return choices(view).joinToString("\n") { (company, card) -> "• $company : ${card.title}" }.ifEmpty { null }
    }

    override fun readPhoto(card: Card, lines: List<String>, today: java.time.LocalDate): Card = card.copy(
        title = card.title.ifBlank { printedTitle(lines).orEmpty() }, due = card.due ?: printedDates(lines).filter { it >= today }.maxOrNull(),
    )
}
