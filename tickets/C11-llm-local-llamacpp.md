# Ticket Cycle `C11` — Moteur LLM Local (`llama.cpp` JNI ARM64) & Cycle de Vie RAM (45 s)

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[ ] TODO`
* **Phase :** Phase 4 — LLM Local (`llama.cpp` JNI) & Audio
* **Prérequis (`depends_on`) :** `C01`
* **Débloque :** `C12`, `C13`
* **Branche cible :** `feat/C11-llm-local-llamacpp`
* **Charge estimée (agent IA) :** ~3 h 45 cumulées · friction moyenne 3.8/5 (max 5/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C11-P1` (compilation CMake/NDK `arm64-v8a` de `llama.cpp` + pont JNI 4 threads CPU).
2. **Vague 2** : `C11-P2` (`LlmLifecycleController` : chargement à la demande, déchargement auto 45 s, `onTrimMemory`, vérification RAM et client optionnel Niveau 2).
3. **Vague 3** : `C11-P3` (écran Réglages modèle `.gguf` sur stockage UFS + statut mémoire + benchmark `tok/s`).
4. **Vague 4 (Gate Tests)** : `C11-P4` (tests déterministes du cycle de vie mémoire 45 s, pression RAM et annulation).

---

## 2. Pulses à réaliser

### `[ ]` `C11-P1` — Pont natif CMake / JNI `llama.cpp` (`arm64-v8a`, 4 threads) *(Vague 1 · `depends_on: C01`)*

* **Friction :** 🔴 5/5 · **Estimation agent IA :** ~90 min · *NDK/CMake + llama.cpp + JNI ARM64, build CI et modèle de 2 Go*
* **Modèle assigné :** 🟣 claude · Opus 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Fichiers cibles :** `app/src/main/cpp/`, `app/src/main/java/dev/cairn/agent/shared/llm/LlamaCppBridge.kt`, `app/build.gradle.kts`, `.github/workflows/build-apk.yml`
* **Tâches :**
  - [ ] Configurer NDK / CMake en ciblant `arm64-v8a` avec optimisations CPU ARMv8 (4 threads pour les cœurs Cortex-A78 du Dimensity 7300).
  - [ ] Exposer les méthodes JNI minimales thread-safe : `nativeLoadModel(path, ctxSize, threads)`, `nativeGenerate(systemPrompt, userPrompt, temp, maxTokens)`, `nativeAbort()`, `nativeUnloadModel()`.
  - [ ] Vérifier que le build NDK passe sur le runner Ubuntu de GitHub Actions (`build-apk.yml`).
* **Critère de fin :** Chargement, inférence et libération native complète d'un fichier `.gguf` (`Qwen 2.5 3B` / `Llama 3.2 3B` `Q4_K_M`).

---

### `[ ]` `C11-P2` — `LlmLifecycleController`, Garde-fou RAM & `RemoteFallbackClient` *(Vague 2 · `depends_on: C11-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~55 min · *concurrence, mémoire native, onTrimMemory*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/llm/` (`LlmLifecycleController.kt`, `RemoteFallbackClient.kt`, `CairnSystemPrompt.kt`)
* **Tâches :**
  - [ ] Implémenter le chargement paresseux (`loadModel()` uniquement au premier besoin) protégé par un `Mutex` d'inférence séquentielle et un contrôle `availMem` avant allocation (~2,4 Go libres requis).
  - [ ] Déclencher un timer d'inactivité de **45 secondes** après chaque inférence terminée appelant automatiquement `unloadModel()` pour redescendre à **0 Mo RAM LLM**.
  - [ ] Écouter `ComponentCallbacks2.onTrimMemory()` pour décharger immédiatement le modèle si Android réclame de la mémoire.
  - [ ] Encoder le prompt système de référence (`spec.md` §6) et le client optionnel `RemoteFallbackClient` (Niveau 2, désactivé par défaut, clé chiffrée Keystore si activé).
* **Critère de fin :** Cycle complet `0 Mo → Load (~2 Go) → Inférence → 45 s → 0 Mo` garanti.

---

### `[ ]` `C11-P3` — Écran Réglages Modèle GGUF & Diagnostic RAM *(Vague 3 · `depends_on: C11-P2`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *UI + import de fichier volumineux*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/llm/` (`LlmSettingsScreen.kt`)
* **Tâches :**
  - [ ] Permettre de pointer/importer un fichier `.gguf` stocké sur la mémoire interne UFS du téléphone, régler la fenêtre (`2048` ou `4096`) et voir l'état en direct (`Déchargé (0 Mo)` / `Chargé` / `Génération…`).
  - [ ] Ajouter un bouton « Tester le modèle » affichant la latence de chargement, la vitesse (`tok/s`) et un bouton « Décharger maintenant ».
* **Critère de fin :** Pilotage transparent de la RAM depuis l'interface.

---

### `[ ]` `C11-P4` — **Pulse Tests : Cycle de Vie Mémoire 45 s & Résilience OOM** *(Vague 4 · `depends_on: C11-P1..P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *horloge virtuelle + faux pont JNI*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/shared/llm/`
* **Cas de tests obligatoires :**
  - [ ] Horloge virtuelle `kotlinx-coroutines-test` : après une inférence, le modèle est toujours chargé à `t = 44 s` et déchargé exactement à `t = 45 s`.
  - [ ] Requête concurrente ou nouvelle requête à `t = 30 s` : pas de rechargement inutile et report du déchargement à `t_fin_2 + 45 s`.
  - [ ] Pression mémoire (`TRIM_MEMORY_RUNNING_LOW`) : déchargement natif immédiat dès la fin/annulation de la génération en cours.
  - [ ] RAM disponible insuffisante (`availMem` sous le seuil) ou chemin `.gguf` manquant : échec typé propre (`InsufficientRam` / `ModelNotConfigured`) sans crash natif.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C11`

- [ ] Toutes les pulses `C11-P1` à `C11-P4` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert (y compris compilation NDK en CI).
- [ ] **Validation Nothing Phone (3a) Lite :** copier `Qwen2.5-3B-Instruct-Q4_K_M.gguf` sur le stockage interne UFS, lancer le test depuis Réglages, mesurer les `tok/s`, attendre 45 s et vérifier le retour effectif de l'état et de la mémoire libre à 0 Mo LLM.
- [ ] Ligne `C11` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
