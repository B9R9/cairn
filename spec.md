# Spécification Produit & Technique — **Cairn**

* **Nom de l'application :** `Cairn` (homonyme du repère de sentier en montagne/gravel, acronyme de *Contextual Agent & Intelligent Routing Node*)  
* **Plateforme cible :** Android (Kotlin \+ Jetpack Compose), optimisé pour **Nothing Phone (3a) Lite** (8 Go RAM, MediaTek Dimensity 7300\)  
* **Philosophie :** **Local-first**, **déterministe d'abord** (0 ms, faible consommation batterie), **LLM local en fallback** (chargé/déchargé à la demande), et fallback distant optionnel.  
* **Ton & Identité :** Compagnon de route sobre, direct, posé et bienveillant. Les faits et chiffres passent toujours avant le commentaire. Pas de formules de politesse ni d'emojis superflus.

---

## 1\. Architecture en cascade (`WaterfallOrchestrator`)

Pour préserver l'autonomie et les \~3,5 à 4 Go de RAM disponibles sur Nothing Phone (3a) Lite :

1. **Niveau 0 — Couche Déterministe (Kotlin, \~0 Mo RAM LLM, 0 ms) :**  
   * Routeur par mots-clés, regex et arbres de décision.  
   * Compteurs et seuils stricts (temps d'écran, stocks placard, routines sportives, décomptes de départ).  
   * Exécution native Android : `AlarmManager`, `CalendarContract`, `UsageStatsManager`, `NotificationListenerService`, `MediaSessionManager`, `AccessibilityService`, Google ML Kit (OCR local).  
2. **Niveau 1 — LLM Local embarqué (`llama.cpp` via JNI) :**  
   * Modèle recommandé : **Qwen 2.5 3B Instruct** ou **Llama 3.2 3B** quantifié en **Q4\_K\_M** (\~2 Go).  
   * Configuration : exécution sur **CPU (4 threads Cortex-A78)**, fenêtre de contexte **2048–4096 tokens**, température basse (`0.2`) pour le JSON strict et modérée (`0.6`) pour le coaching.  
   * Cycle de vie : `loadModel()` à la demande \-\> exécution \-\> déchargement automatique après \~45 s d'inactivité (`unloadModel()`).  
3. **Niveau 2 — Fallback Distant (Optionnel) :**  
   * Appelé uniquement pour les tâches lourdes dépassant le contexte local (longs fils de mails, recherche web multi-sources).

---

## 2\. Cartographie complète des fonctionnalités

| Domaine | Fonctionnalité | Couche Déterministe | Couche LLM (Local 3B / Distant) |
| :---- | :---- | :---- | :---- |
| **Mails & Messages** | Lecture & récapitulatif | Connexion IMAP/API, filtrage urgence | Synthèse quotidienne ou par fil |
|  | Brouillons de réponses | Affichage validation en 1 tap | 2 options courtes (accord / report) |
|  | Extraction de données | Regex (codes 2FA, suivi colis, dates) | Parsing JSON si format ambigu |
| **Agenda & Web** | Création d'événements | Insertion `CalendarContract` | Parsing langage naturel vers JSON |
|  | Traduction | Détection langue / menu partage | Traduction fluide |
|  | Recherche web | Requêtes `OkHttp` \+ cache SQLite | Reformulation et synthèse |
| **Deuxième Cerveau (Obsidian)** | Capture rapide (voix / texte) | `SpeechRecognizer`, routage vers `00 - Inbox/` | Nettoyage, tags YAML et classement |
|  | Résumé presse-papiers | Tuile rapide Android, sauvegarde `.md` | Extraction 3 points clés / traduction |
|  | OCR reçus & tickets | Caméra \+ **Google ML Kit** | Structuration JSON (marchand, date, total) |
| **Focus & Bien-être** | Filtrage & Digest notifications | `NotificationListenerService`, file SQLite, digest à heure fixe | Résumé groupé en quelques lignes |
|  | Challenge temps d'écran | `UsageStatsManager`, seuils par app | Message de challenge / encouragement contextuel |
| **Sport & Gravel** | Routines & sorties gravel | Planning hebdo, compteurs séries/km, fiches `.md` | Débriefing post-sortie, ajustement des défis |
|  | Encouragements actifs | Déclenchement sur événements | Messages motivants basés sur les faits |
| **Rappels Vocaux & Départs** | Séquence de départ orchestrée | `AlarmManager.setExactAndAllowWhileIdle()` (`T-60`, `T-30`, `T-10`) \+ checklist contextuelle \+ `TextToSpeech` (avec ducking audio) | Reformulation naturelle optionnelle |
| **Cuisine & Courses** | Inventaire placards & frigo | Scan ML Kit \+ table SQLite `pantry_items` \+ décrémentation exacte | Normalisation texte OCR vers JSON |
|  | Suggestions recettes & anti-gaspi | Filtrage SQL sur stock & dates courtes | 2–3 idées de recettes selon stock / sport |
|  | Menu semaine (aliment pivot) | Calcul des manques (`besoin - stock`) | Plan cohérent autour d'un aliment pivot |
|  | Déclenchement liste de courses | Alerte seuil critique (`qty <= min_threshold`) ou manuel | Tri par rayon |
|  | Automatisation panier | `AccessibilityService` déterministe (recherche \+ ajout panier, arrêt avant paiement) | — |
| **Contrôle Vocal & Apps** | Pilotage média (**Deezer**) | `MediaSessionManager` / `AudioManager` (play/pause/next) \+ Deep Links `ACTION_VIEW` | — |
|  | Routines contextuelles | Bluetooth (voiture/casque), Wi-Fi, batterie, lieux | Briefing audio TTS |

---

## 3\. Modèle de données hybride (SQLite / Room \+ Vault Obsidian)

### A. Base locale Room (`cairn_local.db`)

* **`pantry_items` :** `id`, `name`, `category` (`FRESH` \| `DRY` \| `SPICE` \| `FROZEN`), `quantity`, `unit`, `min_threshold`, `updated_at`.  
* **`shopping_list` :** `id`, `item_name`, `quantity`, `unit`, `aisle`, `status` (`TO_BUY` \| `ADDED_TO_CART` \| `BOUGHT`), `triggered_by` (`CRITICAL_STOCK` \| `WEEKLY_PLAN` \| `MANUAL`).  
* **`recipes_history` :** `id`, `title`, `pivot_ingredient`, `ingredients_json`, `cooked_at`.  
* **`sport_routines` :** `id`, `name`, `target_per_week`, `completed_this_week`, `current_streak`, `total_km`.  
* **`departure_plans` :** `id`, `label`, `context_type` (`GRAVEL` \| `WORK` \| `FAMILY` \| `GENERAL`), `departure_time_millis`, `wake_offset_min` (`60`), `prep_offset_min` (`30`), `final_offset_min` (`10`), `checklist_csv`, `active`.  
* **`queued_notifications` :** `id`, `package_name`, `title`, `body`, `received_at`, `digested`.  
* **`screen_usage_logs` :** `date`, `package_name`, `category`, `minutes_used`, `challenge_triggered_count`.  
* **`pending_actions` :** `id`, `type` (`MAIL_DRAFT` \| `CALENDAR_EVENT` \| `RECEIPT_ENTRY`), `payload_json`, `status`, `created_at`.  
* **`vault_fts` (FTS5) :** indexation full-text des notes Obsidian pour recherche instantanée sans LLM.

### B. Structure du Vault Obsidian (via Storage Access Framework)

* **`00 - Inbox/` :** fichiers horodatés uniques (`YYYY-MM-DD_HHmmss - Cairn.md`) pour éviter tout conflit d'édition.  
* **`01 - Journal/` :** `YYYY-MM-DD.md` généré le soir (bilan écran, routines, mails, résumé).  
* **`02 - Sport & Gravel/` :** `Routines.md` et fiches `YYYY-MM-DD - Sortie Gravel.md`.  
* **`03 - Finances & Reçus/` :** journaux mensuels CSV et fiches OCR.  
* **`04 - Références/` :** traductions conservées et synthèses.  
* **`05 - Cuisine & Courses/` :** `Placard.md`, `Menu Semaine.md` et `Liste de Courses.md`.

---

## 4\. Contrats d'outils JSON (pour le LLM local 3B)

Jeu réduit d'outils pour limiter les hallucinations :

* `create_calendar_event(title, start_iso, duration_min, location)`  
* `save_obsidian_note(folder, title, tags, body)`  
* `draft_mail_replies(mail_id, option_positive, option_defer)`  
* `log_sport_session(type, duration_min, distance_km, notes)`  
* `send_coaching_nudge(category, message)`  
* `update_pantry_stock(action, items[])`  
* `propose_recipes(available_ingredients, pivot_ingredient, days_count)`  
* `trigger_shopping_cart_automation(app_package, items_to_buy)`

---

## 5\. Architecture du code Kotlin (`dev.cairn.agent`)

```
app/src/main/java/dev/cairn/agent/
├── CairnApp.kt
├── domain/
│   ├── model/
│   ├── router/
│   │   ├── DeterministicRouter.kt
│   │   └── WaterfallOrchestrator.kt
│   └── usecase/
├── data/
│   ├── local/
│   │   ├── db/            # CairnDatabase, DAOs, Entities
│   │   └── obsidian/      # VaultManager (SAF), MarkdownTemplates
│   ├── llm/               # LocalLlamaEngine (JNI), RemoteFallbackClient, JsonContractValidator
│   └── connector/         # MailConnector, CalendarConnector, WebSearchConnector, OcrReceiptProcessor
├── system/
│   ├── service/           # CairnNotifListener, CairnQuickTileService, ShoppingCartAccessibilityService, VoiceSpeakerService
│   ├── receiver/          # VoiceReminderReceiver (AlarmManager)
│   ├── worker/            # MorningBriefWorker, DigestWorker, ScreenTimeWorker, EveningJournalWorker
│   └── context/           # SensorContextMonitor, VoiceBridge (STT/TTS), MediaControllerBridge (Deezer)
└── ui/
    ├── dashboard/         # MainActivity & Jetpack Compose UI
    ├── capture/           # Capture rapide voix/texte/photo OCR
    └── settings/          # Vault, seuils écran, routines, modèle GGUF
```

---

## 6\. Prompt Système de référence (LLM local 3B)

```
Tu es Cairn, un agent personnel mobile local.
Style : direct, concis, posé et bienveillant. Pas de formules de politesse ni d'introduction inutile.
Règles :
1. Donne toujours les faits, chiffres ou actions en premier.
2. Limite tes résumés et notifications à 2-4 phrases courtes maximum.
3. Pour le sport, le vélo gravel et le temps d'écran : encourage par les faits (régularité, progression) et challenge avec tact, sans jamais culpabiliser.
4. Si une sortie structurée est demandée, réponds uniquement en JSON valide selon le schéma fourni.
```

---

## 7\. Permissions Android & Garde-fous Nothing OS

* **Permissions requises :** `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `READ_CALENDAR` / `WRITE_CALENDAR`, `RECORD_AUDIO`, `CAMERA`, `PACKAGE_USAGE_STATS`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `BIND_ACCESSIBILITY_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, et **Storage Access Framework** (`ACTION_OPEN_DOCUMENT_TREE`) pour le vault Obsidian.  
* **Sécurité & Contrôle :**  
  * L'automatisation du panier s'arrête toujours avant le paiement.  
  * Aucun envoi définitif de mail ou suppression irréversible sans validation explicite.  
* **Optimisation Nothing Phone (3a) Lite :**  
  * Batterie réglée sur *Non restreinte* pour Cairn.  
  * Modèle `.gguf` stocké sur la mémoire interne UFS pour un chargement rapide.

---

## 8\. Feuille de route de développement

1. **Phase 1 — Socle & Deuxième Cerveau :** projet Kotlin/Compose, base Room, `VaultManager` Obsidian, tuile rapide, agenda et règles déterministes.  
2. **Phase 2 — Temps d'écran, Notifications, Sport/Gravel & Départs vocaux :** `UsageStatsManager`, `NotificationListenerService`, `DepartureAlarmScheduler` \+ `TextToSpeech`, routines sportives et journal quotidien.  
3. **Phase 3 — Cuisine, Placards, OCR, Mails & Web :** ML Kit OCR (tickets/placards), `pantry_items`, `shopping_list`, `ShoppingCartAccessibilityService`, connecteur IMAP et recherche web.  
4. **Phase 4 — LLM local (`llama.cpp` JNI) & Audio :** intégration CPU ARM64 (4 threads, load/unload RAM), contrôle vocal **Deezer** (`MediaSessionManager` / Deep Links), résumés, traduction et coaching personnalisé.ßa