# Ticket Cycle `C06` — Sport & Gravel + Journal Quotidien Obsidian

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[ ] TODO`
* **Phase :** Phase 2 — Temps d'Écran, Notifications, Sport/Gravel & Départs Vocaux
* **Prérequis (`depends_on`) :** `C02`, `C04`
* **Débloque :** `C09`, `C12`
* **Branche cible :** `feat/C06-sport-gravel-journal`
* **Charge estimée (agent IA) :** ~3 h 05 cumulées · friction moyenne 2.8/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C06-P1` (table `sport_routines`, logique de streaks hebdo ISO et route déterministe de log sportif).
2. **Vague 2** : `C06-P2` (fiches Obsidian `02 - Sport & Gravel/` + encouragements factuels) et `C06-P3` (`EveningJournalWorker` & `MorningBriefWorker` dans `01 - Journal/`) en parallèle.
3. **Vague 3** : `C06-P4` (UI Dashboard Sport & Gravel).
4. **Vague 4 (Gate Tests)** : `C06-P5` (streaks aux changements de semaine et fusion non destructive du journal quotidien).

---

## 2. Pulses à réaliser

### `[ ]` `C06-P1` — Modèle `sport_routines`, Calcul de Streaks & Route Sport *(Vague 1 · `depends_on: C02, C04`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *logique de semaines ISO avec Clock injectée*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/sport/` & `shared/db/`
* **Tâches :**
  - [ ] Créer `SportRoutineEntity` (`id`, `name`, `target_per_week`, `completed_this_week`, `current_streak`, `total_km`, `week_iso`) et `SportRoutineDao`.
  - [ ] Gérer la bascule automatique de semaine ISO (lundi) : si `completed_this_week >= target_per_week`, conserver/incrémenter la série ; sinon `current_streak = 0`.
  - [ ] Ajouter la route déterministe de log rapide (ex. `gravel 48.5 km 2h10 vent de face` ou `renfo 30 min`).
* **Critère de fin :** Calculs de progression, cumul km et streaks 100 % déterministes avec `Clock` injectée.

---

### `[ ]` `C06-P2` — Fiches Obsidian `02 - Sport & Gravel/` & Encouragements factuels *(Vague 2 · `depends_on: C06-P1`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~30 min · *génération Markdown*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/sport/` (`ExportSportMarkdown.kt`, `BuildFactualSportNudge.kt`)
* **Tâches :**
  - [ ] Maintenir à jour `02 - Sport & Gravel/Routines.md` (objectifs hebdo, séries en cours, total km).
  - [ ] Générer à chaque sortie une fiche `02 - Sport & Gravel/YYYY-MM-DD - Sortie Gravel.md` (distance, durée, vitesse moyenne calculée, ressenti/notes) et l'indexer dans `vault_fts`.
  - [ ] Produire un message de retour sobre basé uniquement sur les chiffres (`2/3 séances cette semaine · Série : 5 semaines · Total : 312 km`).
* **Critère de fin :** Synchronisation immédiate dans le vault Obsidian à chaque séance enregistrée.

---

### `[ ]` `C06-P3` — `EveningJournalWorker` & `MorningBriefWorker` (`01 - Journal/`) *(Vague 2 · `depends_on: C06-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~50 min · *fusion non destructive d'un fichier SAF modifiable par l'utilisateur*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/sport/` (`EveningJournalWorker.kt`, `MorningBriefWorker.kt`)
* **Tâches :**
  - [ ] Implémenter `EveningJournalWorker` : générer ou mettre à jour `01 - Journal/YYYY-MM-DD.md` en agrégeant le bilan temps d'écran (`C04`), les séances sportives du jour et le nombre de notes capturées.
  - [ ] **Garantir la fusion non destructive** : si `YYYY-MM-DD.md` existe déjà dans Obsidian avec des notes manuelles, remplacer uniquement le bloc délimité `<!-- cairn:summary:start --> ... <!-- cairn:summary:end -->` (ou l'ajouter en bas) sans toucher au reste du fichier.
  - [ ] Implémenter `MorningBriefWorker` : notification matinale factuelle (départs prévus du jour + progression routines de la semaine).
* **Critère de fin :** Aucune perte de texte personnel lors de réexécutions multiples du journal du soir.

---

### `[ ]` `C06-P4` — UI Sport & Gravel sur le Dashboard *(Vague 3 · `depends_on: C06-P2, C06-P3`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~30 min · *UI Compose*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/sport/` (`SportDashboardCard.kt`)
* **Tâches :**
  - [ ] Afficher les compteurs hebdomadaires (`completed / target`, streak, km gravel) avec bouton `+1 séance` en 1 tap et feuille rapide « Enregistrer une sortie Gravel ».
* **Critère de fin :** Enregistrement d'une sortie en moins de 5 secondes depuis l'accueil.

---

### `[ ]` `C06-P5` — **Pulse Tests : Streaks Sportifs & Fusion Journal Obsidian** *(Vague 4 · `depends_on: C06-P1..P4`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~35 min · *cas de bascule de semaine*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/sport/`
* **Cas de tests obligatoires :**
  - [ ] Transition dimanche 23h59 → lundi 00h01 : conservation du streak si objectif atteint, remise à 0 si objectif manqué, saut de 2 semaines d'inactivité → `streak = 0`.
  - [ ] Parsing distances décimales (`42,5 km` et `42.5km`), durées (`1h45`, `90 min`) et vitesse moyenne sans division par zéro (`duration = 0`).
  - [ ] Idempotence et non-destructivité de `EveningJournalWorker` : fichier inexistant → créé ; fichier existant avec 3 paragraphes personnels → les 3 paragraphes restent intacts bit pour bit ; double exécution le même soir → une seule section Cairn mise à jour.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C06`

- [ ] Toutes les pulses `C06-P1` à `C06-P5` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** saisir une sortie Gravel, vérifier `02 - Sport & Gravel/` dans Obsidian, écrire une ligne manuelle dans `01 - Journal/YYYY-MM-DD.md` puis déclencher le bilan du soir et vérifier que la ligne manuelle est préservée.
- [ ] Ligne `C06` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
