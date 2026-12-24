package dev.cairn.agent.app

import android.app.Application
import dev.cairn.agent.Checks
import dev.cairn.agent.domains.agenda.AndroidCalendarWriter
import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.agenda.ScheduleEventRoute
import dev.cairn.agent.domains.brainstorm.BrainstormSession
import dev.cairn.agent.domains.brainstorm.BrainstormStore
import dev.cairn.agent.domains.brainstorm.ExtractIdeas
import dev.cairn.agent.domains.capture.CaptureQuickNote
import dev.cairn.agent.domains.capture.CaptureRoute
import dev.cairn.agent.domains.capture.IndexVaultNotes
import dev.cairn.agent.domains.items.ItemRepository
import dev.cairn.agent.shared.vault.SafVaultGateway
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.orchestrator.DeterministicRouter
import dev.cairn.agent.shared.orchestrator.WaterfallOrchestrator
import java.io.File

/** Dépendances partagées de l'app, créées au premier usage. */
class CairnApp : Application() {
    val database by lazy { CairnDatabase.get(this) }

    val vault by lazy { SafVaultGateway(this) { Checks.vaultUri(this) } }
    val indexVault by lazy { IndexVaultNotes(vault, database.vaultFtsDao()) }
    val captureNote by lazy { CaptureQuickNote(vault, indexVault) }

    val items by lazy { ItemRepository(database, vault, indexVault, captureNote) }

    val brainstorm by lazy { BrainstormSession(ExtractIdeas(), BrainstormStore(File(noBackupFilesDir, "brainstorm.json"))) }

    val calendarWriter by lazy { AndroidCalendarWriter(this) }
    val parseFrenchEvent by lazy { ParseFrenchEvent() }

    /** Chaque domaine ajoute ici sa route, par ordre de priorité. Niveaux 1 et 2 désactivés. */
    val orchestrator by lazy {
        WaterfallOrchestrator(
            DeterministicRouter(
                listOf(
                    CaptureRoute(captureNote),
                    ScheduleEventRoute(parseFrenchEvent, database),
                )
            )
        )
    }
}
