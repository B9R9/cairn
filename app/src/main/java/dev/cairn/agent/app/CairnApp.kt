package dev.cairn.agent.app

import android.app.Application
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.orchestrator.DeterministicRouter
import dev.cairn.agent.shared.orchestrator.WaterfallOrchestrator

/** Dépendances partagées de l'app, créées au premier usage. */
class CairnApp : Application() {
    val database by lazy { CairnDatabase.get(this) }

    /** Chaque domaine ajoute ici sa route, par ordre de priorité. Niveaux 1 et 2 désactivés. */
    val orchestrator by lazy { WaterfallOrchestrator(DeterministicRouter(emptyList())) }
}
