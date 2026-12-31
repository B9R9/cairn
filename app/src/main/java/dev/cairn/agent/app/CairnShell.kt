package dev.cairn.agent.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.cairn.agent.Checks
import dev.cairn.agent.domains.agenda.CalendarEvent
import dev.cairn.agent.domains.agenda.CalendarEventDraft
import dev.cairn.agent.domains.agenda.CalendarEvents
import dev.cairn.agent.domains.apps.AppsScreen
import dev.cairn.agent.domains.apps.CatalogueScreen
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.apps.OpenApp
import dev.cairn.agent.domains.apps.OpenPage
import dev.cairn.agent.domains.brainstorm.BrainstormScreen
import dev.cairn.agent.domains.capture.ReadNoteScreen
import dev.cairn.agent.domains.chat.ChatActions
import dev.cairn.agent.domains.chat.ChatScreen
import dev.cairn.agent.domains.chat.MisreadScreen
import dev.cairn.agent.domains.chat.ModelTrialScreen
import dev.cairn.agent.domains.chat.ProposalStatus
import dev.cairn.agent.domains.chat.Question
import dev.cairn.agent.domains.chat.ReplyVoice
import dev.cairn.agent.domains.chat.agendaText
import dev.cairn.agent.domains.chat.incomplete
import dev.cairn.agent.domains.chat.mealsText
import dev.cairn.agent.domains.chat.shareText
import dev.cairn.agent.domains.chat.shoppingText
import dev.cairn.agent.domains.chat.spokenReply
import dev.cairn.agent.domains.focus.FocusSchedule
import dev.cairn.agent.domains.focus.FocusSettingsScreen
import dev.cairn.agent.domains.focus.RetiredDigest
import dev.cairn.agent.domains.home.HomeScreen
import dev.cairn.agent.domains.home.homeNews
import dev.cairn.agent.domains.items.AgendaScreen
import dev.cairn.agent.domains.items.CalendarView
import dev.cairn.agent.domains.items.DetailActions
import dev.cairn.agent.domains.items.DetailScreen
import dev.cairn.agent.domains.items.EditorScreen
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.FeedActions
import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.NotesScreen
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.domains.items.SaveEntry
import dev.cairn.agent.domains.items.TodayScreen
import dev.cairn.agent.domains.items.VoiceScreen
import dev.cairn.agent.domains.items.buildFeed
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.domains.items.whenLabel
import dev.cairn.agent.domains.kitchen.KitchenScreen
import dev.cairn.agent.domains.modules.Card
import dev.cairn.agent.domains.modules.CardEditor
import dev.cairn.agent.domains.modules.ModuleActions
import dev.cairn.agent.domains.modules.ModuleView
import dev.cairn.agent.domains.modules.MusicModule
import dev.cairn.agent.domains.modules.moduleOf
import dev.cairn.agent.domains.modules.playMusic
import dev.cairn.agent.domains.modules.reminders
import dev.cairn.agent.domains.sharing.ME
import dev.cairn.agent.domains.sharing.PeopleScreen
import dev.cairn.agent.domains.sharing.PersonRole
import dev.cairn.agent.domains.sharing.sharedItems
import dev.cairn.agent.domains.weather.WeatherScreen
import dev.cairn.agent.shared.db.PendingActionStatus
import dev.cairn.agent.shared.db.VaultFtsEntity
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.LocalNow
import dev.cairn.agent.shared.ui.Look
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.launch

private val CHAT_ICON = materialIcon("Cairn.Chat") {
    materialPath { moveTo(4f, 3f); lineTo(20f, 3f); lineTo(20f, 17f); lineTo(9f, 17f); lineTo(4f, 21.5f); close() }
}

