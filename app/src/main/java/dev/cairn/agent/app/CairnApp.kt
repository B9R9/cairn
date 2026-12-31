package dev.cairn.agent.app

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import dev.cairn.agent.Checks
import dev.cairn.agent.domains.agenda.AndroidCalendarWriter
import dev.cairn.agent.domains.agenda.CalendarEvents
import dev.cairn.agent.domains.agenda.ConfirmCalendarEvent
import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.agenda.ScheduleEventRoute
import dev.cairn.agent.domains.brainstorm.BrainstormSession
import dev.cairn.agent.domains.brainstorm.BrainstormStore
import dev.cairn.agent.domains.brainstorm.ExtractIdeas
import dev.cairn.agent.domains.capture.CaptureQuickNote
import dev.cairn.agent.domains.capture.CaptureRoute
import dev.cairn.agent.domains.capture.IndexVaultNotes
import dev.cairn.agent.domains.chat.ChatSession
import dev.cairn.agent.domains.chat.ChatStore
import dev.cairn.agent.domains.chat.Misreadings
import dev.cairn.agent.domains.chat.ModelTrial
import dev.cairn.agent.domains.chat.SecondReading
import dev.cairn.agent.domains.chat.Understand
import dev.cairn.agent.domains.departure.DepartureRoute
import dev.cairn.agent.domains.departure.ManageDepartures
import dev.cairn.agent.domains.departure.ParseDeparture
import dev.cairn.agent.domains.home.ManageHome
import dev.cairn.agent.domains.items.ItemRepository
import dev.cairn.agent.domains.items.SaveEntry
import dev.cairn.agent.domains.kitchen.KitchenStore
import dev.cairn.agent.domains.kitchen.ManageKitchen
import dev.cairn.agent.domains.kitchen.ReadReceipt
import dev.cairn.agent.domains.kitchen.prepareRecipes
import dev.cairn.agent.domains.modules.CardPhotos
import dev.cairn.agent.domains.modules.ManageModules
import dev.cairn.agent.domains.modules.ModuleAlarms
import dev.cairn.agent.domains.modules.ModuleStore
import dev.cairn.agent.domains.modules.SearchOnline
import dev.cairn.agent.domains.notifications.ManageNotifications
import dev.cairn.agent.domains.sharing.ManageSharing
import dev.cairn.agent.domains.weather.ReadWeather
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.llm.LiteRtLlm
import dev.cairn.agent.shared.llm.ModelFile
import dev.cairn.agent.shared.orchestrator.DeterministicRouter
import dev.cairn.agent.shared.orchestrator.WaterfallOrchestrator
import dev.cairn.agent.shared.ui.LookStore
import dev.cairn.agent.shared.vault.SafVaultGateway
import java.io.File
import kotlin.concurrent.thread

/** Dépendances partagées de l'app, créées au premier usage. */
class CairnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Des milliers de recettes à lire : autant que ce soit fait avant d'ouvrir Coursy.
        thread(name = "livre de recettes") { prepareRecipes() }
    }

    val database by lazy { CairnDatabase.get(this) }

    val looks by lazy { LookStore(this) }
    val weather by lazy { ReadWeather(this) }

    val vault by lazy { SafVaultGateway(this) { Checks.vaultUri(this) } }
    val indexVault by lazy { IndexVaultNotes(vault, database.vaultFtsDao()) }
    val captureNote by lazy { CaptureQuickNote(vault, indexVault) }

    val items by lazy { ItemRepository(database, vault, indexVault, captureNote) }

    val sharing by lazy { ManageSharing(database.sharingDao(), items) }
    val brainstorm by lazy { BrainstormSession(ExtractIdeas(), BrainstormStore(File(noBackupFilesDir, "brainstorm.json"))) }

    internal val home by lazy { ManageHome(File(noBackupFilesDir, "home.json")) }
    internal val misreadings by lazy { Misreadings(File(noBackupFilesDir, "misread.json")) }
    internal val chat by lazy { ChatSession(Understand(), ChatStore(File(noBackupFilesDir, "chat.json")), misreadings, home) }

    private val modelFile by lazy { ModelFile(this) }
    private val llm = lazy { LiteRtLlm(File(cacheDir, "llm")) }
    internal val modelTrial by lazy { ModelTrial(modelFile, llm.value) }
    internal val secondReading by lazy {
        SecondReading(
            chat, modelFile, llm.value, getSharedPreferences("modele", MODE_PRIVATE),
            lowMemory = { ActivityManager.MemoryInfo().also(getSystemService(ActivityManager::class.java)::getMemoryInfo).lowMemory },
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND && llm.isInitialized()) secondReading.free()
    }

    val receipts by lazy { ReadReceipt(this) }
    val kitchen by lazy { ManageKitchen(KitchenStore(File(filesDir, "kitchen.json"))) }

    internal val modules: ManageModules by lazy {
        ManageModules(ModuleStore(File(filesDir, "modules/cards.json").apply { parentFile?.mkdirs() }), onChange = ::scheduleModules)
    }
    internal val online by lazy { SearchOnline() }
    internal val cardPhotos by lazy { CardPhotos(this) }

    internal fun scheduleModules() = ModuleAlarms.schedule(this, modules.state.value.active, notices.rules.value)

    /** Le centre de notifications : quelles apps préviennent, et quand. */
    internal val notices by lazy { ManageNotifications(File(noBackupFilesDir, "notifications.json"), onChange = ::scheduleModules) }

    val calendarEvents by lazy { CalendarEvents(this) }
    val calendarWriter by lazy { AndroidCalendarWriter(this) }
    val confirmCalendarEvent by lazy {
        ConfirmCalendarEvent(database.pendingActionDao()) { calendarWriter.insertEvent(it) != null }
    }
    val parseFrenchEvent by lazy { ParseFrenchEvent() }

    val departures by lazy { ManageDepartures(this, database) }
    val parseDeparture by lazy { ParseDeparture(parseFrenchEvent) }

    internal val saveEntry by lazy { SaveEntry(items, database.pendingActionDao(), departures, sharing, kitchen, modules = modules) }

    /** Chaque domaine ajoute ici sa route, par ordre de priorité. Niveaux 1 et 2 désactivés. */
    val orchestrator by lazy {
        WaterfallOrchestrator(
            DeterministicRouter(
                listOf(
                    CaptureRoute(captureNote),
                    DepartureRoute(parseDeparture, departures),
                    ScheduleEventRoute(parseFrenchEvent, database),
                )
            )
        )
    }
}
