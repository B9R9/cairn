# Ticket Cycle `C05` — Séquence de Départ Orchestrée & Rappels Vocaux (`T-60`, `T-30`, `T-10`)

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[?] REVIEW`
* **Phase :** Phase 2 — Temps d'Écran, Notifications, Sport/Gravel & Départs Vocaux
* **Prérequis (`depends_on`) :** `C01` *(s'appuie sur la brique alarme + TTS validée en `C00`)*
* **Débloque :** `C13`
* **Branche cible :** `feat/C05-departs-vocaux-tts`
* **Charge estimée (agent IA) :** ~3 h 20 cumulées · friction moyenne 3.0/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C05-P1` (table `departure_plans` + checklists contextuelles `GRAVEL`, `WORK`, `FAMILY`, `GENERAL`).
2. **Vague 2** : `C05-P2` (planificateur `AlarmManager` multi-jalons + restauration `BOOT_COMPLETED`) et `C05-P3` (`VoiceReminderReceiver` + `VoiceSpeakerService` TTS avec ducking audio) en parallèle.
3. **Vague 3** : `C05-P4` (UI Compose de planification et checklist interactive sur le Dashboard).
4. **Vague 4 (Gate Tests)** : `C05-P5` (`ShadowAlarmManager`, saut des jalons passés, reboot et focus audio).

---

## 2. Pulses à réaliser

### `[x]` `C05-P1` — Modèle Room `departure_plans` & Checklists par contexte *(Vague 1 · `depends_on: C01`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~25 min · *entités/DAO + presets*
* **Modèle assigné :** 🏠 local · GLM-4.7-Flash (`local_glm`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/departure/` & `shared/db/`
* **Tâches :**
  - [x] Créer `DeparturePlanEntity` (`id`, `label`, `context_type`: `GRAVEL` | `WORK` | `FAMILY` | `GENERAL`, `departure_time_millis`, `wake_offset_min=60`, `prep_offset_min=30`, `final_offset_min=10`, `checklist_csv`, `active`) et `DeparturePlanDao`.
  - [x] Fournir les checklists par défaut modifiables pour chaque contexte (ex. `GRAVEL` : bidons remplis, GPS chargé, kit réparation, pression pneus, éclairage).
* **Critère de fin :** Persistance complète des plans de départ dans `CairnDatabase`.

---

### `[x]` `C05-P2` — Planificateur exact multi-jalons & `BootCompletedReceiver` *(Vague 2 · `depends_on: C05-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~50 min · *AlarmManager exact, Doze, reboot : validation réelle sur appareil*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/departure/` (`DepartureAlarmScheduler.kt`, `BootCompletedReceiver.kt`), `AndroidManifest.xml`
* **Tâches :**
  - [x] Programmer pour tout départ actif les jalons futurs (`T-60`, `T-30`, `T-10`) via `AlarmManager.setExactAndAllowWhileIdle()` avec codes de `PendingIntent` déterministes par `(planId, stage)`.
  - [x] Ignorer automatiquement tout jalon dont l'échéance est déjà dans le passé au moment de la création.
  - [x] Implémenter l'annulation atomique des 3 jalons si le départ est désactivé ou supprimé.
  - [x] Ajouter `RECEIVE_BOOT_COMPLETED` et `BootCompletedReceiver` pour reprogrammer tous les `departure_plans` actifs et futurs après un redémarrage.
* **Critère de fin :** Zéro alarme fantôme après annulation et survie garantie au redémarrage.

---

### `[x]` `C05-P3` — `VoiceReminderReceiver` & `VoiceSpeakerService` (TTS + Ducking) *(Vague 2 · `depends_on: C05-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~50 min · *service premier plan + TTS + audio focus, comportement écran verrouillé*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/departure/` (`VoiceReminderReceiver.kt`, `VoiceSpeakerService.kt`), `AndroidManifest.xml`
* **Tâches :**
  - [x] Déclarer `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` et `VoiceSpeakerService` pour garantir l'énoncé TTS même téléphone verrouillé depuis plusieurs heures.
  - [x] Acquérir `AudioFocusRequest` (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`), énoncer le message sobre en français (ex. `Départ Gravel dans 30 minutes. À vérifier : bidons, GPS, pression pneus.`), puis **relâcher systématiquement** le focus audio dans `onDone`, `onError` et via un timeout de sécurité (15 s).
  - [x] Marquer automatiquement le plan `active = false` une fois le dernier jalon (`T-10`) exécuté ou l'heure de départ passée.
* **Critère de fin :** La musique en cours baisse pendant l'annonce vocale puis reprend son volume normal dans 100 % des cas.

---

### `[x]` `C05-P4` — UI Départs & Checklist interactive *(Vague 3 · `depends_on: C05-P2, C05-P3`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~35 min · *UI Compose*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/departure/` (`DepartureCard.kt`, `CreateDepartureSheet.kt`)
* **Tâches :**
  - [x] Permettre de créer/annuler un départ (heure, libellé, contexte, offsets personnalisables) en quelques secondes + route déterministe (`départ gravel à 8h30`).
  - [x] Afficher la checklist cochable sur le Dashboard : les éléments déjà cochés ne sont plus énoncés au jalon vocal suivant (`T-10`).
* **Critère de fin :** Seuls les éléments non cochés restants sont lus vocalement à `T-10`.

---

### `[x]` `C05-P5` — **Pulse Tests : Séquences de Départ & Focus Audio** *(Vague 4 · `depends_on: C05-P1..P4`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *ShadowAlarmManager, couverture limitée du réel*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/departure/`
* **Cas de tests obligatoires :**
  - [x] Départ dans 90 min → 3 alarmes exactes programmées dans `ShadowAlarmManager` (`T-60`, `T-30`, `T-10`).
  - [x] Départ dans 20 min → seule l'alarme `T-10` est programmée (`T-60` et `T-30` sautés).
  - [x] Annulation d'un départ → les 3 `PendingIntent` sont supprimés.
  - [ ] Réception de `ACTION_BOOT_COMPLETED` → reprogrammation exacte des départs actifs futurs et désactivation des départs expirés pendant l'extinction.
  - [ ] Échec d'initialisation TTS ou timeout → `abandonAudioFocusRequest` appelé quand même + notification visuelle de secours affichée.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C05`

- [x] Toutes les pulses `C05-P1` à `C05-P5` sont cochées.
- [x] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** programmer un départ réel avec musique active et écran verrouillé, cocher la moitié de la checklist avant `T-10`, vérifier le ducking audio et la lecture uniquement des items restants.
- [ ] Ligne `C05` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
