# Ticket Cycle `C07` — Placards, Menu Semaine (Aliment Pivot) & Liste de Courses

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[~] EN COURS`
* **Phase :** Phase 3 — Cuisine, Placards, OCR, Mails & Web
* **Prérequis (`depends_on`) :** `C01`, `C02`
* **Débloque :** `C08`, `C10`, `C12`
* **Branche cible :** `feat/C07-cuisine-placards-courses`
* **Charge estimée (agent IA) :** ~3 h 00 cumulées · friction moyenne 2.2/5 (max 3/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C07-P1` (tables Room `pantry_items`, `shopping_list`, `recipes_history` + DAOs transactionnels).
2. **Vague 2** : `C07-P2` (moteur déterministe de stock, seuils critiques, anti-gaspi et calcul `besoin - stock`) et `C07-P3` (synchro Obsidian `05 - Cuisine & Courses/`) en parallèle.
3. **Vague 3** : `C07-P4` (UI Placard, aliment pivot et liste de courses cochable).
4. **Vague 4 (Gate Tests)** : `C07-P5` (conversions d'unités, non-duplication courses, seuils critiques et Markdown).

---

## 2. Pulses à réaliser

### `[ ]` `C07-P1` — Schéma Room Cuisine (`pantry_items`, `shopping_list`, `recipes_history`) *(Vague 1 · `depends_on: C01, C02`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~30 min · *3 entités + DAOs transactionnels*
* **Modèle assigné :** 🏠 local · GLM-4.7-Flash (`local_glm`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/kitchen/` & `shared/db/`
* **Tâches :**
  - [ ] Créer `PantryItemEntity` (`id`, `name`, `category`: `FRESH` | `DRY` | `SPICE` | `FROZEN`, `quantity`, `unit`, `min_threshold`, `expiry_iso?`, `updated_at`) + `PantryDao`.
  - [ ] Créer `ShoppingListItemEntity` (`id`, `item_name`, `quantity`, `unit`, `aisle`, `status`: `TO_BUY` | `ADDED_TO_CART` | `BOUGHT`, `triggered_by`: `CRITICAL_STOCK` | `WEEKLY_PLAN` | `MANUAL`) + `ShoppingListDao`.
  - [ ] Créer `RecipeHistoryEntity` (`id`, `title`, `pivot_ingredient`, `ingredients_json`, `cooked_at`) + `RecipeHistoryDao`.
* **Critère de fin :** Migrations/schéma `CairnDatabase` valides et transactions atomiques opérationnelles.

---

### `[ ]` `C07-P2` — Moteur déterministe de Stock, Anti-Gaspi & Calcul des Manques *(Vague 2 · `depends_on: C07-P1`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~45 min · *conversions d'unités, normalisation des noms*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/kitchen/` (`AdjustPantryStock.kt`, `ComputeWeeklyShortfalls.kt`)
* **Tâches :**
  - [ ] Gérer les conversions d'unités compatibles (`kg ↔ g`, `L ↔ ml`, `pièce`) et borner toute décrémentation à `0.0`.
  - [ ] Déclencher automatiquement l'insertion/mise à jour dans `shopping_list` (`triggered_by = CRITICAL_STOCK`) dès que `quantity <= min_threshold` sans créer de doublon si une ligne `TO_BUY` existe déjà.
  - [ ] Calculer les manques exacts (`besoin - stock disponible`) autour d'un aliment pivot et remonter en priorité SQL les produits `FRESH` à date courte / anciens (anti-gaspi).
* **Critère de fin :** Calculs exacts 100 % déterministes et idempotents.

---

### `[ ]` `C07-P3` — Synchronisation Obsidian `05 - Cuisine & Courses/` *(Vague 2 · `depends_on: C07-P1`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~30 min · *génération Markdown*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/kitchen/` (`ExportKitchenMarkdown.kt`)
* **Tâches :**
  - [ ] Générer `05 - Cuisine & Courses/Placard.md` groupé par catégorie (`FRESH`, `DRY`, `SPICE`, `FROZEN`) avec indicateur de seuil critique.
  - [ ] Générer `05 - Cuisine & Courses/Menu Semaine.md` (aliment pivot + repas planifiés) et `Liste de Courses.md` (cases à cocher Markdown `- [ ]` groupées par rayon `aisle`).
* **Critère de fin :** Fichiers `.md` propres, lisibles et immédiatement indexés dans `vault_fts`.

---

### `[ ]` `C07-P4` — UI Placard, Aliment Pivot & Liste de Courses *(Vague 3 · `depends_on: C07-P2, C07-P3`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~40 min · *UI Compose 2 onglets*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/kitchen/` (`KitchenScreen.kt`)
* **Tâches :**
  - [ ] Fournir une vue rapide à 2 sous-onglets (**Placard** avec boutons `+/-`, **Courses** groupées par rayon) + sélection d'un aliment pivot pour la semaine.
  - [ ] Quand un article passe à `BOUGHT`, réincrémenter automatiquement le stock correspondant dans `pantry_items`.
* **Critère de fin :** Cycle fermé `Placard → Seuil critique → Liste de courses → Acheté → Placard réapprovisionné`.

---

### `[ ]` `C07-P5` — **Pulse Tests : Transactions de Stock & Liste de Courses** *(Vague 4 · `depends_on: C07-P1..P4`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~35 min · *tests JVM purs*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/kitchen/`
* **Cas de tests obligatoires :**
  - [ ] Décrémentation de `250 g` sur un stock de `1.0 kg` → reste `750 g` (ou `0.75 kg`) ; unités incompatibles (`g` vs `L`) → erreur typée sans corruption de stock.
  - [ ] Décrémentation sous zéro (`stock = 1`, retrait `3`) → stock plafonné à `0` et `CRITICAL_STOCK` inséré une seule fois dans `shopping_list`.
  - [ ] Cumul des manques d'un menu hebdomadaire avec une ligne `TO_BUY` existante (pas de ligne dupliquée pour le même ingrédient normalisé : casse/accents/pluriel simple).
  - [ ] Passage `TO_BUY` → `BOUGHT` incrémente bien `pantry_items` et régénère `Placard.md` + `Liste de Courses.md`.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C07`

- [ ] Toutes les pulses `C07-P1` à `C07-P5` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** ajouter 3 ingrédients au placard, faire descendre un article sous son seuil critique, vérifier son apparition dans `Liste de Courses.md` sur Obsidian, puis le cocher acheté et vérifier le retour en stock.
- [ ] Ligne `C07` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* repas, liste, placard, votes et idées sont dans `domains/kitchen` (« Coursy »), enregistrés dans `kitchen.json` plutôt que dans Room. Restent : seuils critiques, dates courtes et fichiers Obsidian.
