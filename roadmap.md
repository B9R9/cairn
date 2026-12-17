# Feuille de Route de Développement — **Cairn**

Ce document est le guide d'exécution du développement de **Cairn** ([spec.md](spec.md)) sur **Nothing Phone (3a) Lite** (Android 15 / API 29–35, Kotlin, Jetpack Compose).  
Il découpe les 4 phases produit en **13 cycles livrables** (`C01` à `C13`), eux-mêmes découpés en **pulses** atomiques compatibles avec les workflows `/wf-feat`, `/wf-cycle` et `/wf-pulse`.

---

## 1. Principes d'architecture & règles d'exécution

### A. Organisation du code par domaines (règle stricte)
Pour permettre l'exécution de pulses en parallèle sans conflit de fichiers et respecter la limite **≤ 350 lignes par fichier** (zéro dossier horizontal fourre-tout `utils/`, `helpers/`, `managers/`), le package `dev.cairn.agent` est organisé **par domaine métier** :

```text
app/src/main/java/dev/cairn/agent/
├── app/                     # CairnApp, MainActivity, navigation Compose, écran Diagnostic
├── shared/                  # Uniquement transverse à 3+ domaines :
│   ├── db/                  # CairnDatabase (Room), migrations
│   ├── orchestrator/        # WaterfallOrchestrator, DeterministicRouter, contrats Route
│   ├── vault/               # Accès bas niveau SAF (DocumentFile) & écriture atomique Markdown
│   └── llm/                 # Pont JNI llama.cpp, LlmLifecycleController, JsonContractValidator
└── domains/
    ├── capture/             # Capture voix/texte/presse-papiers, CairnQuickTileService, FTS5
    ├── agenda/              # Parseur dates FR, CalendarContract, validation événements
    ├── focus/               # CairnNotifListener, DigestWorker, UsageStats, challenge écran
    ├── departure/           # Séquences T-60/T-30/T-10, AlarmManager, TTS ducking, checklists
    ├── sport/               # Routines, sorties gravel, streaks, journal quotidien Obsidian
    ├── kitchen/             # Placards, recettes aliment pivot, liste de courses, Accessibility panier
    ├── ocr/                 # CameraX + ML Kit local, parsing tickets/reçus, export CSV/Obsidian
    ├── mail/                # Connecteur IMAP lecture seule, extraction 2FA/colis, recherche Web OkHttp
    └── media/               # Pilotage Deezer (MediaSession / Deep Links), capteurs Bluetooth/Wi-Fi
```

Les tests unitaires suivent **exactement la même arborescence** sous `app/src/test/java/dev/cairn/agent/domains/<domaine>/`.

### B. Règles d'un Cycle et de ses Pulses
1. **Un Cycle = un APK livrable et testable seul** (`./gradlew testDebugUnitTest assembleDebug`), livré sur sa branche via `ship.sh`.
2. **Une Pulse = 1 à 3 fichiers cohérents**, rattachée à une **vague** (`Vague 1`, `Vague 2`…) : les pulses d'une même vague ont des **fichiers strictement disjoints** et peuvent tourner en parallèle.
3. **Pulse de Tests obligatoire** : le dernier jalon de **chaque cycle** est une pulse dédiée exclusivement aux tests (unitaires JVM, Robolectric, Room en mémoire, cas limites et dégradés) qui verrouille le cycle avant audit et merge.
4. **Invariants matériels & sécurité** :
   - **0 Mo RAM LLM au repos** : le Niveau 0 déterministe traite 100 % des commandes courantes en ~0 ms.
   - **Garde-fous durs** : jamais d'envoi automatique d'e-mail, jamais de validation de paiement dans l'automatisation panier, jamais de suppression irréversible.

---

## 2. Vue d'ensemble & graphe de dépendances des cycles

- **Acquis `C00` (`0.1.0-diag`, validé sur appareil)** : permissions Nothing OS, alarme exacte `setExactAndAllowWhileIdle` (10 min) + `TextToSpeech` avec ducking audio, accès SAF `00 - Inbox/`, `NotificationListenerService`, `UsageStatsManager`, CI GitHub Actions (`cairn-debug.apk`).

```mermaid
flowchart TD
    C00["C00 — Diagnostic matériel (Validé)"] --> C01["C01 — Socle Room, FTS5 & WaterfallOrchestrator"]

    %% Phase 1
    C01 --> C02["C02 — Vault Obsidian SAF, FTS5 & Capture Rapide"]
    C01 --> C03["C03 — Agenda Déterministe & Pending Actions"]

    %% Phase 2
    C01 --> C05["C05 — Départs Orchestrés T-60/T-30/T-10 & TTS"]
    C02 --> C04["C04 — Digest Notifications & Challenge Temps d'Écran"]
    C02 --> C06["C06 — Sport, Gravel & Journal Quotidien"]
    C04 --> C06

    %% Phase 3
    C02 --> C07["C07 — Placards, Menu Pivot & Liste de Courses"]
    C03 --> C08["C08 — OCR Local ML Kit (Tickets & Placards)"]
    C07 --> C08
    C03 --> C09["C09 — Mails & Messages, Traduction & Recherche Web"]
    C06 --> C09
    C07 --> C10["C10 — Automatisation Panier (Accessibility)"]

    %% Phase 4
    C01 --> C11["C11 — Moteur LLM Local (llama.cpp JNI & Lifecycle 45s)"]
    C06 --> C12["C12 — Contrats JSON (8 outils) & Enrichissement Niveau 1"]
    C07 --> C12
    C09 --> C12
    C11 --> C12
    C05 --> C13["C13 — Pilotage Deezer, Routines Contextuelles & Polissage"]
    C12 --> C13
```

---

## Phase 1 — Socle & Deuxième Cerveau

### Cycle `C01` — Socle Gradle, Base Room & Orchestrateur Déterministe
* **Dépendances :** `C00`
* **Objectif livrable :** Poser la structure par domaines, intégrer Room + KSP + FTS5 + WorkManager + outillage de tests JVM/Robolectric en CI, créer `CairnDatabase` (`pending_actions`, `vault_fts`) et le routeur en cascade `WaterfallOrchestrator` (Niveau 0 opérationnel, Niveaux 1/2 en interfaces).
* **Contrats figés :**
  * `WaterfallOrchestrator.execute(input: UserInput): CairnResult`
  * `DeterministicRoute { fun match(input: String): RouteMatch?; suspend fun run(match: RouteMatch): CairnResult }`
  * Tables Room : `pending_actions` (`MAIL_DRAFT` | `CALENDAR_EVENT` | `RECEIPT_ENTRY`) et table virtuelle FTS4/FTS5 `vault_fts`.
