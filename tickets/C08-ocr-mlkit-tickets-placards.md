# Ticket Cycle `C08` — OCR Local Google ML Kit (Tickets, Reçus & Scan Placards)

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[ ] TODO`
* **Phase :** Phase 3 — Cuisine, Placards, OCR, Mails & Web
* **Prérequis (`depends_on`) :** `C02`, `C03`, `C07`
* **Débloque :** `C12`
* **Branche cible :** `feat/C08-ocr-mlkit-tickets-placards`
* **Charge estimée (agent IA) :** ~3 h 10 cumulées · friction moyenne 3.5/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C08-P1` (pipeline photo CameraX/galerie + reconnaissance locale Google ML Kit).
2. **Vague 2** : `C08-P2` (parseur géométrique et déterministe de tickets FR & étiquettes placard).
3. **Vague 3** : `C08-P3` (validation 1-tap `RECEIPT_ENTRY` → export `03 - Finances & Reçus/YYYY-MM.csv` + `.md` + alimentation `pantry_items`).
4. **Vague 4 (Gate Tests)** : `C08-P4` (corpus de tickets bruités, centimes entiers et conformité CSV RFC 4180).

---

## 2. Pulses à réaliser

### `[ ]` `C08-P1` — Capture Photo & Pipeline Google ML Kit On-Device *(Vague 1 · `depends_on: C02, C03, C07`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~50 min · *CameraX + ML Kit, qualité OCR dépendante du matériel*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/ocr/`, `app/build.gradle.kts`, `AndroidManifest.xml`
* **Tâches :**
  - [ ] Ajouter `com.google.mlkit:text-recognition` (modèle latin **bundled** 100 % hors-ligne) et la permission `CAMERA` / sélecteur photo.
  - [ ] Extraire les blocs et éléments ML Kit avec leurs `boundingBox` et reconstituer les lignes physiques par tri géométrique (tolérance verticale sur l'axe Y, puis tri gauche → droite sur X).
* **Critère de fin :** Un cliché de ticket hors-ligne restitue des lignes alignées `libellé ... montant`.

---

### `[ ]` `C08-P2` — Parseur déterministe de Tickets FR & Étiquettes Placard *(Vague 2 · `depends_on: C08-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~55 min · *parseur sur texte OCR bruité, corpus réel à constituer*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/ocr/` (`ParseReceiptText.kt`, `ParsePantryLabel.kt`)
* **Tâches :**
  - [ ] Mode **Ticket / Reçu** : extraire l'enseigne (premières lignes non vides), la date (`JJ/MM/AAAA`, `JJ-MM-AA`), le montant `TOTAL TTC` / `CB` en **centimes entiers (`Long`)** et les lignes d'articles achetés → enregistrer une `RECEIPT_ENTRY` dans `pending_actions`.
  - [ ] Mode **Scan Placard / Frigo** : extraire nom produit, poids/volume (`500g`, `1L`) et DLC éventuelle (`À consommer jusqu'au ...`) pour pré-remplir un ajout `pantry_items`.
* **Critère de fin :** Zéro flottant sur les montants monétaires ; création propre de `RECEIPT_ENTRY`.

---

### `[ ]` `C08-P3` — Validation 1-tap & Archivage `03 - Finances & Reçus/` + `pantry_items` *(Vague 3 · `depends_on: C08-P2`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~45 min · *CSV RFC 4180 + mises à jour croisées*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/ocr/` (`ConfirmReceiptAction.kt`, `OcrCaptureSheet.kt`)
* **Tâches :**
  - [ ] Étendre `PendingActionsCard` pour afficher le résumé du reçu (marchand, date, total € modifiable avant validation, case « Ajouter les articles alimentaires au placard »).
  - [ ] À la validation : ajouter une ligne échappée RFC 4180 dans `03 - Finances & Reçus/YYYY-MM.csv` (créer l'en-tête si nouveau mois), écrire la fiche `YYYY-MM-DD - <Marchand>.md` et incrémenter `pantry_items` si coché.
* **Critère de fin :** Archivage comptable et mise à jour du placard en un seul geste validé.

---

### `[ ]` `C08-P4` — **Pulse Tests : Corpus OCR Bruité & Intégrité CSV** *(Vague 4 · `depends_on: C08-P1..P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *fixtures OCR à fabriquer*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/ocr/`
* **Cas de tests obligatoires :**
  - [ ] Reconstitution géométrique de lignes légèrement inclinées (écart Y de quelques pixels entre le nom de l'article à gauche et le prix à droite).
  - [ ] Tickets FR bruités : distinction entre `SOUS-TOTAL`, `DONT TVA`, `REMISE -1,50` et le vrai `TOTAL A PAYER` ; confusion OCR fréquente (`12,5O €` → `1250` centimes).
  - [ ] Extraction de DLC formats FR (`18/12/26`, `18.12.2026`).
  - [ ] Échappement CSV RFC 4180 : marchand contenant une virgule, un point-virgule, des guillemets `"` ou un saut de ligne.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C08`

- [ ] Toutes les pulses `C08-P1` à `C08-P4` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** passer le téléphone en **mode Avion**, photographier un vrai ticket de caisse, vérifier le montant détecté dans `PendingActionsCard`, valider et vérifier `03 - Finances & Reçus/YYYY-MM.csv` dans Obsidian.
- [ ] Ligne `C08` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
