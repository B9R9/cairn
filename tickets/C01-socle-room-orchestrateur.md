# Ticket Cycle `C01` — Socle Gradle, Base Room & Orchestrateur Déterministe

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[x] DONE`
* **Phase :** Phase 1 — Socle & Deuxième Cerveau
* **Prérequis (`depends_on`) :** `C00` (`[x]` acquis)
* **Débloque :** `C02`, `C03`, `C05`, `C11`
* **Branche cible :** `feat/C01-socle-room-orchestrateur`
* **Charge estimée (agent IA) :** ~2 h 25 cumulées · friction moyenne 2.4/5 (max 3/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : exécuter `C01-P1` seul en premier (configure KSP, Room et le runner de tests Gradle/CI).
2. **Vague 2** : exécuter `C01-P2` (Room) et `C01-P3` (`WaterfallOrchestrator`) — fichiers disjoints (`shared/db/` vs `shared/orchestrator/`), parallélisables.
3. **Vague 3** : exécuter `C01-P4` (shell Compose `app/` qui assemble la navigation et déplace l'écran Diagnostic dans Réglages).
4. **Vague 4 (Gate Tests)** : exécuter `C01-P5` pour verrouiller Room, FTS et le routage déterministe avant livraison.

---

## 2. Pulses à réaliser

### `[x]` `C01-P1` — Outillage Gradle & CI Tests *(Vague 1 · `depends_on: —`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~20 min · *versions KSP/Room à aligner, itérations CI*
* **Modèle assigné :** 🏠 local · GLM-4.7-Flash (`local_glm`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Fichiers cibles :** `build.gradle.kts`, `app/build.gradle.kts`, `.github/workflows/build-apk.yml`
* **Tâches :**
  - [x] Activer le plugin KSP compatible avec la version Kotlin du projet.
  - [x] Ajouter les dépendances `androidx.room:room-runtime`, `room-ktx`, `room-compiler` (KSP) et `androidx.work:work-runtime-ktx`.
  - [x] Ajouter les dépendances de test JVM : `junit:junit`, `org.robolectric:robolectric`, `org.jetbrains.kotlinx:kotlinx-coroutines-test`, `androidx.room:room-testing`, `androidx.test:core-ktx`.
  - [x] Ajouter l'étape `./gradlew --no-daemon testDebugUnitTest` avant `assembleDebug` dans `.github/workflows/build-apk.yml`.
* **Critère de fin :** `./gradlew testDebugUnitTest assembleDebug` compile et passe au vert.

---

### `[x]` `C01-P2` — Base `CairnDatabase` initiale (`pending_actions` & `vault_fts`) *(Vague 2 · `depends_on: C01-P1`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~25 min · *Room/FTS standard, vérifiable en JVM*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/db/` (≤ 350 lignes/fichier)
* **Tâches :**
  - [x] Créer `PendingActionEntity` (`id`, `type`: `MAIL_DRAFT` | `CALENDAR_EVENT` | `RECEIPT_ENTRY`, `payload_json`, `status`, `created_at`) et `PendingActionDao`.
  - [x] Créer la table virtuelle plein texte `VaultFtsEntity` (`doc_uri`, `title`, `folder`, `body`, `tags`, `updated_at`) et `VaultFtsDao` (requête `MATCH` + mise à jour par URI).
  - [x] Créer `CairnDatabase` (`cairn_local.db`) avec singleton d'initialisation thread-safe.
* **Critère de fin :** Génération KSP de `CairnDatabase_Impl` sans warning bloquant.

---