* **Points critiques :** Compatibilité KSP avec Kotlin/AGP courant ; activation de `./gradlew testDebugUnitTest` dans `.github/workflows/build-apk.yml` ; conservation de l'écran de diagnostic existant dans les réglages.
* **Pulses :**
  * `C01-P1` *(Vague 1)* — **Outillage Gradle & CI Tests** : ajout de KSP, Room, Coroutines, WorkManager, JUnit4, Robolectric, `kotlinx-coroutines-test` dans `build.gradle.kts` ; ajout de l'étape `testDebugUnitTest` dans `build-apk.yml`.
  * `C01-P2` *(Vague 2)* — **Base `CairnDatabase` initiale** : création de `CairnDatabase` (`cairn_local.db`), `PendingActionEntity`/`PendingActionDao` et index plein texte `VaultFtsEntity`/`VaultFtsDao`.
  * `C01-P3` *(Vague 2, parallèle)* — **Orchestrateur en cascade** : implémentation de `DeterministicRouter`, `WaterfallOrchestrator` et des contrats `LlmEnginePort` / `RemoteFallbackPort` (désactivés par défaut, 0 Mo RAM).
  * `C01-P4` *(Vague 3)* — **Shell applicatif Compose** : création de `CairnApp`, navigation inférieure sobre (Dashboard, Capture, Réglages) et déplacement propre de l'outil de diagnostic `C00` dans un sous-écran Réglages.
  * `C01-P5` *(Vague 4 — **Pulse Tests**)* — **Tests du socle** : tests Room en mémoire (`PendingActionDao`, requêtes `MATCH` sur `vault_fts` avec accents FR), tests unitaires de `WaterfallOrchestrator` (priorité déterministe, entrée vide, absence de moteur LLM chargé, propagation d'erreurs).

---

### Cycle `C02` — Deuxième Cerveau Obsidian (SAF, FTS5 & Capture Rapide)
* **Dépendances :** `C01`
* **Objectif livrable :** Gérer toute l'arborescence Obsidian via SAF sans conflit d'édition, indexer les notes dans `vault_fts`, et permettre la capture rapide (texte, voix `SpeechRecognizer`, presse-papiers) depuis l'app et via la tuile rapide Android `CairnQuickTileService`.
* **Contrats figés :**
  * Arborescence normalisée : `00 - Inbox/`, `01 - Journal/`, `02 - Sport & Gravel/`, `03 - Finances & Reçus/`, `04 - Références/`, `05 - Cuisine & Courses/`.
  * Format Inbox anti-collision : `YYYY-MM-DD_HHmmss - Cairn.md` (avec suffixe `-2` si même seconde) + frontmatter YAML minimal (`created`, `source`, `tags`).
* **Points critiques :** Perte ou révocation de l'URI SAF `takePersistableUriPermission` ; latence SAF `DocumentFile` sur gros dossiers (indexation FTS5 incrémentale sur `lastModified`) ; restriction Android 10+ de lecture du presse-papiers en arrière-plan (lecture au focus de l'activité ouverte par la tuile).
* **Pulses :**
  * `C02-P1` *(Vague 1)* — **Écriture SAF & Templates Markdown** : création des 6 dossiers du vault, écriture atomique horodatée dans `00 - Inbox/` et générateurs de frontmatter YAML sobres.
  * `C02-P2` *(Vague 2)* — **Indexation incrémentale `vault_fts`** : synchronisation des fichiers `.md` modifiés vers `VaultFtsDao` et barre de recherche locale instantanée (< 50 ms, sans LLM).
  * `C02-P3` *(Vague 2, parallèle)* — **Domaine `capture` (Voix, Texte, Presse-papiers)** : wrapper `SpeechRecognizer` français, extraction presse-papiers et route déterministe (`note:`, `inbox:`, ou capture libre) vers `00 - Inbox/`.
  * `C02-P4` *(Vague 3)* — **Tuile rapide `CairnQuickTileService` & UI Capture** : déclaration Manifest de la tuile rapide Android + activité/écran `CaptureScreen` en ouverture instantanée.
  * `C02-P5` *(Vague 4 — **Pulse Tests**)* — **Tests Vault & Capture** : tests anti-collision horodatage (2 notes dans la même seconde), génération YAML avec caractères spéciaux, résilience URI SAF absente/révoquée, indexation incrémentale FTS5 (ajout, mise à jour, suppression), presse-papiers vide ou très volumineux.

---

