package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp

private val ORDER = CardType("musique.ordre", "Musique", "Musique", listOf(Field("ordre", "Ordre"), Field("cherche", "Recherche")), command = true)
private val MOOD = CardType("musique.ambiance", "Ambiance", "Ambiances", listOf(Field("cherche", "Ce qu'il faut lancer")), titleLabel = "Moment", unique = true)

/** Musique et écoute : Cairn commande le lecteur en cours et demande à l'app de musique du téléphone de chercher. */
internal object MusicModule : Module(MiniApp.MUSIC, listOf(MOOD, ORDER), "Mets de la musique calme, ou Ambiance dîner : jazz doux") {
    val ORDER_ID get() = ORDER.id
    const val PLAY = "lecture"
    const val PAUSE = "pause"
    const val NEXT = "suivant"
    const val BACK = "precedent"
    const val SEARCH = "chercher"
    private val STOPS = rx("^(?:pause|(?:mets|mettre) (?:la musique |le morceau )?(?:en |sur )?pause|(?:coupe|arrête|stoppe|stop) (?:la )?(?:musique|chanson|radio|son)|stop(?: la)? musique)$")
    private val RESUMES = rx("^(?:lecture|play|(?:remets|relance|reprends|reprendre|remettre) (?:la )?(?:musique|lecture|chanson))$")
    private val SKIPS = rx("^(?:(?:chanson|musique|morceau|titre|piste) suivante?|(?:passe|saute) (?:cette |ce |la |le |à la |au )?(?:chanson|musique|morceau|titre|piste)(?: suivante?)?)$")
    private val REWINDS = rx("^(?:(?:chanson|musique|morceau|titre|piste) précédente?|remets (?:la chanson|le morceau) d'avant)$")
    private val PLAYS = rx("^(?:mets|mettre|lance|lancer|joue|jouer|écouter|fais écouter)(?:[- ]moi|[- ]nous)? (?:de la |la |du |une |un |le |l'|des |les )?(musique|playlist|chansons?|morceaux?|album|radio)(?: (?:de |d'|du |pour )?(?:le |la |les |l')?(.+))?$|^(?:mets|lance|joue|écouter)(?:[- ]moi)? (?:du |de la )?(jazz|rock|rap|classique|électro|reggae|pop|metal|blues|soul|funk|folk|bossa nova|piano|ambient|lo-?fi)$")
    private val DEFINES = rx("^ambiance (?:du |de la |de |d'|pour (?:le |la )?)?(.+?) ?: ?(.+)$")

    private fun order(what: String, label: String, search: String = "") = Card(ORDER.id, label).with("ordre" to what, "cherche" to search)

    override fun read(said: Said): Card? {
        val text = said.clause.trimEnd('.', '!')
        return when {
            STOPS.matches(text) -> order(PAUSE, "Mettre en pause")
            RESUMES.matches(text) -> order(PLAY, "Reprendre la lecture")
            SKIPS.matches(text) -> order(NEXT, "Morceau suivant")
            REWINDS.matches(text) -> order(BACK, "Morceau précédent")
            else -> DEFINES.groups(text)?.let { (name, search) -> Card(MOOD.id, title(name)).with("cherche" to search) } ?: PLAYS.groups(text)?.let { (kind, what, style) ->
                val wanted = what.ifEmpty { style }
                val mood = said.view.of(MOOD).find { wanted.isNotEmpty() && mentions(wanted, it.title) }
                when {
                    mood != null -> order(SEARCH, "Lancer « ${mood["cherche"]} »", mood["cherche"])
                    wanted.isEmpty() -> order(PLAY, "Reprendre la lecture")
                    else -> order(SEARCH, "Lancer « $wanted »", if (kind.startsWith("musique", true) || kind.isEmpty()) "musique $wanted" else "$kind $wanted")
                }
            }
        }
    }

    override fun highlights(view: ModuleView): List<Highlight> = listOfNotNull(
        Highlight("Lecteur", listOf("Agit sur la musique en cours, quelle que soit l'app."), listOf(
            HighlightAction("Lecture", Does.Play(order(PLAY, ""))), HighlightAction("Pause", Does.Play(order(PAUSE, ""))),
            HighlightAction("Précédent", Does.Play(order(BACK, ""))), HighlightAction("Suivant", Does.Play(order(NEXT, ""))),
        )),
        view.of(MOOD).takeIf { it.isNotEmpty() }?.let { moods -> Highlight("Ambiances", actions = moods.take(6).map { HighlightAction(it.title, Does.Play(order(SEARCH, "", it["cherche"]))) }) },
    )
}