### `[x]` `C01-P3` — `WaterfallOrchestrator` & `DeterministicRouter` *(Vague 2 · `depends_on: C01-P1`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~25 min · *Kotlin pur, vérifiable en JVM*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/orchestrator/`
* **Tâches :**
  - [x] Définir les contrats immuables `UserInput`, `CairnResult` (succès déterministe, action en attente, fallback LLM, erreur) et `DeterministicRoute`.
  - [x] Implémenter `DeterministicRouter` évaluant par priorité une liste ordonnée de `DeterministicRoute` en ~0 ms.
  - [x] Implémenter `WaterfallOrchestrator` (Niveau 0 → port `LlmEnginePort` Niveau 1 stubbé non chargé → port `RemoteFallbackPort` Niveau 2 désactivé par défaut).
* **Critère de fin :** 0 Mo RAM alloué pour le LLM au démarrage ; compilation propre.

---

### `[x]` `C01-P4` — Shell applicatif `CairnApp` & Navigation Compose *(Vague 3 · `depends_on: C01-P2, C01-P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *Compose + Manifest, déplacement de l'écran Diagnostic existant*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/app/`
* **Tâches :**
  - [x] Créer `CairnApp : Application` exposant le conteneur léger de dépendances (`CairnDatabase`, `WaterfallOrchestrator`) et l'enregistrer dans `AndroidManifest.xml`.
  - [x] Structurer `MainActivity` avec une barre de navigation sobre à 3 entrées : **Aujourd'hui** (Dashboard), **Capture**, **Réglages**.
  - [x] Conserver intégralement l'écran de diagnostic matériel `C00` accessible depuis **Réglages → Diagnostic système**.
* **Critère de fin :** L'APK démarre sur le nouveau shell et l'écran Diagnostic reste 100 % fonctionnel.

---

### `[x]` `C01-P5` — **Pulse Tests : Socle Room, FTS & Orchestrateur** *(Vague 4 · `depends_on: C01-P2, C01-P3, C01-P4`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~35 min · *Robolectric + Room in-memory, réglages de test*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/shared/`
* **Cas de tests obligatoires :**
  - [x] Insertion, lecture par statut `PENDING`, confirmation et suppression dans `PendingActionDao` (Room in-memory sous Robolectric).
  - [x] Indexation et recherche plein texte dans `VaultFtsDao` (mots français accentués, préfixes, aucun résultat sur base vide).
  - [x] Priorité d'exécution de `WaterfallOrchestrator` : si une route Niveau 0 matche, `LlmEnginePort` n'est **jamais** invoqué.
  - [x] Cas limites : `UserInput` vide/espaces seuls, aucune route correspondante et Niveau 1 non configuré → réponse claire sans exception.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C01`

- [x] Toutes les pulses `C01-P1` à `C01-P5` sont cochées.
- [x] `./gradlew testDebugUnitTest assembleDebug` passe sans erreur.
- [x] **Validation Nothing Phone (3a) Lite :** mise à jour de `cairn-debug.apk` par-dessus `0.1.0-diag` sans perte des permissions accordées ; navigation entre les 3 onglets et accès au sous-écran Diagnostic OK.
- [x] Ligne `C01` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* 2026-12-17
* *Fin / PR :* 2026-12-17 · [PR #1](https://github.com/B9R9/cairn/pull/1)
* *Notes / Blocages :*
  * Validation appareil : test rapide par l'utilisateur, « cela semble marcher ».
  * Réalisé par Claude Opus 5.5 en direct, sans passer par les modèles assignés.
  * `vault_fts` est en **FTS4** : Room ne gère pas FTS5. Recherche insensible aux accents et à la casse (`unicode61`).
  * `MainActivity` est dans `app/` ; un `activity-alias` garde l'ancien nom pour le raccourci d'accueil et les commandes adb.
  * **Ne pas déplacer `CairnNotifListener`** hors de `dev.cairn.agent` (la roadmap le prévoit dans `domains/focus/`) : Android lie l'accès aux notifications au nom complet de la classe, l'accès serait perdu. À traiter en `C04`.
  * `LlmEnginePort` n'expose que `generate` ; `C11` ajoutera `state` et `unloadNow`.
  * Tests Robolectric en SDK 34 : le SDK 35 exige Java 21, la CI est en Java 17.