### Cycle `C03` — Agenda Déterministe & Validation d'Actions (`pending_actions`)
* **Dépendances :** `C01`
* **Objectif livrable :** Parser en déterministe des demandes de rendez-vous en français, insérer directement dans `CalendarContract` (ou proposer une carte de validation en 1 tap dans `pending_actions` en cas d'ambiguïté).
* **Contrats figés :**
  * Payload JSON `CALENDAR_EVENT` dans `pending_actions` aligné sur l'outil §4 : `{ title, start_iso, duration_min, location }`.
* **Points critiques :** Fuseaux horaires locaux (`ZoneId.systemDefault()`), années bissextiles/changements d'heure DST, sélection du bon calendrier primaire en écriture sur Nothing OS / Google Calendar, absence des permissions `READ_CALENDAR` / `WRITE_CALENDAR`.
* **Pulses :**
  * `C03-P1` *(Vague 1)* — **Parseur temporel déterministe FR** : extraction par regex/grammaire légère des dates relatives (`aujourd'hui`, `demain`, jours de la semaine, `JJ/MM`), heures (`14h`, `14h30`, `midi`), durées (`pendant 1h30`) et lieux (`à / chez ...`).
  * `C03-P2` *(Vague 1, parallèle)* — **Connecteur `CalendarContract`** : résolution du calendrier principal, insertion d'événement natif et gestion propre des permissions calendrier.
  * `C03-P3` *(Vague 2)* — **Workflow de validation 1-tap (`PendingActionsCard`)** : composant Dashboard listant les actions `PENDING`, confirmation → exécution `CalendarContract` + passage à `CONFIRMED`, ou rejet.
  * `C03-P4` *(Vague 3 — **Pulse Tests**)* — **Tests Agenda & Actions** : batterie de tests paramétrés sur le parseur FR (horloge injectée fixe, passages de fin de mois/année, changement d'heure été/hiver, requêtes ambiguës basculées en `pending_actions`), mock `ContentResolver` pour `CalendarContract` et refus de permission.

---

## Phase 2 — Temps d'Écran, Notifications, Sport/Gravel & Départs Vocaux

### Cycle `C04` — Filtrage & Digest de Notifications + Challenge Temps d'Écran
* **Dépendances :** `C01`, `C02`
* **Objectif livrable :** Transformer `CairnNotifListener` et `UsageStatsManager` en outils quotidiens de focus : mise en file SQLite des notifications non urgentes pour un digest groupé à heure fixe, et suivi du temps d'écran par application avec messages de challenge factuels.
* **Contrats figés :**
  * Tables Room : `queued_notifications` et `screen_usage_logs` (clé composite `date` + `package_name`).
* **Points critiques :** Ignorer les notifications système permanentes (`FLAG_ONGOING_EVENT`, lecteur média, alarmes Cairn elles-mêmes pour éviter toute boucle infinie !) ; déduplication des notifications de groupe (`FLAG_GROUP_SUMMARY`) ; précision quotidienne de `UsageStatsManager` entre `00:00` et l'heure courante.
* **Pulses :**
  * `C04-P1` *(Vague 1)* — **Schéma Room Focus** : ajout de `QueuedNotificationEntity`/`Dao` et `ScreenUsageLogEntity`/`Dao` dans `CairnDatabase`.
  * `C04-P2` *(Vague 2)* — **Filtrage `CairnNotifListener` & `DigestWorker`** : règles d'exclusion (appels, alarmes, ongoing, auto-exclusion `dev.cairn.agent`), stockage en file et worker de résumé groupé déterministe à heure fixe.
  * `C04-P3` *(Vague 2, parallèle)* — **`ScreenTimeWorker` & Moteur de Challenge** : agrégation quotidienne `UsageStatsManager`, comparaison aux seuils par app et génération de messages sobres orientés faits (sans culpabilisation).
  * `C04-P4` *(Vague 3)* — **UI Focus & Réglages Seuils** : carte Focus sur le Dashboard (top usages + dernier digest) et écran de configuration des seuils/apps filtrées.
  * `C04-P5` *(Vague 4 — **Pulse Tests**)* — **Tests Focus** : non-bouclage sur les notifications émises par `dev.cairn.agent`, filtrage `FLAG_ONGOING_EVENT`, déduplication de rafales de messages identiques, calcul exact du compteur `challenge_triggered_count` (pas de spam répété une fois le seuil franchi) et exécution `WorkManagerTestInitHelper`.

---

### Cycle `C05` — Séquence de Départ Orchestrée & Rappels Vocaux (`T-60`, `T-30`, `T-10`)
* **Dépendances :** `C01`
* **Objectif livrable :** Remplacer l'alarme de test par le planificateur complet de départs (`departure_plans`) : jalons vocaux `T-60`, `T-30`, `T-10` via `AlarmManager.setExactAndAllowWhileIdle()`, checklists contextuelles (`GRAVEL`, `WORK`, `FAMILY`, `GENERAL`), synthèse vocale `TextToSpeech` avec ducking audio, et restauration après redémarrage du téléphone.
* **Contrats figés :**
  * Table Room : `departure_plans` (`context_type`, `departure_time_millis`, `wake_offset_min=60`, `prep_offset_min=30`, `final_offset_min=10`, `checklist_csv`, `active`).
* **Points critiques :** Révocation possible de `SCHEDULE_EXACT_ALARM` (`canScheduleExactAlarms()`) ; perte de toutes les alarmes Android au reboot (`ACTION_BOOT_COMPLETED` indispensable) ; relâchement garanti de `AudioFocusRequest` même si le moteur TTS échoue ou est interrompu ; téléphone verrouillé en Doze mode (`WakeLock` court borné dans le temps).
* **Pulses :**
  * `C05-P1` *(Vague 1)* — **Modèle Room `departure_plans` & Checklists** : entité, DAO et presets de checklists par contexte (ex. `GRAVEL` : bidons, Garmin, kit crevaison, pression pneus, lumière).
  * `C05-P2` *(Vague 2)* — **Planificateur multi-jalons & `BootCompletedReceiver`** : programmation/annulation atomique des `PendingIntent` distincts (`T-60`, `T-30`, `T-10`), saut intelligent des jalons déjà passés, reprogrammation au démarrage Android.
  * `C05-P3` *(Vague 2, parallèle)* — **`VoiceReminderReceiver` & `VoiceSpeakerService` (TTS Ducking)** : service premier plan `FOREGROUND_SERVICE_MEDIA_PLAYBACK` pour l'énoncé vocal français écran verrouillé (faits + éléments restants de la checklist) avec `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` et abandon systématique du focus en fin d'énoncé / timeout.
  * `C05-P4` *(Vague 3)* — **UI Départs** : création rapide d'un départ (heure + contexte), affichage du prochain jalon et cochage en direct de la checklist sur le Dashboard.
  * `C05-P5` *(Vague 4 — **Pulse Tests**)* — **Tests Départs & Audio** : tests Robolectric `ShadowAlarmManager` (création des 3 jalons, départ dans 25 min → seul `T-10` est programmé, annulation supprime bien les 3 `PendingIntent`, restauration `BOOT_COMPLETED`), tests du cycle de vie `AudioFocus` (erreur d'init TTS → abandon du focus et fallback notification).

---

### Cycle `C06` — Sport & Gravel + Journal Quotidien Obsidian
* **Dépendances :** `C02`, `C04`
* **Objectif livrable :** Suivre les routines hebdomadaires et sorties gravel (`sport_routines`), écrire les fiches `02 - Sport & Gravel/`, encourager par les chiffres (régularité, km), et générer chaque soir `01 - Journal/YYYY-MM-DD.md`.
* **Contrats figés :**
  * Table Room : `sport_routines` (`target_per_week`, `completed_this_week`, `current_streak`, `total_km`).
  * Fichiers Obsidian : `02 - Sport & Gravel/Routines.md`, `02 - Sport & Gravel/YYYY-MM-DD - Sortie Gravel.md`, `01 - Journal/YYYY-MM-DD.md`.
* **Points critiques :** Remise à zéro hebdomadaire le lundi (`DayOfWeek.MONDAY`) sans casser `current_streak` si l'objectif de la semaine précédente est atteint ; **idempotence absolue** du journal du soir (si l'utilisateur a déjà écrit dans `YYYY-MM-DD.md`, mettre à jour/ajouter la section `## Bilan Cairn` sans jamais écraser le texte personnel).
* **Pulses :**
  * `C06-P1` *(Vague 1)* — **Domaine `sport` & Room `sport_routines`** : entité, DAO, calcul déterministe des streaks hebdomadaires, cumul kilométrique et route de saisie rapide (`gravel 42km 1h45`).
  * `C06-P2` *(Vague 2)* — **Fiches Obsidian Sport & Encouragements factuels** : écriture de `Routines.md` et des fiches `YYYY-MM-DD - Sortie Gravel.md`, générateur déterministe de messages factuels (`3/3 séances cette semaine, série de 4 semaines, +42 km`).
  * `C06-P3` *(Vague 2, parallèle)* — **`EveningJournalWorker` & `MorningBriefWorker`** : agrégation du temps d'écran (`C04`), des routines sportives et des notes du jour vers `01 - Journal/YYYY-MM-DD.md` avec fusion non destructive.
  * `C06-P4` *(Vague 3)* — **UI Sport & Gravel** : carte Dashboard de progression hebdomadaire (+1 séance en 1 tap, saisie sortie gravel).
  * `C06-P5` *(Vague 4 — **Pulse Tests**)* — **Tests Sport & Journal** : transitions de semaines ISO (objectif atteint → `streak + 1`, objectif manqué → `streak = 0`), parsing de distances/durées décimales, fusion non destructive dans un fichier `YYYY-MM-DD.md` préexistant contenant déjà des notes personnelles.

---

## Phase 3 — Cuisine, Placards, OCR, Mails & Web

### Cycle `C07` — Placards, Menu Semaine (Aliment Pivot) & Liste de Courses
* **Dépendances :** `C01`, `C02`
* **Objectif livrable :** Gérer l'inventaire local `pantry_items`, l'historique `recipes_history` autour d'un aliment pivot, le calcul exact des manques (`besoin - stock`), l'alimentation automatique de `shopping_list` sur seuil critique (`qty <= min_threshold`), et l'export vers `05 - Cuisine & Courses/`.
* **Contrats figés :**
  * Tables Room : `pantry_items` (`FRESH` | `DRY` | `SPICE` | `FROZEN`), `shopping_list` (`TO_BUY` | `ADDED_TO_CART` | `BOUGHT` ; `CRITICAL_STOCK` | `WEEKLY_PLAN` | `MANUAL`), `recipes_history`.
  * Fichiers Obsidian : `05 - Cuisine & Courses/Placard.md`, `Menu Semaine.md`, `Liste de Courses.md`.
* **Points critiques :** Normalisation des noms d'ingrédients et unités (`g`/`kg`, `ml`/`L`, `pièce`) pour éviter les doublons ; opérations de décrémentation transactionnelles (`@Transaction`) bornées à `0` ; non-duplication dans `shopping_list` si un article est déjà en statut `TO_BUY`.
* **Pulses :**
  * `C07-P1` *(Vague 1)* — **Schéma Room Cuisine** : entités et DAOs transactionnels pour `pantry_items`, `shopping_list` et `recipes_history`.
  * `C07-P2` *(Vague 2)* — **Moteur déterministe de stock & anti-gaspi** : conversion d'unités courantes, décrémentation exacte, détection `qty <= min_threshold` → insertion/mise à jour `shopping_list` (`CRITICAL_STOCK`), calcul `besoin - stock` pour un menu pivot et filtrage SQL anti-gaspi (`FRESH` anciens en priorité).
  * `C07-P3` *(Vague 2, parallèle)* — **Synchronisation Obsidian `05 - Cuisine & Courses/`** : génération propre de `Placard.md`, `Menu Semaine.md` et `Liste de Courses.md` groupée par rayon (`aisle`).
  * `C07-P4` *(Vague 3)* — **UI Placard & Courses** : onglet/écran de gestion rapide des stocks (+/-), sélection d'un aliment pivot et liste de courses cochable.
  * `C07-P5` *(Vague 4 — **Pulse Tests**)* — **Tests Stock & Courses** : conversions `kg ↔ g` et `L ↔ ml`, décrémentation sous zéro plafonnée à `0` + déclenchement unique `CRITICAL_STOCK`, fusion des quantités `WEEKLY_PLAN` + `MANUAL` sur un même article `TO_BUY`, rendu Markdown trié par rayon.

---

### Cycle `C08` — OCR Local Google ML Kit (Tickets, Reçus & Scan Placards)
* **Dépendances :** `C02`, `C03`, `C07`
* **Objectif livrable :** Scanner hors-ligne des tickets de caisse, reçus ou étiquettes/produits du placard/frigo via CameraX + Google ML Kit Text Recognition (modèle embarqué), extraire marchand/date/total/articles en déterministe, soumettre à validation via `pending_actions` (`RECEIPT_ENTRY`), puis archiver dans `03 - Finances & Reçus/` et alimenter `pantry_items` (avec suivi optionnel des dates courtes).
* **Contrats figés :**
  * Payload `RECEIPT_ENTRY` dans `pending_actions` : `{ merchant, date_iso, total_cents, currency, items: [{ name, quantity, unit, price_cents, expiry_iso? }] }`.
  * Archivage Obsidian : `03 - Finances & Reçus/YYYY-MM.csv` + fiche `YYYY-MM-DD - <Marchand>.md`.
* **Points critiques :** Utiliser le modèle ML Kit **bundled** (`com.google.mlkit:text-recognition`) pour fonctionner 100 % hors-ligne dès le premier lancement ; montants stockés en centimes entiers (`Long`) pour éviter toute erreur de virgule flottante ; distinction mode « Ticket de caisse » vs mode « Scan placard/frigo » (ajout direct d'ingrédients + DLC/date courte) ; échappement strict RFC 4180 dans le CSV mensuel.
* **Pulses :**
  * `C08-P1` *(Vague 1)* — **Capture photo & Pipeline ML Kit On-Device** : intégration CameraX légère / sélecteur photo (modes Ticket & Placard) + extraction des lignes ordonnées géométriquement (ordonnée Y puis abscisse X pour reconstituer les lignes `article ↔ prix`).
  * `C08-P2` *(Vague 2)* — **Parseur déterministe de tickets FR & étiquettes placard** : détection enseigne, date, ligne `TOTAL` / `CB` (en centimes), lignes articles/quantités et DLC éventuelles → création de `RECEIPT_ENTRY` dans `pending_actions` ou pré-remplissage `pantry_items`.
  * `C08-P3` *(Vague 3)* — **Validation & Export Finances / Placard** : à la validation 1-tap (avec édition rapide possible), ajout atomique dans `03 - Finances & Reçus/YYYY-MM.csv`, création de la fiche `.md` et mise à jour de `pantry_items`.
  * `C08-P4` *(Vague 4 — **Pulse Tests**)* — **Tests OCR & Comptabilité** : corpus de tickets français bruités (`0/O`, virgules/espaces `12, 50 €`, sous-totaux vs total TTC, remises négatives) + étiquettes produits/DLC, reconstitution géométrique de colonnes décalées, intégrité RFC 4180 du CSV mensuel.

---

### Cycle `C09` — Mails & Messages (IMAP, Extractions), Traduction & Recherche Web
* **Dépendances :** `C01`, `C02`, `C03`, `C04`, `C06`
* **Objectif livrable :** Se connecter en IMAP (lecture/brouillons, zéro envoi automatique), filtrer l'urgence et alimenter le bilan quotidien (`01 - Journal/`), extraire en déterministe codes 2FA / numéros de colis / dates sur les mails **et** les messages de notifications, préparer la validation de brouillons (`MAIL_DRAFT`), intégrer l'entrée de traduction via menu partage Android + détection de langue, et fournir la recherche web `OkHttp` cachée en SQLite avec sauvegarde dans `04 - Références/`.
* **Contrats figés :**
  * Payload `MAIL_DRAFT` dans `pending_actions` : `{ mail_id, recipient, subject, option_positive, option_defer, selected_body }`.
* **Points critiques :** **Garde-fou absolu : aucun transport d'envoi SMTP automatique** (création d'un brouillon IMAP `/Drafts` ou ouverture d'Intent `ACTION_SENDTO` uniquement après validation explicite de l'utilisateur) ; stockage des secrets IMAP chiffré via Keystore Android ; timeouts réseau stricts sur `OkHttp` et IMAP pour préserver la batterie.
* **Pulses :**
  * `C09-P1` *(Vague 1)* — **Connecteur IMAP sécurisé, Filtrage d'urgence & Bilan Journal** : configuration compte IMAP chiffrée, récupération des en-têtes/corps récents (taille bornée), scoring déterministe d'urgence et ajout du compteur/récap mails dans `MorningBriefWorker` & `EveningJournalWorker`.
  * `C09-P2` *(Vague 1, parallèle)* — **Recherche Web `OkHttp` + Entrée Traduction & `04 - Références/`** : client HTTP avec cache SQLite (hash requête + TTL), réception menu partage Android (`ACTION_PROCESS_TEXT` / `ACTION_SEND`) avec détection de langue locale, et sauvegarde Markdown des synthèses et traductions conservées dans `04 - Références/`.
  * `C09-P3` *(Vague 2)* — **Extracteurs déterministes (2FA, Colis, Dates) Mails/Messages & Flux `MAIL_DRAFT`** : regex haute précision appliquées aux mails IMAP et messages entrants (`CairnNotifListener`) pour codes OTP/2FA (copie 1-tap), transporteurs (Colissimo, Chronopost, Mondial Relay, DHL…) et dates, plus validation 1-tap de brouillons dans `pending_actions`.
  * `C09-P4` *(Vague 3 — **Pulse Tests**)* — **Tests Mails, Messages & Web** : décodage MIME multipart/quoted-printable/UTF-8, précision des regex 2FA sur mails et SMS/notifications (zéro faux positif sur codes postaux FR, années ou prix), routage `ACTION_PROCESS_TEXT`, expiration TTL du cache SQLite Web, invariant zéro envoi SMTP implicite.

---

### Cycle `C10` — Automatisation Déterministe du Panier (`AccessibilityService`)
* **Dépendances :** `C07`
* **Objectif livrable :** Automatiser la recherche et l'ajout au panier des articles `TO_BUY` de `shopping_list` via `ShoppingCartAccessibilityService`, avec **arrêt verrouillé avant tout paiement** et contrôle permanent de l'utilisateur.
* **Contrats figés :**
  * Machine à états : `IDLE` → `OPEN_SEARCH` → `TYPE_QUERY` → `PICK_FIRST_MATCH` → `CLICK_ADD` → `NEXT_OR_FINISH` → `STOPPED_AT_CART` (ou `ABORTED_BY_GUARD` / `ABORTED_BY_USER`).
* **Points critiques :** **Sécurité critique (`CheckoutGuard`)** : analyse systématique de chaque fenêtre/nœud avant tout clic ; la moindre présence d'un écran ou bouton de paiement/commande (`payer`, `commander`, `valider la commande`, `carte bancaire`, `checkout`, `payment`) stoppe instantanément l'automate et repasse en `ABORTED_BY_GUARD` ; timeout strict par étape (5 s) pour éviter toute boucle infinie si l'UI de l'app tierce change.
* **Pulses :**
  * `C10-P1` *(Vague 1)* — **Machine à états Panier & `CheckoutGuard`** : moteur pur Kotlin découplé d'Android prenant un arbre de nœuds simplifié et retournant l'action suivante ou un arrêt immédiat sur détection de zone de paiement.
  * `C10-P2` *(Vague 2)* — **`ShoppingCartAccessibilityService` & Contrôle d'arrêt** : implémentation du service Android restreint aux packages d'enseignes configurés, notification de progression avec bouton « Stop immédiat » et interruption automatique au moindre geste tactile manuel.
  * `C10-P3` *(Vague 2, parallèle)* — **Synchronisation `shopping_list` & Rapport de panier** : transition `TO_BUY` → `ADDED_TO_CART` après confirmation visuelle d'ajout, marquage des articles introuvables et lancement depuis l'écran Cuisine.
  * `C10-P4` *(Vague 3 — **Pulse Tests**)* — **Tests Sûreté Panier** : tests exhaustifs du `CheckoutGuard` sur des dizaines de variantes FR/EN d'écrans de tunnel d'achat (garantie 0 clic sur un écran de paiement), tests de timeout si un produit est en rupture, arrêt sur action manuelle et transitions de la machine à états.

---

## Phase 4 — LLM Local (`llama.cpp` JNI), Contrats JSON & Pilotage Audio

### Cycle `C11` — Moteur LLM Local (`llama.cpp` JNI ARM64) & Cycle de Vie RAM (45 s)
* **Dépendances :** `C01`
* **Objectif livrable :** Intégrer `llama.cpp` en C++/JNI compilé pour ARM64 (`arm64-v8a`), optimisé pour le MediaTek Dimensity 7300 (CPU 4 threads Cortex-A78, contexte 2048–4096), avec chargement à la demande d'un modèle `.gguf` (`Qwen 2.5 3B` / `Llama 3.2 3B` `Q4_K_M`, ~2 Go) depuis le stockage UFS, déchargement automatique après **45 s d'inactivité**, et client distant optionnel Niveau 2.
* **Contrats figés :**
  * `LlmEnginePort` : `suspend fun generate(prompt: LlmRequest): Result<String>`, `fun unloadNow()`, `val state: StateFlow<LlmState>` (`UNLOADED`, `LOADING`, `READY`, `GENERATING`).
  * Paramètres d'inférence : `threads = 4`, `ctxSize = 2048..4096`, `temp = 0.2f` (JSON strict) ou `0.6f` (texte/coaching), prompt système de référence (`spec.md` §6).
* **Points critiques :** Budget RAM strict sur Nothing Phone (3a) Lite (8 Go totaux, ~3,5–4 Go libres) : vérifier `ActivityManager.MemoryInfo.availMem` avant `loadModel()` ; libérer immédiatement la mémoire native (`llama_free`, `llama_free_model`) après 45 s d'inactivité **ou** dès réception de `onTrimMemory(TRIM_MEMORY_RUNNING_LOW)` ; ne jamais embarquer le fichier `.gguf` de 2 Go dans l'APK (sélection/import sur UFS local).
* **Pulses :**
  * `C11-P1` *(Vague 1)* — **Pont natif CMake / JNI `llama.cpp` (`arm64-v8a`)** : intégration NDK minimale CPU ARM64 (NEON/dotprod), wrapper JNI thread-safe (`loadModel`, `completion`, `abort`, `freeModel`) configuré sur 4 threads.
  * `C11-P2` *(Vague 2)* — **`LlmLifecycleController` & Garde-fou RAM** : mutex d'inférence séquentielle, vérification de la RAM libre avant chargement, chien de garde d'inactivité 45 s (`unloadModel()`), hook `ComponentCallbacks2.onTrimMemory()` et implémentation optionnelle `RemoteFallbackClient` (désactivé par défaut).
  * `C11-P3` *(Vague 3)* — **Écran Réglages LLM & Diagnostic Mémoire** : sélection du fichier `.gguf` sur stockage interne UFS, affichage de l'état (`Déchargé — 0 Mo` / `Chargé`), bouton de déchargement manuel, mini-test de vitesse (`tok/s`) et configuration optionnelle Niveau 2.
  * `C11-P4` *(Vague 4 — **Pulse Tests**)* — **Tests Cycle de vie LLM** : tests avec `TestScope` (horloge virtuelle) et pont JNI simulé vérifiant le déchargement exact à `t = 45 s`, la remise à zéro du timer lors d'un 2e appel à `t = 30 s`, le déchargement immédiat sur `onTrimMemory`, le refus gracieux sans crash OOM quand `availMem < 2.4 Go`, et l'annulation propre d'une génération en cours.

---

### Cycle `C12` — Contrats d'Outils JSON (8 Outils) & Enrichissement Cascade Niveau 1
* **Dépendances :** `C02`, `C03`, `C04`, `C06`, `C07`, `C09`, `C11`
* **Objectif livrable :** Connecter le LLM local Niveau 1 à `WaterfallOrchestrator` uniquement lorsque le Niveau 0 déterministe ne suffit pas, via le validateur strict des **8 contrats JSON** (`spec.md` §4) et les prompts courts respectant le ton Cairn (faits d'abord, 2 à 4 phrases max, zéro formule de politesse).
* **Contrats figés (les 8 outils §4) :**
  1. `create_calendar_event(title, start_iso, duration_min, location)`
  2. `save_obsidian_note(folder, title, tags, body)`
  3. `draft_mail_replies(mail_id, option_positive, option_defer)`
  4. `log_sport_session(type, duration_min, distance_km, notes)`
  5. `send_coaching_nudge(category, message)`
  6. `update_pantry_stock(action, items[])`
  7. `propose_recipes(available_ingredients, pivot_ingredient, days_count)`
  8. `trigger_shopping_cart_automation(app_package, items_to_buy)`
* **Points critiques :** Un modèle 3B peut entourer son JSON de balises Markdown ou inventer une clé : validation stricte du schéma + rejet de tout outil inconnu ; **repli gracieux obligatoire** : si le modèle n'est pas installé, manque de RAM ou produit un JSON invalide après 1 essai, Cairn retombe silencieusement sur le comportement déterministe Niveau 0 sans jamais perdre la donnée capturée ; les outils sensibles (`draft_mail_replies`, `create_calendar_event`, `trigger_shopping_cart_automation`) passent toujours par validation utilisateur.
* **Pulses :**
  * `C12-P1` *(Vague 1)* — **`JsonContractValidator` & Schémas des 8 outils** : extraction robuste du bloc JSON, validation stricte des types/enums/bornes pour chacun des 8 contrats et rejet explicite des hallucinations.
  * `C12-P2` *(Vague 2)* — **Enrichissement structuré (`temp = 0.2`)** : branchement dans `WaterfallOrchestrator` pour le nettoyage/tags YAML et classement des notes Inbox, le parsing d'événements/tickets/placards ambigus, le tri par rayon de `shopping_list` et la génération des 2 options courtes de brouillons mails (accord / report).
  * `C12-P3` *(Vague 2, parallèle)* — **Synthèse, Traduction, Coaching (`temp = 0.6`) & Bascule Niveau 2** : résumé presse-papiers en 3 points, digest groupé des notifications, synthèse quotidienne/par fil de mails et recherche web (avec bascule vers `RemoteFallbackClient` Niveau 2 si activé et que le fil dépasse 4096 tokens), traduction fluide, 2–3 idées de recettes selon stock/dates courtes/charge sportive + menu aliment pivot, reformulation naturelle optionnelle des annonces de départ, encouragements temps d'écran et débriefing/ajustement des défis gravel.
  * `C12-P4` *(Vague 3 — **Pulse Tests**)* — **Tests Contrats JSON & Repli Cascade** : tests sur sorties LLM dégradées (JSON entouré de ```` ```json ````, JSON tronqué, outil inexistant, types invalides, valeurs hors bornes), test de repli automatique vers Niveau 0 (zéro perte de capture Inbox si LLM absent/en échec), vérification du garde-fou de concision (troncature/rejet au-delà de 4 phrases pour les résumés/notifications).

---

### Cycle `C13` — Pilotage Vocal Deezer, Routines Contextuelles & Durcissement Nothing OS
* **Dépendances :** `C05`, `C11`, `C12`
* **Objectif livrable :** Piloter Deezer et la lecture audio en 100 % déterministe (`MediaSessionManager` / `AudioManager` + Deep Links `ACTION_VIEW`), déclencher les briefings vocaux contextuels sur transitions capteurs (Bluetooth casque/voiture, Wi-Fi, batterie), et verrouiller la stabilité globale sur Nothing Phone (3a) Lite.
* **Contrats figés :**
  * Commandes vocales/texte média Niveau 0 (0 ms, sans LLM) : lecture, pause, suivant, précédent, volume, ouverture Deezer Flow / favoris / recherche artiste ou playlist via Deep Link `deezer://` / `https://www.deezer.com/...`.
* **Points critiques :** Accès `MediaSessionManager.getActiveSessions()` lié au `ComponentName` de `CairnNotifListener` (fallback immédiat sur `AudioManager.dispatchMediaKeyEvent` si aucune session active ou si Deezer est à froid) ; anti-rebond (debounce + cooldown) sur les connexions Bluetooth pour ne pas relancer un briefing vocal à chaque micro-coupure casque/autoradio ; consommation veille quasi nulle (aucun polling permanent en arrière-plan).
* **Pulses :**
  * `C13-P1` *(Vague 1)* — **`MediaControllerBridge` (Deezer & Média système)** : route déterministe de commandes média, contrôle `MediaController` actif via `NotificationListenerService`, fallback `KEYCODE_MEDIA_*` et lancement Deezer par Deep Links `ACTION_VIEW`.
  * `C13-P2` *(Vague 1, parallèle)* — **`SensorContextMonitor` & `VoiceBridge` (Routines contextuelles)** : écoute sobre et passive des transitions Bluetooth (casque/voiture), Wi-Fi / lieux connus (SSID ou géorepérage passif basse consommation, zéro GPS continu) et niveau de batterie avec anti-rebond → déclenchement de routines configurées et briefing audio TTS via `VoiceSpeakerService`.
  * `C13-P3` *(Vague 2)* — **Dashboard unifié & Garde-fous Nothing OS (`v1.0.0`)** : synthèse d'accueil unifiée (prochain départ, actions en attente, focus, sport, courses), indicateur de santé permissions/batterie *Non restreinte*, nettoyage du code de transition.
  * `C13-P4` *(Vague 3 — **Pulse Tests**)* — **Tests Média, Routines & Recette Globale** : tests Robolectric du routage média Deezer (commandes FR, construction des URI Deep Links, fallback `dispatchMediaKeyEvent`), tests d'anti-rebond Bluetooth (2 connexions en < 5 min = 1 seul briefing), et suite d'intégration bout-en-bout sur `WaterfallOrchestrator` couvrant les 8 domaines.

---

## 3. Matrice récapitulative des Pulses de Tests

Chaque cycle est verrouillé par sa pulse de tests dédiée avant livraison :

| Cycle | Pulse Tests | Cibles principales vérifiées | Outillage |
| :--- | :--- | :--- | :--- |
| **`C01`** | `C01-P5` | `CairnDatabase`, index `vault_fts` FTS5, routage Niveau 0 `WaterfallOrchestrator`, CI GitHub Actions | JUnit4, Robolectric, Room Testing |
| **`C02`** | `C02-P5` | Écriture SAF anti-collision horodatée, frontmatter YAML, perte URI SAF, recherche FTS5, presse-papiers | JUnit4, Robolectric, Fakes SAF |
| **`C03`** | `C03-P4` | Parseur dates/heures FR (DST, minuit, fin de mois), `CalendarContract`, validation `pending_actions` | JUnit4, Robolectric, `Clock` fixe |
| **`C04`** | `C04-P5` | Auto-exclusion notifications Cairn, déduplication groupes, seuils `UsageStats`, `DigestWorker` | JUnit4, `WorkManagerTestInitHelper` |
| **`C05`** | `C05-P5` | Programmation exacte `T-60`/`T-30`/`T-10`, jalons passés ignorés, `BOOT_COMPLETED`, relâchement `AudioFocus` | Robolectric (`ShadowAlarmManager`) |
| **`C06`** | `C06-P5` | Calcul des streaks hebdomadaires ISO, fiches Gravel, fusion non destructive dans `01 - Journal/` | JUnit4, `Clock` fixe, Fakes Vault |
| **`C07`** | `C07-P5` | Conversions d'unités, décrémentation transactionnelle bornée à 0, seuil `CRITICAL_STOCK`, déduplication courses | JUnit4, Room in-memory |
| **`C08`** | `C08-P4` | Corpus OCR tickets FR bruités, calculs en centimes, tri géométrique lignes, export CSV RFC 4180 | JUnit4, Fixtures OCR réelles |
| **`C09`** | `C09-P4` | Décodage MIME, précision regex 2FA/colis sans faux positifs, TTL cache Web, invariant zéro envoi SMTP | JUnit4, Fixtures MIME, MockWebServer |
| **`C10`** | `C10-P4` | Sûreté `CheckoutGuard` (arrêt garanti avant paiement), machine à états panier, timeouts & ruptures | JUnit4, Arbres Accessibility simulés |
| **`C11`** | `C11-P4` | Timer d'inactivité 45 s (`unloadModel`), `onTrimMemory`, garde-fou RAM disponible, annulation inférence | JUnit4, `kotlinx-coroutines-test` |
| **`C12`** | `C12-P4` | Validation stricte des 8 contrats JSON, rejet hallucinations, repli automatique Niveau 1 → Niveau 0 | JUnit4, Fakes LLM dégradés |
| **`C13`** | `C13-P4` | Commandes & Deep Links Deezer, anti-rebond Bluetooth, intégration bout-en-bout des domaines | JUnit4, Robolectric |

---

## 4. Matrice de traçabilité complète (`spec.md` → Cycles)

| Section `spec.md` | Élément / Fonctionnalité | Cycle(s) |
| :--- | :--- | :--- |
| **§1 Cascade** | Niveau 0 déterministe (`DeterministicRouter`, `WaterfallOrchestrator`) | `C01` + tous |
| | Niveau 1 `llama.cpp` JNI ARM64 (4 threads, ctx 2048–4096, unload 45 s) | `C11`, `C12` |
| | Niveau 2 `RemoteFallbackClient` optionnel (fils longs > 4096 tokens, web multi-sources) | `C01`, `C11`, `C12` |
| **§2 Mails & Messages** | Lecture IMAP, filtrage urgence, synthèse quotidienne ou par fil | `C09`, `C12` |
| | Brouillons de réponses (validation 1 tap, 2 options accord / report) | `C09`, `C12` |
| | Extraction 2FA, suivi colis, dates (regex mails + notifications, fallback JSON) | `C09`, `C12` |
| **§2 Agenda & Web** | Création d'événements (`CalendarContract` + parsing naturel / JSON) | `C03`, `C12` |
| | Traduction (détection langue, menu partage Android, traduction LLM, `04 - Références/`) | `C09`, `C12` |
| | Recherche web (`OkHttp` + cache SQLite + reformulation/synthèse) | `C09`, `C12` |
| **§2 Deuxième Cerveau** | Capture rapide voix/texte (`SpeechRecognizer` → `00 - Inbox/` + YAML/classement) | `C02`, `C12` |
| | Résumé presse-papiers (tuile rapide `CairnQuickTileService`, `.md`, 3 points clés) | `C02`, `C12` |
| | OCR reçus & tickets (Caméra + ML Kit local → `03 - Finances & Reçus/` CSV + `.md`) | `C08`, `C12` |
| **§2 Focus & Bien-être** | Filtrage & Digest notifications (`CairnNotifListener`, file SQLite, `DigestWorker`) | `C04`, `C12` |
| | Challenge temps d'écran (`UsageStatsManager`, `ScreenTimeWorker`, seuils & nudges) | `C04`, `C12` |
| **§2 Sport & Gravel** | Routines hebdo, compteurs séries/km, fiches `02 - Sport & Gravel/`, débriefing | `C06`, `C12` |
| | Encouragements actifs sur événements & journal `01 - Journal/YYYY-MM-DD.md` | `C06`, `C12` |
| **§2 Rappels & Départs** | Séquence `T-60`/`T-30`/`T-10` (`setExactAndAllowWhileIdle`), checklist, TTS ducking | `C05`, `C12` |
| **§2 Cuisine & Courses** | Inventaire placards & frigo (scan ML Kit + `pantry_items` + décrémentation exacte) | `C07`, `C08`, `C12` |
| | Suggestions recettes & anti-gaspi (filtrage SQL stock/dates courtes + idées selon stock/sport) | `C07`, `C12` |
| | Menu semaine autour d'un aliment pivot (`besoin - stock`, `recipes_history`) | `C07`, `C12` |
| | Déclenchement liste de courses (`qty <= min_threshold` ou manuel, tri par rayon, `.md`) | `C07`, `C12` |
| | Automatisation panier (`ShoppingCartAccessibilityService` + arrêt garanti avant paiement) | `C10` |
| **§2 Vocal & Apps** | Pilotage média **Deezer** (`MediaSessionManager` / `AudioManager` + Deep Links) | `C13` |
| | Routines contextuelles (Bluetooth voiture/casque, Wi-Fi, batterie, lieux → briefing TTS) | `C13` |
| **§3 Données** | 9 tables Room (`cairn_local.db`, dont `vault_fts` FTS5) + 6 dossiers Vault Obsidian SAF | `C01`–`C08` |
| **§4 & §6 LLM** | 8 contrats JSON stricts + prompt système Cairn (ton sobre, 2–4 phrases, faits d'abord) | `C11`, `C12` |
| **§7 Garde-fous** | Permissions Android/Nothing OS, batterie non restreinte, UFS `.gguf`, zéro action irréversible | `C00`–`C13` |

---

## 5. Protocole d'exécution recommandé

1. **Initialisation des tickets (optionnel via `/wf-feat`)** : importer `C01`..`C13` comme cycles avec leurs dépendances (`depends_on`) et leurs points critiques.
2. **Exécution cycle par cycle (`/wf-cycle`)** :
   - Lancer `C01` en premier (aucune dépendance externe).
   - Après `C01`, les cycles `C02`, `C03`, `C05` et `C11` touchent des domaines disjoints et peuvent être enchaînés dans l'ordre souhaité selon la priorité d'usage quotidien.
3. **Validation appareil après chaque release `latest`** : installer `cairn-debug.apk` par-dessus la version existante sur le **Nothing Phone (3a) Lite** (signature `debug.keystore` conservée, aucune perte de permissions SAF / NotificationListener / UsageStats).
