# Ticket Cycle `C03` — Agenda Déterministe & Validation d'Actions (`pending_actions`)

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[?] REVIEW`
* **Phase :** Phase 1 — Socle & Deuxième Cerveau
* **Prérequis (`depends_on`) :** `C01`
* **Débloque :** `C08`, `C09`, `C12`
* **Branche cible :** `feat/C03-agenda-pending-actions`
* **Charge estimée (agent IA) :** ~2 h 35 cumulées · friction moyenne 3.0/5 (max 3/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C03-P1` (parseur temporel FR pur Kotlin) et `C03-P2` (connecteur `CalendarContract`) en parallèle.
2. **Vague 2** : `C03-P3` (route déterministe + composant `PendingActionsCard` de validation 1-tap sur le Dashboard).
3. **Vague 3 (Gate Tests)** : `C03-P4` (batterie de tests temporels, DST, permissions et validation d'actions).

---

## 2. Pulses à réaliser

### `[x]` `C03-P1` — Parseur déterministe d'événements FR *(Vague 1 · `depends_on: C01`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~45 min · *grammaire FR, beaucoup de cas limites de dates*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/agenda/` (`ParseFrenchEvent.kt`)
* **Tâches :**
  - [ ] Parser avec `Clock` injectable les expressions françaises courantes : `aujourd'hui`, `demain`, `après-demain`, jours (`lundi`..`dimanche`), dates (`18/12`, `18 décembre`), heures (`14h`, `14h30`, `midi`, `9:15`), durées (`pendant 45 min`, `de 14h à 15h30`, défaut `60 min`) et lieux (`à ...`, `chez ...`).
  - [ ] Produire un `CalendarEventDraft(title, startIso, durationMin, location, confidence)` aligné sur le contrat JSON §4 (`create_calendar_event`).
* **Critère de fin :** Fonction pure déterministe sans dépendance Android directe.

---

### `[x]` `C03-P2` — Connecteur `CalendarContract` *(Vague 1 · `depends_on: C01`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~35 min · *CalendarContract + permissions runtime*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/agenda/` (`AndroidCalendarWriter.kt`), `AndroidManifest.xml`
* **Tâches :**
  - [ ] Déclarer `READ_CALENDAR` et `WRITE_CALENDAR` dans `AndroidManifest.xml` + flux de demande runtime.
  - [ ] Sélectionner le calendrier principal modifiable (`IS_PRIMARY = 1` ou premier calendrier avec `CAL_ACCESS_CONTRIBUTOR`+) et permettre de le choisir dans Réglages.
  - [ ] Insérer l'événement dans `CalendarContract.Events` avec `EVENT_TIMEZONE = ZoneId.systemDefault().id`.
* **Critère de fin :** Insertion vérifiable dans l'agenda natif du téléphone.

---

### `[x]` `C03-P3` — Route Agenda & Validation 1-tap (`PendingActionsCard`) *(Vague 2 · `depends_on: C03-P1, C03-P2`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *route + UI de validation*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/agenda/` (`ScheduleEventRoute.kt`, `PendingActionsCard.kt`)
* **Tâches :**
  - [ ] Brancher `ScheduleEventRoute` sur `DeterministicRouter` (mots-clés `rdv`, `agenda`, `réunion`, `événement` ou détection date+heure explicite).
  - [ ] Enregistrer une entrée `CALENDAR_EVENT` dans `pending_actions` (ou insérer directement si demandé explicitement, selon le réglage de confirmation).
  - [ ] Afficher `PendingActionsCard` en haut du Dashboard **Aujourd'hui** : boutons **Valider** (écrit dans `CalendarContract`) et **Ignorer** en 1 tap.
* **Critère de fin :** Flux complet saisie → carte de validation → événement créé dans l'agenda.

---

### `[x]` `C03-P4` — **Pulse Tests : Parseur Temporel FR & Pending Actions** *(Vague 3 · `depends_on: C03-P1..P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~35 min · *tests paramétrés DST/fin de mois*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/agenda/`
* **Cas de tests obligatoires :**
  - [ ] Dates relatives autour de minuit, fin de mois (31 janvier → 1er février), année bissextile (29/02) et passage heure d'été / heure d'hiver (`Europe/Paris` / `Europe/Helsinki`).
  - [ ] Si le jour nommé est déjà passé dans la semaine courante (ex. « lundi » dit un mercredi), résolution au lundi suivant.
  - [ ] Entrées sans heure précise ou ambiguës → marquées `confidence = PARTIAL` et mises en file `pending_actions` sans écriture sauvage.
  - [ ] Absence de permission `WRITE_CALENDAR` → l'action reste en `PENDING` avec message explicite au lieu d'échouer silencieusement.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C03`

- [ ] Toutes les pulses `C03-P1` à `C03-P4` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** saisie « RDV dentiste demain à 14h30 chez Dr Martin », apparition dans `PendingActionsCard`, validation en 1 tap et présence effective dans Google Calendar / Agenda à la bonne heure locale.
- [ ] Ligne `C03` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* 2026-01-16
* *Fin / PR :* —
* *Notes / Blocages :* —
