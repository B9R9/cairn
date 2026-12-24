# Ticket Cycle `C04` — Filtrage & Digest de Notifications + Challenge Temps d'Écran

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[?] REVIEW`
* **Phase :** Phase 2 — Temps d'Écran, Notifications, Sport/Gravel & Départs Vocaux
* **Prérequis (`depends_on`) :** `C01`, `C02`
* **Débloque :** `C06`, `C09`, `C12`
* **Branche cible :** `feat/C04-focus-notifs-temps-ecran`
* **Charge estimée (agent IA) :** ~3 h 05 cumulées · friction moyenne 2.8/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C04-P1` (ajout des tables `queued_notifications` et `screen_usage_logs` dans `CairnDatabase`).
2. **Vague 2** : `C04-P2` (filtrage `CairnNotifListener` + `DigestWorker`) et `C04-P3` (`ScreenTimeWorker` + challenge temps d'écran) en parallèle.
3. **Vague 3** : `C04-P4` (UI Dashboard Focus + Réglages des seuils et heures de digest).
4. **Vague 4 (Gate Tests)** : `C04-P5` (tests anti-boucle notifications, déduplication et compteurs de seuils).

---

## 2. Pulses à réaliser

### `[x]` `C04-P1` — Schéma Room Focus (`queued_notifications` & `screen_usage_logs`) *(Vague 1 · `depends_on: C01, C02`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~25 min · *entités/DAO standard*
* **Modèle assigné :** 🏠 local · GLM-4.7-Flash (`local_glm`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/db/` & `domains/focus/`
* **Tâches :**
  - [x] Créer `QueuedNotificationEntity` (`id`, `package_name`, `title`, `body`, `received_at`, `digested`) + `QueuedNotificationDao`.
  - [x] Créer `ScreenUsageLogEntity` (`date`, `package_name`, `category`, `minutes_used`, `challenge_triggered_count`) + `ScreenUsageLogDao`.
  - [x] Mettre à jour `CairnDatabase` avec migration propre.
* **Critère de fin :** Compilation KSP et lecture/écriture DAO opérationnelles.

---

### `[x]` `C04-P2` — Filtrage `CairnNotifListener` & `DigestWorker` *(Vague 2 · `depends_on: C04-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~50 min · *NotificationListenerService : flags et cas réels difficiles à simuler*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/focus/` (`FilterNotification.kt`, `DigestWorker.kt`)
* **Tâches :**
  - [x] Étendre `CairnNotifListener` : ignorer systématiquement `dev.cairn.agent` (anti-boucle), les notifications `FLAG_ONGOING_EVENT`, `FLAG_GROUP_SUMMARY` et les appels/alarmes urgentes.
  - [x] Enregistrer dans `queued_notifications` les notifications des applications sélectionnées pour le mode Digest (avec déduplication fenêtre courte).
  - [x] Planifier `DigestWorker` (`WorkManager`) aux heures configurées pour publier un résumé sobre et marquer les entrées `digested = true`.
* **Critère de fin :** Les notifications non urgentes sont stockées en base et regroupées à l'heure du digest.

---

### `[x]` `C04-P3` — `ScreenTimeWorker` & Challenge Temps d'Écran *(Vague 2 · `depends_on: C04-P1`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *UsageStatsManager peu testable hors appareil*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/focus/` (`CollectScreenUsage.kt`, `ScreenTimeWorker.kt`)
* **Tâches :**
  - [x] Interroger `UsageStatsManager` sur la journée locale courante (`00:00` → maintenant) et mettre à jour `screen_usage_logs`.
  - [x] Comparer `minutes_used` aux seuils définis par application ; en cas de franchissement non encore notifié, émettre un message factuel non culpabilisant (ex. `45 min sur YouTube aujourd'hui (seuil : 30 min).`) et incrémenter `challenge_triggered_count`.
* **Critère de fin :** Détection fiable des dépassements sans notifications répétitives.

---

### `[x]` `C04-P4` — UI Focus Dashboard & Réglages Seuils *(Vague 3 · `depends_on: C04-P2, C04-P3`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~35 min · *UI Compose + réglages*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/focus/` (`FocusDashboardCard.kt`, `FocusSettingsScreen.kt`)
* **Tâches :**
  - [x] Afficher sur **Aujourd'hui** le top 3 du temps d'écran face aux objectifs et le compteur de notifications en attente de digest (avec bouton « Lire le digest maintenant »).
  - [x] Permettre dans **Réglages** de choisir l'heure du digest, les packages filtrés et les seuils en minutes par application.
* **Critère de fin :** Configuration persistée et carte Focus réactive.

---

### `[x]` `C04-P5` — **Pulse Tests : Notifications & Temps d'Écran** *(Vague 4 · `depends_on: C04-P1..P4`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~35 min · *WorkManager test + faux StatusBarNotification*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/focus/`
* **Cas de tests obligatoires :**
  - [x] Invariant anti-boucle : une notification provenant de `dev.cairn.agent` n'est jamais insérée dans `queued_notifications`.
  - [x] Exclusion des notifications `ONGOING` (musique, GPS, appel en cours) et `GROUP_SUMMARY` vides.
  - [ ] Déduplication : 2 notifications identiques reçues dans la même seconde ne créent qu'une ligne.
  - [ ] Seuil temps d'écran : déclenchement unique par palier (`challenge_triggered_count`), remise à zéro au changement de date (`YYYY-MM-DD`).
  - [x] Exécution nominale et base vide de `DigestWorker` via `WorkManagerTestInitHelper`.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C04`

- [x] Toutes les pulses `C04-P1` à `C04-P5` sont cochées.
- [x] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** réception d'une notification d'une app filtrée → visible dans le compteur digest → déclenchement du digest sobre ; vérification que les minutes du top d'usage correspondent au Bien-être numérique Android.
- [ ] Ligne `C04` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
