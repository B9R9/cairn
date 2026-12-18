# Ticket Cycle `C02` — Deuxième Cerveau Obsidian (SAF, FTS5 & Capture Rapide)

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[?] REVIEW`
* **Phase :** Phase 1 — Socle & Deuxième Cerveau
* **Prérequis (`depends_on`) :** `C01`
* **Débloque :** `C04`, `C06`, `C07`, `C08`, `C09`, `C12`
* **Branche cible :** `feat/C02-vault-obsidian-capture`
* **Charge estimée (agent IA) :** ~4 h 25 cumulées · friction moyenne 3.2/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C02-P1` (couche SAF partagée `shared/vault/` et création des 6 dossiers Obsidian).
2. **Vague 2** : `C02-P2` (indexation incrémentale FTS) et `C02-P3` (capture voix/texte/presse-papiers + route Niveau 0) en parallèle.
3. **Vague 3** : `C02-P4` (`CairnQuickTileService` + UI `CaptureScreen`).
4. **Vague 4 (Gate Tests)** : `C02-P5` (tests anti-collision, perte SAF, FTS et cas limites presse-papiers).
5. **Vagues 5 à 7** : `C02-P6` (liste des notes), `C02-P7` (lecture d'une note), `C02-P8` (tests de consultation).

---

## 2. Pulses à réaliser

### `[x]` `C02-P1` — Écriture SAF résiliente & Templates Markdown *(Vague 1 · `depends_on: C01`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *SAF/DocumentFile difficile à simuler, abstraction à poser*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/vault/`
* **Tâches :**
  - [x] Gérer l'URI persistante SAF du vault et l'initialisation idempotente des 6 dossiers : `00 - Inbox`, `01 - Journal`, `02 - Sport & Gravel`, `03 - Finances & Reçus`, `04 - Références`, `05 - Cuisine & Courses`.
  - [x] Implémenter l'écriture sans conflit dans `00 - Inbox/` au format `YYYY-MM-DD_HHmmss - Cairn.md` (suffixe `-2`, `-3` si collision dans la même seconde).
  - [x] Générer le frontmatter YAML sobre (`created`, `source: voice|text|clipboard`, `tags`).
* **Critère de fin :** Création fiable des dossiers et fichiers Markdown via une abstraction injectable (`VaultGateway`) pour les tests.

---

### `[x]` `C02-P2` — Indexation incrémentale `vault_fts` & Recherche instantanée *(Vague 2 · `depends_on: C02-P1`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~35 min · *indexation incrémentale, dépend de la couche SAF*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/capture/` (`IndexVaultNotes.kt`, `SearchVaultNotes.kt`)
* **Tâches :**
  - [x] Scanner de manière incrémentale les fichiers `.md` du vault (comparaison `lastModified` pour ne réindexer que les notes modifiées et purger les notes supprimées).
  - [x] Indexer immédiatement toute note fraîchement créée par Cairn sans rescanner tout le vault.
  - [x] Exposer la recherche instantanée (< 50 ms, 0 LLM) par mots-clés/préfixes via `VaultFtsDao`.
* **Critère de fin :** Recherche plein texte instantanée fonctionnelle sur un vault existant.

---

### `[x]` `C02-P3` — Capture Voix (`SpeechRecognizer`), Texte & Presse-papiers *(Vague 2 · `depends_on: C02-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~45 min · *SpeechRecognizer et presse-papiers : comportement réel seulement sur appareil*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/capture/` (`CaptureQuickNote.kt`, `SpeechCaptureController.kt`)
* **Tâches :**
  - [x] Encapsuler `SpeechRecognizer` (`fr-FR`) avec gestion propre du cycle de vie et permission `RECORD_AUDIO`.
  - [x] Implémenter la lecture du presse-papiers au premier plan (`ClipboardManager`) et sa sauvegarde structurée dans `00 - Inbox/`.
  - [x] Enregistrer la route déterministe de capture dans `DeterministicRouter`.
* **Critère de fin :** Une entrée vocale, texte ou presse-papiers crée instantanément sa note horodatée dans `00 - Inbox/`.

---

### `[x]` `C02-P4` — Tuile rapide `CairnQuickTileService` & Écran `CaptureScreen` *(Vague 3 · `depends_on: C02-P2, C02-P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *TileService + Compose, rendu à confirmer sur Nothing OS*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Fichiers cibles :** `domains/capture/CairnQuickTileService.kt`, `domains/capture/CaptureScreen.kt`, `AndroidManifest.xml`
* **Tâches :**
  - [x] Déclarer `CairnQuickTileService` (`TileService`) dans le Manifest pour ouvrir en 1 tap le panneau de capture rapide (voix / texte / coller presse-papiers).
  - [x] Construire `CaptureScreen` en Compose : champ de saisie directe, bouton micro, bouton « Capturer le presse-papiers » et barre de recherche instantanée dans le vault (`vault_fts`).
* **Critère de fin :** Tuile ajoutable dans le panneau rapide Nothing OS et capture en moins de 2 secondes.

---

### `[x]` `C02-P5` — **Pulse Tests : Vault SAF, FTS5 & Capture** *(Vague 4 · `depends_on: C02-P1..P4`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~35 min · *fakes SAF à écrire*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/capture/` & `shared/vault/`
* **Cas de tests obligatoires :**
  - [x] Anti-collision : 3 captures déclenchées à la même seconde produisent `... - Cairn.md`, `... - Cairn-2.md`, `... - Cairn-3.md`.
  - [x] Échappement YAML valide même si le texte capturé contient `:`, `"`, `#` ou `---`.
  - [x] Perte/révocation de l'URI SAF : retour d'erreur typé (`VaultNotConfigured` / `VaultPermissionLost`) sans crash.
  - [x] Synchronisation incrémentale FTS : fichier ajouté, fichier modifié, fichier supprimé du vault.
  - [x] Presse-papiers vide, non textuel (image/URI) ou texte très long (> 50 Ko).
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

### `[x]` `C02-P6` — Liste des notes créées par Cairn *(Vague 5 · `depends_on: C02-P4`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~20 min
* **Fichiers cibles :** `shared/db/VaultFts.kt`, `domains/capture/CaptureScreen.kt`
* **Tâches :**
  - [x] Ajouter à `VaultFtsDao` une requête des notes taguées `cairn`, les plus récentes d'abord (sans la limite de 50 de la recherche, ou avec chargement de la suite).
  - [x] Sur `CaptureScreen`, afficher cette liste « Mes notes » (date, début du texte) quand le champ de recherche est vide.
* **Critère de fin :** Toute note capturée apparaît en tête de liste sans taper de recherche.

---

### `[x]` `C02-P7` — Lecture d'une note dans Cairn *(Vague 6 · `depends_on: C02-P6`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~30 min
* **Package cible :** `domains/capture/` (`ReadNoteScreen.kt`)
* **Tâches :**
  - [x] Un tap sur une note (liste ou recherche) ouvre son texte complet en lecture seule, sans le frontmatter, avec retour à la liste.
  - [x] Lire le fichier via `VaultGateway.read` pour montrer les modifications faites dans Obsidian ; message clair si la note a été supprimée ou l'accès au vault perdu.
  - [x] Garder un bouton « Ouvrir dans Obsidian » sur cet écran.
* **Critère de fin :** Une note se lit en entier sans quitter Cairn, même sans Obsidian.

---

### `[x]` `C02-P8` — **Pulse Tests : consultation des notes** *(Vague 7 · `depends_on: C02-P6, C02-P7`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~20 min
* **Cas de tests obligatoires :**
  - [x] La liste ne contient que les notes `cairn`, triées de la plus récente à la plus ancienne.
  - [x] Le frontmatter est retiré à l'affichage ; un `---` dans le corps est conservé.
  - [x] Note supprimée ou accès perdu : message, pas de crash.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C02`

- [x] Toutes les pulses `C02-P1` à `C02-P8` sont cochées.
- [x] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** ajout de la tuile rapide Cairn, dictée vocale d'une note, capture du presse-papiers, vérification de l'ouverture immédiate de la note dans Obsidian Android recherche instantanée, liste des notes et lecture d'une note dans Cairn.
- [ ] Ligne `C02` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* 2026-12-17
* *Fin / PR :* —
* *Notes / Blocages :*
  * Réalisé par Claude Sonnet 5.5 en direct, sans passer par les modèles assignés.
  * Pas de `SearchVaultNotes.kt` : l'écran appelle directement `VaultFtsDao.search`.
  * Non vérifié hors appareil : écriture SAF réelle, dictée, tuile Nothing OS, ouverture dans Obsidian, délai de recherche < 50 ms.
  * P6-P8 réalisés : requête `cairnNotes()` dans `VaultFtsDao`, liste « Mes notes » dans `CaptureScreen`, écran `ReadNoteScreen` avec `stripFrontmatter`, tests DAO et tests unitaires.