private val APPS_ICON = materialIcon("Cairn.Apps") {
    materialPath {
        for (x in listOf(4f, 13f)) for (y in listOf(4f, 13f)) {
            moveTo(x, y); lineTo(x + 7f, y); lineTo(x + 7f, y + 7f); lineTo(x, y + 7f); close()
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    CHAT("Cairn", CHAT_ICON),
    TODAY("Aujourd'hui", Icons.Filled.Home),
    APPS("Apps", APPS_ICON),
    SETTINGS("Réglages", Icons.Filled.Settings),
}

/** Valeurs de `editing` pour une nouvelle entrée ; sinon c'est la clé de l'entrée modifiée. */
private const val NEW = "new"
private const val NEW_CHILD = "new:child:"
/** Suivi du message et du rang de la proposition : « new:chat:12:0 ». */
private const val NEW_CHAT = "new:chat:"

@Composable
internal fun CairnShell(refresh: Int, captureRequest: Int, brainstormRequest: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as CairnApp
    val scope = rememberCoroutineScope()
    val zone = remember(refresh) { ZoneId.systemDefault() }
    // Suit l'horloge : l'app restée ouverte à minuit passe au jour suivant.
    val today = LocalNow.current.atZone(zone).toLocalDate()
    // Un Toast exige le thread principal, alors qu'une écriture en base peut reprendre sur un autre.
    fun toast(message: String) =
        ContextCompat.getMainExecutor(ctx).execute { Toast.makeText(ctx, message, Toast.LENGTH_LONG).show() }

    var tab by rememberSaveable { mutableStateOf(Tab.CHAT) }
    var openApp by rememberSaveable { mutableStateOf<MiniApp?>(null) }
    var catalogue by rememberSaveable { mutableStateOf(false) }
    var openCard by rememberSaveable { mutableStateOf<Long?>(null) }
    /** Avance à chaque « une autre idée ». */
    var turn by rememberSaveable { mutableStateOf(0) }
    val moduleState by app.modules.state.collectAsState()
    var showDiagnostic by rememberSaveable { mutableStateOf(false) }
    var showPeople by rememberSaveable { mutableStateOf(false) }
    var showMisread by rememberSaveable { mutableStateOf(false) }
    var showModel by rememberSaveable { mutableStateOf(false) }
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    var showWeather by rememberSaveable { mutableStateOf(false) }
    val weather by app.weather.state.collectAsState()
    val look by app.looks.look.collectAsState()
    var openPerson by rememberSaveable { mutableStateOf<Long?>(null) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    /** Garde filtres et défilement des onglets pendant qu'une entrée est ouverte. */
    val tabStates = rememberSaveableStateHolder()
    var vaultNote by remember { mutableStateOf<VaultFtsEntity?>(null) }

    var brainstorming by rememberSaveable { mutableStateOf(false) }

    /** Une dictée couperait le micro d'une séance en cours : on rouvre plutôt la séance. */
    val voice = remember { ReplyVoice(ctx) }
    DisposableEffect(voice) { onDispose { voice.release() } }
    var talking by rememberSaveable { mutableStateOf(false) }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        talking = granted
        if (!granted) toast("Autorisation du micro refusée : tu peux écrire.")
    }
    fun speak() {
        tab = Tab.CHAT
        // Le micro entendrait la réponse en cours.
        voice.stop()
        when {
            app.brainstorm.state.value.isActive -> brainstorming = true
            ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> talking = true
            else -> microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Tuile rapide : ouvre le chat à la voix.
    LaunchedEffect(captureRequest) {
        if (captureRequest > 0) {
            // Quitter l'éditeur ici perdrait la saisie en cours.
            if (editing == null) speak() else toast("Termine ta saisie pour parler à Cairn.")
        }
    }
    LaunchedEffect(brainstormRequest) {
        if (brainstormRequest > 0) {
            // Quitter l'éditeur ici perdrait la saisie en cours.
            if (editing == null) brainstorming = true else toast("Termine ta saisie pour voir la séance.")
        }
    }

    var vaultProblem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(refresh) { vaultProblem = app.items.sync() }
    LaunchedEffect(refresh) { FocusSchedule.refreshScreenTime(ctx) }
    LaunchedEffect(Unit) { RetiredDigest.erase(ctx, app.database) }

    var day by rememberSaveable { mutableStateOf(today) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var agenda by remember { mutableStateOf(emptyList<CalendarEvent>()) }
    var agendaVersion by remember { mutableStateOf(0) }
    var agendaList by rememberSaveable { mutableStateOf(true) }
    var agendaMonths by rememberSaveable { mutableStateOf(3) }
    /** Les événements de la liste de l'app Agenda, bien au-delà du mois affiché. */
    var upcoming by remember { mutableStateOf(emptyList<CalendarEvent>()) }
    val calendarAllowed = remember(refresh, agendaVersion) { app.calendarEvents.allowed() }
    LaunchedEffect(refresh, agendaVersion, month) {
        agenda = app.calendarEvents.between(
            minOf(today, month.atDay(1).minusDays(6)), maxOf(today, month.atEndOfMonth().plusDays(6)), zone,
        )
    }

    LaunchedEffect(refresh, agendaVersion, agendaMonths, openApp) {
        if (openApp == MiniApp.AGENDA) upcoming = app.calendarEvents.between(today, today.plusMonths(agendaMonths.toLong()), zone)
    }

    // null tant que la base n'a pas répondu : l'écran ne doit pas annoncer une journée vide.
    val ownItems by remember { app.items.observeAll() }.collectAsState(initial = null)
    val people by app.sharing.people.collectAsState(initial = null)
    val links by app.sharing.links.collectAsState(initial = null)
    // Modifier un item dont les personnes ne sont pas encore lues les effacerait.
    val items = ownItems.takeIf { people != null && links != null }
    val pending by remember { app.database.pendingActionDao().observeByStatus(PendingActionStatus.PENDING) }
        .collectAsState(initial = emptyList())
    val departures by remember { app.database.departurePlanDao().observeActive() }
        .collectAsState(initial = emptyList())
    val feed = remember(items, pending, departures, agenda, people, links, moduleState, today) {
        buildFeed(items.orEmpty(), pending, departures, agenda, people.orEmpty(), links.orEmpty(), reminders(moduleState.active, today, zone))
    }

    val agendaFeed = remember(feed, upcoming) { feed.filter { it !is FeedEntry.Event } + upcoming.map { FeedEntry.Event(it) } }

    fun confirmEvent(actionId: Long, draft: CalendarEventDraft) {
        scope.launch {
            val problem = app.confirmCalendarEvent.confirm(actionId, draft)
            if (problem == null) agendaVersion++ else toast(problem)
        }
    }

    /** Rendez-vous validés avant que l'accès à l'agenda soit accordé. */
    var awaitingPermission by remember { mutableStateOf(emptyList<Pair<Long, CalendarEventDraft>>()) }
    val calendarPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val events = awaitingPermission
        awaitingPermission = emptyList()
        agendaVersion++
        when {
            granted.isEmpty() || granted.values.any { !it } -> toast(
                if (events.isNotEmpty()) "Accès à l'agenda refusé : le rendez-vous reste à valider dans Aujourd'hui."
                else "Accès à l'agenda refusé. Tu peux l'accorder dans les paramètres Android de Cairn."
            )
            else -> events.forEach { (id, draft) -> confirmEvent(id, draft) }
        }
    }
    fun validate(actionId: Long, draft: CalendarEventDraft) {
        if (app.calendarEvents.allowed()) confirmEvent(actionId, draft)
        else {
            val asking = awaitingPermission.isNotEmpty()
            awaitingPermission = awaitingPermission + (actionId to draft)
            if (!asking) calendarPermission.launch(CalendarEvents.PERMISSIONS)
        }
    }

    fun openInObsidian(file: String) = ctx.open(
        QuickLink("Obsidian", "obsidian://open?vault=${Uri.encode(Checks.vaultName(ctx).orEmpty())}&file=${Uri.encode(file)}")
    )

    val listActions = FeedActions(
        open = { if (it is FeedEntry.Reminder) { tab = Tab.APPS; openApp = moduleOf(it.card)?.app; openCard = it.card.id } else openKey = it.key },
        setDone = { item, done -> 
            scope.launch {
                app.items.setDone(item.id, done)?.let { toast("Prochaine fois : ${whenLabel(it, item.dueHasTime, today, zone)}") }
            }
        },
        validate = { validate(it.actionId, it.draft) },
        check = { app.modules.check(it, today); app.modules.message.value?.let { done -> toast(done.text) }; app.modules.dismiss() },
    )
    val opened = openKey?.let { key -> feed.find { it.key == key } ?: agendaFeed.find { it.key == key } }

    if (brainstorming) {
        BrainstormScreen(app.brainstorm, app.items, app.kitchen, onClose = { brainstorming = false })
        return
    }

    /** Enregistre une nouvelle entrée ou une modification. Renvoie un message d'erreur, ou null. */
    suspend fun store(form: EntryForm, target: FeedEntry?, parentId: Long?, roles: Map<Long, PersonRole>): String? {
        val result = app.saveEntry.save(form, target, parentId, zone, roles)
        if (result is SaveEntry.Result.Failed) return result.message
        if (result is SaveEntry.Result.ToConfirm) validate(result.actionId, form.draft(zone))
        if (form.kind == EntryKind.DEPARTURE && !app.departures.remindersAreExact) {
            toast("Rappels approximatifs : autorise les alarmes exactes dans Diagnostic système.")
        }
        return null
    }

    val chat by app.chat.messages.collectAsState()
    val rereading by app.secondReading.reading.collectAsState()
    val misreadings by app.misreadings.all.collectAsState()
    val kitchen by app.kitchen.state.collectAsState()
    val devices by app.home.devices.collectAsState()
    val kitchenNow = kitchen
    val online by app.online.state.collectAsState()
    val moduleView = remember(moduleState, turn, kitchen, weather, feed, today, online) {
        ModuleView(
            moduleState.active, LocalDateTime.now(zone), turn, kitchenNow, weather.latest?.takeIf { it.isFresh(System.currentTimeMillis()) },
            busyEvenings(feed, zone), weather.city, online,
        )
    }
    fun play(order: Card) { playMusic(ctx, order)?.let(::toast) }

    fun send(text: String, source: ItemSource) {
        voice.stop()
        scope.launch {
            app.chat.send(text, source, kitchen, app.modules.reader(moduleView.at(LocalDateTime.now(zone)))) { question ->
                when (question) {
                    is Question.Agenda -> {
                        // L'agenda chargé pour les écrans s'arrête au mois affiché.
                        val events = app.calendarEvents.between(question.from, question.to, zone).map { FeedEntry.Event(it) }
                        agendaText(
                            feed.filter { it !is FeedEntry.Event } + events, question.from, question.to, today, zone,
                            app.calendarEvents.allowed(),
                        )
                    }
                    Question.Meals -> mealsText(kitchen, today)
                    Question.Shopping -> shoppingText(kitchen)
                    is Question.Answer -> question.text
                    Question.What -> "Dis-moi quoi, par exemple « note que le code est 4512 » ou « acheter du pain »."
                    Question.Unknown -> "Je ne sais pas encore répondre à ça. Je sais te donner ton programme, tes repas, tes courses et l'état de la maison."
                }
            }
            // À qui parle, Cairn répond à voix haute ; à qui écrit, en silence.
            app.chat.messages.value.lastOrNull()?.takeIf { !it.mine }?.let {
                if (source == ItemSource.VOICE) voice.say(spokenReply(it, kitchen, today))
                app.secondReading.consider(it.id)
            }
        }
    }
    suspend fun addFromChat(message: Long, index: Int) {
        // Sans les personnes connues, celles qui sont citées ne seraient pas reconnues.
        val known = people ?: return
        val form = app.chat.take(message, index) ?: return
        // Un ordre de musique s'exécute, il ne s'enregistre pas.
        if (form.card?.type == MusicModule.ORDER_ID) return play(form.card)
        val problem = form.problem(System.currentTimeMillis(), zone) ?: store(form, null, null, form.roles(known))
        if (problem != null) {
            app.chat.set(message, index, ProposalStatus.PENDING)
            toast(problem)
        }
    }

    if (talking) {
        VoiceScreen(
            onText = {
                // « Terminer » et la fin de la dictée peuvent arriver ensemble.
                if (talking) send(it, ItemSource.VOICE)
                talking = false
            },
            onWrite = { talking = false },
            onClose = { talking = false },
        )
        return
    }

    val edited = editing
    if (edited != null) {
        val target = feed.find { it.key == edited }
        val isNew = edited.startsWith(NEW)
        // Après une rotation, l'entrée modifiée n'est pas encore relue.
        if (!isNew && target == null) {
            if (items != null) LaunchedEffect(edited) { editing = null }
            return
        }
        // Après une rotation, les personnes citées ne sont pas encore reconnues.
        val known = people ?: return
        val parentId = edited.removePrefix(NEW_CHILD).toLongOrNull()
        val proposal = edited.takeIf { it.startsWith(NEW_CHAT) }?.removePrefix(NEW_CHAT)?.split(':')
            ?.let { (message, index) -> message.toLong() to index.toInt() }
        val initial = target?.let { EntryForm.of(it, zone, known) } ?: when {
            parentId != null -> EntryForm(EntryKind.ACTION)
            proposal != null -> app.chat.form(proposal.first, proposal.second) ?: EntryForm()
            tab == Tab.APPS && openApp == MiniApp.AGENDA -> EntryForm(EntryKind.ACTION, date = if (agendaList) today else day)
            else -> EntryForm()
        }
        if (initial.card != null && proposal != null) {
            Surface(Modifier.fillMaxSize()) {
                Box(Modifier.safeDrawingPadding()) {
                    CardEditor(
                        initial.card, today, app.cardPhotos, app.receipts::rows,
                        onSave = { card ->
                            app.modules.add(card, today).also {
                                if (it == null) { editing = null; app.chat.set(proposal.first, proposal.second, ProposalStatus.ADDED, EntryForm.of(card, initial.source)) }
                            }
                        },
                        onClose = { editing = null },
                    )
                }
            }
            return
        }
        EditorScreen(
            initial, isNew, app.parseFrenchEvent, today, zone, known, feed, (target as? FeedEntry.Own)?.item?.id, kitchen,
            onSave = { form, roles ->
                val problem = store(form, target, parentId, roles)
                if (problem == null) {
                    editing = null
                    if (proposal != null) app.chat.set(proposal.first, proposal.second, ProposalStatus.ADDED, form)
                    else if (form.kind.kitchen != null) toast("Ajouté à Coursy.")
                }
                problem
            },
            onClose = { editing = null },
        )
        return
    }

    if (opened != null) {
        key(opened.key) {
            DetailScreen(
                opened, feed, today, zone, listActions,
                DetailActions(
                    back = { openKey = null },
                    edit = { editing = opened.key },
                    delete = {
                        scope.launch {
                            val problem = app.saveEntry.delete(opened)
                            if (problem == null) openKey = null else toast(problem)
                        }
                    },
                    addAction = { (opened as? FeedEntry.Own)?.let { editing = NEW_CHILD + it.item.id } },
                    openInObsidian = { uri -> openInObsidian(Uri.decode(uri).substringAfterLast('/')) },
                    sendToKitchen = { to ->
                        (opened as? FeedEntry.Own)?.item?.let { item ->
                            val day = item.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                            toast(app.kitchen.addNote(to, item.title + "\n" + item.details, day) ?: "Ajouté à Coursy.")
                        }
                    },
                    respond = { response ->
                        (opened as? FeedEntry.Own)?.let { scope.launch { app.sharing.respond(it.item.id, ME, response) } }
                    },
                    check = { plan, label, checked -> scope.launch { app.departures.setChecked(plan.id, label, checked) } },
                ),
            )
        }
        return
    }

    vaultNote?.let { note ->
        BackHandler { vaultNote = null }
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.safeDrawingPadding()) {
                ReadNoteScreen(note, app.vault, onBack = { vaultNote = null }, openInObsidian = ::openInObsidian)
            }
        }
        return
    }

    Scaffold(
        bottomBar = {
            TabBar {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry,
                        onClick = { tab = entry; openApp = null; openCard = null; catalogue = false; showDiagnostic = false; showPeople = false; showMisread = false; showModel = false; showAppearance = false; showWeather = false; openPerson = null },
                        colors = tabColors(),
                        icon = { Icon(entry.icon, contentDescription = null) },
                        label = { Text(entry.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            // Coursy a son propre champ de saisie en bas.
            if (tab == Tab.TODAY || (tab == Tab.APPS && (openApp == MiniApp.NOTES || openApp == MiniApp.AGENDA))) {
                AddButton(onSpeak = ::speak, onWrite = { editing = NEW }, onBrainstorm = { brainstorming = true })
            }
        },
    ) { padding ->
        // Le paysage du chat et d'Aujourd'hui monte jusque sous la barre d'état : leur en-tête gère cette marge.
        val inner = if (tab == Tab.CHAT || tab == Tab.TODAY) PaddingValues(bottom = padding.calculateBottomPadding()) else padding
        Box(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner)) {
            tabStates.SaveableStateProvider(tab.name + openApp?.name.orEmpty()) {
                when {
                    tab == Tab.CHAT -> ChatScreen(
                        chat, rereading, misreadings.map { it.id }.toSet(), kitchen, today, zone,
                        ChatActions(
                            send = { send(it, ItemSource.MANUAL) },
                            speak = ::speak,
                            brainstorm = { voice.stop(); brainstorming = true },
                            add = { message, index -> scope.launch { addFromChat(message, index) } },
                            addAll = { message ->
                                scope.launch {
                                    message.proposals.forEachIndexed { i, it -> if (!it.form.incomplete) addFromChat(message.id, i) }
                                }
                            },
                            edit = { message, index -> editing = "$NEW_CHAT$message:$index" },
                            drop = { message, index -> app.chat.set(message, index, ProposalStatus.DROPPED) },
                            openApp = { tab = Tab.APPS; openCard = null; openApp = it },
                            clear = app.chat::clear,
                            misread = { if (!app.chat.reportMisread(it)) toast("Phrase non enregistrée.") },
                            undoMisread = { app.misreadings.remove(it) },
                        ),
                    )
                    tab == Tab.APPS && openApp == null && catalogue -> {
                        BackHandler { catalogue = false }
                        OpenPage("Ajouter des apps", { catalogue = false }) { CatalogueScreen(moduleState.apps, app.modules::enable) }
                    }
                    tab == Tab.APPS && openApp == null -> AppsScreen(
                        appNews(feed, kitchen, LocalNow.current.toEpochMilli(), today, zone) + moduleNews(moduleState, moduleView) + (MiniApp.HOME to homeNews(devices)), moduleState.apps,
                        onCatalogue = { catalogue = true },
                    ) { openApp = it }
                    tab == Tab.APPS && openApp?.core == false -> {
                        val back = { openApp = null; openCard = null; app.modules.dismiss() }
                        BackHandler(onBack = back)
                        OpenApp(openApp!!, back) {
                            ModuleTab(app, openApp!!, moduleView, openCard, { openCard = it }, { turn++ }, ModuleActions(::speak, voice::say, ::play, { ask -> scope.launch { app.online.search(ask) } }, app.online::more))
                        }
                    }
                    tab == Tab.APPS && openApp == MiniApp.KITCHEN -> {
                        BackHandler { openApp = null }
                        OpenApp(MiniApp.KITCHEN, { openApp = null }) {
                            KitchenScreen(
                                app.kitchen, app.receipts, microphoneBusy = { app.brainstorm.state.value.isActive }, toast = ::toast,
                            )
                        }
                    }
                    tab == Tab.APPS && openApp == MiniApp.HOME -> {
                        BackHandler { openApp = null }
                        OpenApp(MiniApp.HOME, { openApp = null }) { HomeScreen(app.home) }
                    }
                    tab == Tab.APPS && openApp == MiniApp.NOTIFICATIONS -> {
                        BackHandler { openApp = null }
                        OpenApp(MiniApp.NOTIFICATIONS, { openApp = null }) {
                            NoticesTab(app, moduleState, LocalDateTime.now(zone), refresh) { target, card -> openApp = target; openCard = card }
                        }
                    }
                    tab != Tab.SETTINGS && items == null -> Unit
                    tab == Tab.TODAY -> TodayScreen(
                        feed, today, zone, rememberLazyListState(), calendarAllowed,
                        onAllowCalendar = { calendarPermission.launch(CalendarEvents.PERMISSIONS) }, listActions,
                        weather.latest?.takeIf { it.isFresh(LocalNow.current.toEpochMilli()) }?.summary(),
                    )
                    tab == Tab.APPS -> {
                        BackHandler { openApp = null }
                        OpenApp(openApp!!, { openApp = null }) {
                            if (openApp == MiniApp.AGENDA) AgendaScreen(
                                if (agendaList) agendaFeed else feed, today, zone,
                                CalendarView(
                                    month, day, calendarAllowed,
                                    onMonth = { month = it },
                                    onDay = { day = it; month = YearMonth.from(it) },
                                    onAllow = { calendarPermission.launch(CalendarEvents.PERMISSIONS) },
                                    list = agendaList, onList = { agendaList = it },
                                    until = today.plusMonths(agendaMonths.toLong()), onMore = { agendaMonths += 3 },
                                ),
                                listActions,
                            ) else NotesScreen(
                                feed, today, zone, rememberLazyListState(), vaultProblem,
                                app.database.vaultFtsDao()::search, { vaultNote = it }, listActions,
                            )
                        }
                    }
                    showDiagnostic -> {
                        BackHandler { showDiagnostic = false }
                        // key(refresh) force une relecture de tous les états au retour dans l'app.
                        key(refresh) { DiagnosticScreen(onChanged) }
                    }
                    showPeople -> PeopleScreen(
                        people.orEmpty(), sharedItems(items.orEmpty(), links.orEmpty()), app.sharing, today, zone,
                        onReceive = { from, text, role ->
                            val kind = if (role == PersonRole.NEEDED) EntryKind.ACTION else EntryKind.NOTE
                            val written = EntryForm(kind).withText(text, ItemSource.MANUAL)
                            val draft = runCatching { app.parseFrenchEvent.parse(written.title) }.getOrNull()
                            val form = (draft?.let { written.withDetected(it, zone) } ?: written).copy(kind = kind)
                            app.sharing.receive(from, form.newItem(null, zone), role)
                        },
                        openId = openPerson,
                        onOpen = { openPerson = it },
                        onBack = { showPeople = false },
                    )
                    showMisread -> MisreadScreen(
                        misreadings,
                        onShare = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(misreadings))
                            ctx.open(Intent.createChooser(send, null))
                        },
                        onRemove = { app.misreadings.remove(it) },
                        onBack = { showMisread = false },
                    )
                    showModel -> ModelTrialScreen(
                        app.modelTrial, app.secondReading, misreadings.map { it.phrase },
                        onShare = { text ->
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                            ctx.open(Intent.createChooser(send, null))
                        },
                        onBack = { showModel = false },
                    )
                    showWeather -> WeatherScreen(app.weather, onBack = { showWeather = false })
                    showAppearance -> AppearanceScreen(look, app.looks::choose, onBack = { showAppearance = false })
                    else -> SettingsTab(
                        look, onAppearance = { showAppearance = true }, misreadings.size, onDiagnostic = { showDiagnostic = true }, onPeople = { showPeople = true },
                        onMisread = { showMisread = true }, onModel = { showModel = true }, city = weather.city?.name, onWeather = { showWeather = true },
                    )
                }
            }
        }
    }
}

/** Aube : une barre pleine largeur. Galets : un galet foncé posé au-dessus du bord. */
@Composable
private fun TabBar(tabs: @Composable RowScope.() -> Unit) {
    if (LocalLook.current == Look.DAWN) NavigationBar(content = tabs)
    else Box(Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
        NavigationBar(
            Modifier.clip(RoundedCornerShape(36.dp)), containerColor = MaterialTheme.colorScheme.primary,
            windowInsets = WindowInsets(0), content = tabs,
        )
    }
}

@Composable
private fun tabColors(): NavigationBarItemColors {
    if (LocalLook.current == Look.DAWN) return NavigationBarItemDefaults.colors()
    val quiet = Color(0xFFDCE9DF)
    return NavigationBarItemDefaults.colors(
        selectedTextColor = Color.White, unselectedIconColor = quiet, unselectedTextColor = quiet,
    )
}

@Composable
private fun AddButton(onSpeak: () -> Unit, onWrite: () -> Unit, onBrainstorm: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FloatingActionButton({ expanded = true }) { Icon(Icons.Filled.Add, "Ajouter") }
        DropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem({ Text("Parler") }, { expanded = false; onSpeak() })
            DropdownMenuItem({ Text("Écrire") }, { expanded = false; onWrite() })
            DropdownMenuItem({ Text("Brainstorming") }, { expanded = false; onBrainstorm() })
        }
    }
}

