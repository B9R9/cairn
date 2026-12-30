package dev.cairn.agent.app

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.cairn.agent.Checks
import dev.cairn.agent.domains.agenda.CalendarEvent
import dev.cairn.agent.domains.agenda.CalendarEventDraft
import dev.cairn.agent.domains.agenda.CalendarEvents
import dev.cairn.agent.domains.brainstorm.BrainstormScreen
import dev.cairn.agent.domains.capture.ReadNoteScreen
import dev.cairn.agent.domains.focus.FocusDashboardCard
import dev.cairn.agent.domains.focus.FocusNotifications
import dev.cairn.agent.domains.focus.FocusSchedule
import dev.cairn.agent.domains.focus.FocusSettingsScreen
import dev.cairn.agent.domains.items.AllScreen
import dev.cairn.agent.domains.items.CalendarView
import dev.cairn.agent.domains.items.DetailActions
import dev.cairn.agent.domains.items.DetailScreen
import dev.cairn.agent.domains.items.EditorScreen
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.FeedActions
import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.domains.items.SaveEntry
import dev.cairn.agent.domains.items.TodayScreen
import dev.cairn.agent.domains.items.buildFeed
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.domains.kitchen.KitchenScreen
import dev.cairn.agent.domains.sharing.ME
import dev.cairn.agent.domains.sharing.PeopleScreen
import dev.cairn.agent.domains.sharing.PersonRole
import dev.cairn.agent.domains.sharing.sharedItems
import dev.cairn.agent.shared.db.PendingActionStatus
import dev.cairn.agent.shared.db.VaultFtsEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Aujourd'hui", Icons.Filled.Home),
    ALL("Tout", Icons.AutoMirrored.Filled.List),
    KITCHEN("Coursy", Icons.Filled.ShoppingCart),
    SETTINGS("Réglages", Icons.Filled.Settings),
}

/** Valeurs de `editing` pour une nouvelle entrée ; sinon c'est la clé de l'entrée modifiée. */
private const val NEW = "new"
private const val NEW_VOICE = "new:voice"
private const val NEW_CHILD = "new:child:"

