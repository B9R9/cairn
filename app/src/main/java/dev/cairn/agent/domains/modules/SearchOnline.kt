package dev.cairn.agent.domains.modules

import android.util.Log
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.shared.net.download
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Une recherche en ligne qu'une app propose. Rien ne part avant le tap. */
internal class OnlineAsk(val app: MiniApp, val label: String, val urls: List<String>, val read: (List<String>) -> List<Find>)

/** Un résultat. [card] : la fiche créée si la personne le garde. */
internal data class Find(val card: Card, val lines: List<String>, val link: String?)

/** Où en est la recherche d'une app. [finds] null : en cours, ou échouée. */
internal data class Online(val label: String, val finds: List<Find>? = null, val failed: Boolean = false, val page: Int = 0)

/** Les recherches en ligne des apps. Les résultats ne sont pas enregistrés : seulement ce que la personne garde. */
internal class SearchOnline(private val fetch: (String) -> String = ::download) {
    private val _state = MutableStateFlow<Map<MiniApp, Online>>(emptyMap())
    val state: StateFlow<Map<MiniApp, Online>> = _state.asStateFlow()

    suspend fun search(ask: OnlineAsk) {
        val started = Online(ask.label)
        _state.update { it + (ask.app to started) }
        val finds = withContext(Dispatchers.IO) {
            try {
                ask.read(ask.urls.map(fetch))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Cairn", "Recherche indisponible", e)
                null
            }
        }
        // Une autre recherche a pu partir entre-temps.
        _state.update { if (it[ask.app] === started) it + (ask.app to Online(ask.label, finds, failed = finds == null)) else it }
    }

    fun more(app: MiniApp) = _state.update { all -> all[app]?.let { all + (app to it.copy(page = it.page + 1)) } ?: all }
}

private const val PAGE = 4

/** Les résultats de la recherche de [app], quelques-uns à la fois. */
internal fun ModuleView.found(app: MiniApp): List<Highlight> {
    val search = online[app] ?: return emptyList()
    if (search.failed) return listOf(Highlight(search.label, listOf("Pas de réponse. Vérifie la connexion, puis réessaie.")))
    val finds = search.finds ?: return listOf(Highlight(search.label, listOf("Je cherche…")))
    val pages = finds.filter { find -> cards.none { it.type == find.card.type && sameName(it.title, find.card.title) } }.chunked(PAGE)
    if (pages.isEmpty()) return listOf(Highlight(search.label, listOf("Rien de nouveau trouvé.")))
    return pages[search.page.mod(pages.size)].map { find ->
        Highlight(find.card.title, find.lines, listOfNotNull(HighlightAction("Je garde", Does.Save(find.card)), find.link?.let { HighlightAction("Voir la page", Does.Open(QuickLink("Voir la page", it))) }))
    } + listOfNotNull(Highlight(search.label, actions = listOf(HighlightAction("En voir d'autres", Does.More(app)))).takeIf { pages.size > 1 })
}

/** Une adresse venue d'un site : seulement une page web. */
internal fun webLink(url: String?): String? = url?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }

/** Le texte d'un site, sans balises. */
internal fun plain(html: String): String = html.replace(Regex("<[^>]*>"), " ").replace("&amp;", "&").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()

/** Une recherche ouverte dans le navigateur : Cairn ne lit pas la réponse. */
internal fun webSearch(label: String, words: String) =
    HighlightAction(label, Does.Open(QuickLink(label, "https://www.google.com/search?q=" + dev.cairn.agent.shared.net.urlText(words))))
