package dev.cairn.agent.shared.orchestrator

/** Ce qu'une route a reconnu : le texte et les valeurs qu'elle en a extraites. */
data class RouteMatch(val input: String, val values: Map<String, String> = emptyMap())

/** Commande de Niveau 0 (mots-clés, regex), sans LLM. */
interface DeterministicRoute {
    fun match(input: String): RouteMatch?
    suspend fun run(match: RouteMatch): CairnResult
}

/** Les routes sont évaluées dans l'ordre de la liste : la première qui reconnaît le texte gagne. */
class DeterministicRouter(private val routes: List<DeterministicRoute>) {

    /** Retourne null si aucune route ne reconnaît [input]. */
    suspend fun route(input: String): CairnResult? {
        for (route in routes) {
            val match = route.match(input) ?: continue
            return route.run(match)
        }
        return null
    }
}