@Composable
internal fun CairnShell(refresh: Int, captureRequest: Int, brainstormRequest: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as CairnApp
    val scope = rememberCoroutineScope()
    val zone = remember(refresh) { ZoneId.systemDefault() }
    val today = remember(refresh) { LocalDate.now(zone) }
    // Un Toast exige le thread principal, alors qu'une écriture en base peut reprendre sur un autre.
    fun toast(message: String) =
        ContextCompat.getMainExecutor(ctx).execute { Toast.makeText(ctx, message, Toast.LENGTH_LONG).show() }

    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var showDiagnostic by rememberSaveable { mutableStateOf(false) }
    var showPeople by rememberSaveable { mutableStateOf(false) }
    var openPerson by rememberSaveable { mutableStateOf<Long?>(null) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    /** Garde filtres et défilement des onglets pendant qu'une entrée est ouverte. */
    val tabStates = rememberSaveableStateHolder()
    var vaultNote by remember { mutableStateOf<VaultFtsEntity?>(null) }

    var brainstorming by rememberSaveable { mutableStateOf(false) }

    /** Une dictée couperait le micro d'une séance en cours : on rouvre plutôt la séance. */
    fun speak() {
        if (app.brainstorm.state.value.isActive) brainstorming = true else editing = NEW_VOICE
    }

    // Tuile rapide : ouvre la prise de note à la voix.
    LaunchedEffect(captureRequest) {
        if (captureRequest > 0) speak()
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

    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var day by rememberSaveable { mutableStateOf(today) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var agenda by remember { mutableStateOf(emptyList<CalendarEvent>()) }
    var agendaVersion by remember { mutableStateOf(0) }
    val calendarAllowed = remember(refresh, agendaVersion) { app.calendarEvents.allowed() }
    LaunchedEffect(refresh, agendaVersion, month) {
        agenda = app.calendarEvents.between(
            minOf(today, month.atDay(1).minusDays(6)), maxOf(today, month.atEndOfMonth().plusDays(6)), zone,
        )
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
    val feed = remember(items, pending, departures, agenda, people, links) {
        buildFeed(items.orEmpty(), pending, departures, agenda, people.orEmpty(), links.orEmpty())
    }

    fun confirmEvent(actionId: Long, draft: CalendarEventDraft) {
        scope.launch {
            val problem = app.confirmCalendarEvent.confirm(actionId, draft)
            if (problem == null) agendaVersion++ else toast(problem)
        }
    }

    /** Rendez-vous validé avant que l'accès à l'agenda soit accordé. */
    var awaitingPermission by remember { mutableStateOf<Pair<Long, CalendarEventDraft>?>(null) }
    val calendarPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val event = awaitingPermission
        awaitingPermission = null
        agendaVersion++
        when {
            granted.isEmpty() || granted.values.any { !it } -> toast(
                if (event != null) "Accès à l'agenda refusé : le rendez-vous reste à valider."
                else "Accès à l'agenda refusé. Tu peux l'accorder dans les paramètres Android de Cairn."
            )
            event != null -> confirmEvent(event.first, event.second)
        }
    }
    fun validate(actionId: Long, draft: CalendarEventDraft) {
        if (app.calendarEvents.allowed()) confirmEvent(actionId, draft)
        else {
            awaitingPermission = actionId to draft
            calendarPermission.launch(CalendarEvents.PERMISSIONS)
        }
    }

    fun openInObsidian(file: String) = ctx.open(
        QuickLink("Obsidian", "obsidian://open?vault=${Uri.encode(Checks.vaultName(ctx).orEmpty())}&file=${Uri.encode(file)}")
    )

    val listActions = FeedActions(
        open = { openKey = it.key },
        setDone = { item, done -> scope.launch { app.items.setDone(item.id, done) } },
        validate = { validate(it.actionId, it.draft) },
    )
    val opened = openKey?.let { key -> feed.find { it.key == key } }

    if (brainstorming) {
        BrainstormScreen(app.brainstorm, app.items, app.kitchen, onClose = { brainstorming = false })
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
        val initial = target?.let { EntryForm.of(it, zone, known) } ?: when {
            parentId != null -> EntryForm(EntryKind.ACTION)
            tab == Tab.ALL && showCalendar -> EntryForm(EntryKind.ACTION, date = day)
            else -> EntryForm()
        }
        EditorScreen(
            initial, isNew, app.parseFrenchEvent, today, zone, startWithVoice = edited == NEW_VOICE,
            known, feed, (target as? FeedEntry.Own)?.item?.id, app.kitchen.state.collectAsState().value,
            onSave = { form, roles ->
                when (val result = app.saveEntry.save(form, target, parentId, zone, roles)) {
                    is SaveEntry.Result.Failed -> result.message
                    else -> {
                        editing = null
                        if (result is SaveEntry.Result.ToConfirm) validate(result.actionId, form.draft(zone))
                        if (form.kind.kitchen != null) toast("Ajouté à Coursy.")
                        if (form.kind == EntryKind.DEPARTURE && !app.departures.remindersAreExact) {
                            toast("Rappels approximatifs : autorise les alarmes exactes dans Diagnostic système.")
                        }
                        null
                    }
                }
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
            NavigationBar {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry,
                        onClick = { tab = entry; showDiagnostic = false; showPeople = false; openPerson = null },
                        icon = { Icon(entry.icon, contentDescription = null) },
                        label = { Text(entry.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            // Coursy a son propre champ de saisie en bas.
            if (tab == Tab.TODAY || tab == Tab.ALL) {
                AddButton(onSpeak = ::speak, onWrite = { editing = NEW }, onBrainstorm = { brainstorming = true })
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            tabStates.SaveableStateProvider(tab.name) {
                when {
                    tab == Tab.KITCHEN -> KitchenScreen(
                        app.kitchen, app.receipts, microphoneBusy = { app.brainstorm.state.value.isActive }, toast = ::toast,
                    )
                    tab != Tab.SETTINGS && items == null -> Unit
                    tab == Tab.TODAY -> TodayScreen(
                        feed, today, zone, rememberLazyListState(), calendarAllowed,
                        onAllowCalendar = { calendarPermission.launch(CalendarEvents.PERMISSIONS) }, listActions,
                    ) {
                        FocusDashboardCard(
                            database = app.database,
                            onReadDigestNow = {
                                if (FocusNotifications.canShow(ctx)) FocusSchedule.digestNow(ctx)
                                else toast("Autorise les notifications de Cairn pour lire le digest.")
                            },
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    tab == Tab.ALL -> AllScreen(
                        feed, today, zone, rememberLazyListState(),
                        CalendarView(
                            showCalendar, month, day, calendarAllowed,
                            show = { showCalendar = it },
                            onMonth = { month = it },
                            onDay = { day = it; month = YearMonth.from(it) },
                            onAllow = { calendarPermission.launch(CalendarEvents.PERMISSIONS) },
                        ),
                        vaultProblem, app.database.vaultFtsDao()::search, { vaultNote = it }, listActions,
                    )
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
                    else -> SettingsTab(onDiagnostic = { showDiagnostic = true }, onPeople = { showPeople = true })
                }
            }
        }
    }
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
private fun SettingsTab(onDiagnostic: () -> Unit, onPeople: () -> Unit) {
    val app = LocalContext.current.applicationContext as CairnApp
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Réglages", style = MaterialTheme.typography.headlineSmall)
        ListItem(
            headlineContent = { Text("Personnes et partage") },
            supportingContent = { Text("Qui est concerné, qui doit répondre, connexion simulée") },
            modifier = Modifier.clickable(onClick = onPeople),
        )
        ListItem(
            headlineContent = { Text("Diagnostic système") },
            supportingContent = { Text("Permissions, alarme, vault, notifications, temps d'écran") },
            modifier = Modifier.clickable(onClick = onDiagnostic),
        )
        FocusSettingsScreen(app.database)
    }
}
