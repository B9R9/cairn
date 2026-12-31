package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import dev.cairn.agent.domains.modules.FieldKind.STARS
import java.time.DayOfWeek

private const val FILM = "Film"
private const val SERIES = "Série"
private val TITLE = CardType(
    "ecran.titre", "Film ou série", "Films et séries", listOf(
        Field("genre", "Genre", CHOICE, listOf(FILM, SERIES, "Documentaire", "Dessin animé")), Field("service", "Où le voir"), Field("envie", "Qui en a envie"),
        Field("minutes", "Durée", NUMBER, unit = "min"), Field("note", "Note", STARS), Field("ou", "Où on en est"),
    ), titleLabel = "Titre", checkable = true, unique = true,
)

/** Soirée écran : la liste « à voir » de la maison, et un choix pour ce soir. Les nouvelles séries se cherchent en ligne, d'un tap. */
internal object ScreenModule : Module(MiniApp.SCREEN, listOf(TITLE), "Film à voir : Le Voyage de Chihiro, sur Netflix") {
    private val TO_SEE = rx("^(?:(film|série|documentaire|dessin animé)s? à (?:voir|regarder)|à (?:voir|regarder)) ?:? ?(.+)$|^(?:regarder|voir|j'aimerais voir|je veux voir|on veut voir|il faut voir|il faut qu'on regarde) (?:le |la |un |une )?(film|série|documentaire|dessin animé) (.+)$")
    private val SEEN = rx("^(?:j'ai|on a) (?:vu|regardé|fini) (?:le |la |l')?(?:(film|série|documentaire|dessin animé|saison \\d+ de) )?(.+)$")
    private const val SERVICES = "netflix|prime video|prime|disney\\+?|disney plus|arte|canal\\+?|apple tv\\+?|max|hbo|france\\.?tv|yle|areena|youtube|molotov|crunchyroll|paramount\\+?"
    private val ON = rx(",? ?(?:c'est |disponible )?sur ($SERVICES)$")
    private val EPISODE = rx("^(?:on en est|j'en suis|on est) (?:à |au )?(.+?) (?:de|dans|pour) (.+)$")

    private fun card(name: String, kind: String): Card? {
        val service = ON.groups(name)?.get(0)
        val (stars, rest) = rating(ON.replace(name, "")) ?: (null to ON.replace(name, ""))
        val title = title(rest).ifEmpty { return null }
        return Card(TITLE.id, title).with("genre" to kind.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("saison", true)) SERIES else title(it) }, "service" to service?.let(::title), "note" to stars)
    }

    override fun read(said: Said): Card? {
        val text = said.clause.trimEnd('.', '!')
        TO_SEE.groups(text)?.let { (a, b, c, d) -> return card(b.ifEmpty { d }, a.ifEmpty { c }) }
        SEEN.groups(text)?.let { (kind, name) ->
            val seen = card(name, kind) ?: return null
            // « j'ai vu Paul » n'est pas un film : il faut le mot, une note, ou un titre de la liste.
            val sure = kind.isNotEmpty() || said.view.of(TITLE).any { sameName(it.title, seen.title) } || (seen["note"].isNotEmpty() && !rx("^(?:j'ai|on a) fini").containsMatchIn(text))
            return seen.copy(done = true).takeIf { sure }
        }
        EPISODE.groups(text)?.let { (at, name) -> said.view.of(TITLE).find { sameName(it.title, name) }?.let { return Card(TITLE.id, it.title).with("ou" to at) } }
        return null
    }

    /** Une série en cours d'abord, puis chacun son tour ; pas trop long un soir de semaine. */
    internal fun tonight(view: ModuleView): List<Card> {
        val late = view.today.dayOfWeek in setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
        val all = view.open(TITLE).sortedWith(compareByDescending<Card> { it["ou"].isNotEmpty() }.thenBy { it.createdAt })
        return all.filter { late || (it.number("minutes") ?: 0.0) <= 130 }.ifEmpty { all }
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val list = tonight(view)
        if (list.isEmpty()) return news(view)
        val pick = list[view.turn.mod(list.size)]
        return listOf(
            Highlight("Ce soir : ${pick.title}", listOfNotNull(pick.line(view.today).ifEmpty { null }), listOfNotNull(HighlightAction("Vu", Does.Save(pick.copy(done = true))), HighlightAction("Autre chose", Does.Next).takeIf { list.size > 1 })),
        ) + news(view)
    }

    private fun news(view: ModuleView) = listOf(
        Highlight("Nouveautés", listOf("Les séries qui viennent de commencer en streaming, d'après TVmaze.com (CC BY-SA). Vérifie qu'elles sont disponibles chez toi."), listOf(HighlightAction("Voir les nouvelles séries", Does.Search(seriesAsk(view.today))))),
    ) + view.found(MiniApp.SCREEN)

    override fun answer(question: String, view: ModuleView): String? {
        if (!Regex("(?:quoi|qu'est-ce qu|que).*(?:regarde|voir ce soir)|quel (?:film|serie)|(?:film|serie) .*ce soir").containsMatchIn(question)) return null
        return tonight(view).take(3).joinToString("\n") { "• ${it.title}" + it["service"].let { s -> if (s.isEmpty()) "" else " ($s)" } }.ifEmpty { "Ta liste est vide. Dis « film à voir : … » quand on t'en parle." }
    }
}