@Composable
private fun SettingsTab(
    look: Look, onAppearance: () -> Unit, misread: Int, onDiagnostic: () -> Unit, onPeople: () -> Unit, onMisread: () -> Unit,
    onModel: () -> Unit,
    city: String?, onWeather: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as CairnApp
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Réglages", style = MaterialTheme.typography.headlineLarge)
        ListItem(
            headlineContent = { Text("Personnes et partage") },
            supportingContent = { Text("Qui est concerné, qui doit répondre, connexion simulée") },
            modifier = Modifier.clickable(onClick = onPeople),
        )
        ListItem(
            headlineContent = { Text("Phrases mal comprises") },
            supportingContent = { Text(if (misread == 0) "Celles que tu signales dans le chat" else "$misread à relire ou à partager") },
            modifier = Modifier.clickable(onClick = onMisread),
        )
        ListItem(
            headlineContent = { Text("Modèle local") },
            supportingContent = { Text("Un LLM sur le téléphone, qui aide le chat") },
            modifier = Modifier.clickable(onClick = onModel),
        )
        ListItem(
            headlineContent = { Text("Diagnostic système") },
            supportingContent = { Text("Permissions, alarme, vault, temps d'écran") },
            modifier = Modifier.clickable(onClick = onDiagnostic),
        )
        ListItem(
            headlineContent = { Text("Apparence") },
            supportingContent = { Text("Thème ${look.label}") },
            modifier = Modifier.clickable(onClick = onAppearance),
        )
        ListItem(
            headlineContent = { Text("Météo") },
            supportingContent = { Text(city ?: "Choisis ta ville pour voir le temps qu'il fait") },
            modifier = Modifier.clickable(onClick = onWeather),
        )
        FocusSettingsScreen(app.database)
    }
}
