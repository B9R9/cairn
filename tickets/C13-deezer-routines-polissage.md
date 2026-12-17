# Ticket Cycle `C13` — Pilotage Vocal Deezer, Routines Contextuelles & Durcissement Nothing OS (`v1.0.0`)

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[ ] TODO`
* **Phase :** Phase 4 — LLM Local (`llama.cpp` JNI) & Audio
* **Prérequis (`depends_on`) :** `C05`, `C11`, `C12`
* **Débloque :** Release complète **Cairn `v1.0.0`**
* **Branche cible :** `feat/C13-deezer-routines-polissage`
* **Charge estimée (agent IA) :** ~3 h 05 cumulées · friction moyenne 3.2/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C13-P1` (`MediaControllerBridge` Deezer + commandes média Niveau 0) et `C13-P2` (`SensorContextMonitor` Bluetooth/Wi-Fi/batterie/lieux + briefings vocaux TTS) en parallèle.
2. **Vague 2** : `C13-P3` (Dashboard unifié final, bannière de santé Nothing OS et passage en `v1.0.0`).
3. **Vague 3 (Gate Tests)** : `C13-P4` (tests média Deezer, anti-rebond capteurs et recette globale de bout en bout).

---

## 2. Pulses à réaliser

### `[ ]` `C13-P1` — `MediaControllerBridge` (Pilotage déterministe Deezer & Audio) *(Vague 1 · `depends_on: C05`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~50 min · *MediaSession/Deezer : comportement dépendant de l'app tierce*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/media/` (`MediaControllerBridge.kt`, `DeezerCommandRoute.kt`)
* **Tâches :**
  - [ ] Piloter en Niveau 0 (0 ms, sans LLM) la session active via `MediaSessionManager.getActiveSessions(ComponentName(context, CairnNotifListener::class.java))` : lecture, pause, morceau suivant, précédent.
  - [ ] Prévoir le repli automatique sur `AudioManager.dispatchMediaKeyEvent(KEYCODE_MEDIA_*)` si aucune session active n'est listée.
  - [ ] Ouvrir Deezer à froid sur Flow, les coups de cœur ou une recherche artiste/playlist via Deep Links `ACTION_VIEW` (`deezer://www.deezer.com/...` avec fallback `https://www.deezer.com/...`).
* **Critère de fin :** Pilotage vocal/texte instantané de Deezer en 0 Mo RAM LLM.

---

### `[ ]` `C13-P2` — `SensorContextMonitor` & Routines Contextuelles (Bluetooth, Wi-Fi, Batterie, Lieux) *(Vague 1 · `depends_on: C05, C12`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~55 min · *capteurs + anti-rebond, validation réelle*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/media/` (`SensorContextMonitor.kt`, `ContextualRoutineRunner.kt`), `AndroidManifest.xml`
* **Tâches :**
  - [ ] Écouter passivement (zéro polling GPS énergivore) les transitions configurées : connexion Bluetooth audio (voiture / casque gravel), réseau Wi-Fi / lieu connu (domicile / bureau) et seuil de batterie.
  - [ ] Appliquer un anti-rebond strict (cooldown configurable, ex. 30 min par routine) pour éviter toute répétition sur micro-coupure Bluetooth ou Wi-Fi.
  - [ ] Déclencher la routine associée : briefing audio TTS sobre via `VoiceSpeakerService` (prochain RDV/départ, rappel checklist) et/ou commande Deezer.
* **Critère de fin :** Déclenchement fiable à la connexion casque/voiture et consommation batterie veille négligeable.

---

### `[ ]` `C13-P3` — Dashboard Unifié, Garde-fous Nothing OS & Version `1.0.0` *(Vague 2 · `depends_on: C13-P1, C13-P2`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~35 min · *assemblage UI + version*
* **Modèle assigné :** 🏠 local · Qwen4-35B-A3B (`local_qwen4`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/app/`
* **Tâches :**
  - [ ] Harmoniser le Dashboard **Aujourd'hui** par ordre de priorité opérationnelle : 1) Bannière de santé Nothing OS (affichée uniquement si une permission critique ou le mode batterie *Non restreinte* est perdu), 2) Prochain départ actif, 3) Actions en attente de validation 1-tap, 4) Focus & Temps d'écran, 5) Sport/Gravel & Courses critiques.
  - [ ] Nettoyer tout vestige temporaire du prototype et passer `versionName` à `"1.0.0"` dans `app/build.gradle.kts` + mettre à jour `README.md`.
* **Critère de fin :** Expérience sobre, directe et fluide de bout en bout.

---

### `[ ]` `C13-P4` — **Pulse Tests : Pilotage Deezer, Anti-rebond Capteurs & Recette E2E** *(Vague 3 · `depends_on: C13-P1..P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~45 min · *tests transverses E2E*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/media/` & `app/`
* **Cas de tests obligatoires :**
  - [ ] Routage déterministe des commandes média FR (`mets pause`, `morceau suivant`, `lance mon Flow Deezer`, `joue Daft Punk sur Deezer`) → bonne action `MediaController` ou bon URI Deep Link généré, sans jamais charger le LLM.
  - [ ] Fallback `dispatchMediaKeyEvent` lorsque `getActiveSessions` renvoie une liste vide.
  - [ ] Anti-rebond `SensorContextMonitor` : 3 reconnexions Bluetooth en 10 minutes ne déclenchent le briefing vocal qu'une seule fois.
  - [ ] Suite d'intégration transverse sur `WaterfallOrchestrator` vérifiant l'absence de collision de mots-clés entre les 8 domaines (Capture, Agenda, Focus, Départs, Sport, Cuisine, Mails/Web, Média).
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert sur l'ensemble du projet.

---

## 3. Checklist de clôture du Cycle `C13` (Recette `v1.0.0`)

- [ ] Toutes les pulses `C13-P1` à `C13-P4` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` 100 % vert.
- [ ] **Validation finale Nothing Phone (3a) Lite :**
  - [ ] Connexion d'un casque/enceinte Bluetooth → briefing vocal sobre + pilotage Deezer (Flow / pause / suivant).
  - [ ] Vérification après 24 h d'usage réel : autonomie préservée, 0 Mo RAM LLM au repos, toutes les notes/journaux/listes synchronisés dans le Vault Obsidian.
- [ ] Ligne `C13` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
