# Index de Suivi des Cycles & Tickets — **Cairn**

Ce fichier est le **tableau de bord maître** d'avancement du projet ([spec.md](../spec.md) · [roadmap.md](../roadmap.md)).  
Chaque cycle possède son propre fichier de tickets détaillé dans `tickets/Cxx-*.md` décrivant chaque pulse, quoi faire, dans quel ordre, et comment valider.

---

## 1. Convention des statuts

| Icône / Code | Signification | Quand passer à cet état |
| :--- | :--- | :--- |
| `[ ]` `TODO` | À faire | Dépendances satisfaites ou en attente |
| `[~]` `IN_PROGRESS` | En cours | Branche du cycle ouverte, au moins une pulse démarrée |
| `[?]` `REVIEW` | À valider sur appareil | Toutes les pulses + Pulse Tests vertes en local/CI, test APK Nothing Phone en cours |
| `[x]` `DONE` | Terminé & livré | PR mergée sur `main` et APK validé |
| `[!]` `BLOCKED` | Bloqué | Point dur technique ou dépendance cassée (noté dans le fichier du cycle) |

---

## Échelles friction & estimation

**Indice de friction (1–5)** : probabilité qu'un agent IA soit freiné ou doive être repris par vous, indépendamment de la taille du code.

| Indice | Niveau | Signification typique |
| :---: | :--- | :--- |
| 🟢 1 | Nulle | Config ou code pur, vérifiable en un `./gradlew` |
| 🟢 2 | Faible | Code Android standard, entièrement vérifiable en tests JVM |
| 🟡 3 | Moyenne | Framework Android (permissions, SAF, Robolectric) ou logique à nombreux cas limites |
| 🟠 4 | Élevée | Comportement réel seulement sur le téléphone (alarmes, notifications, micro, capteurs) ou service externe |
| 🔴 5 | Très élevée | NDK/JNI ou AccessibilityService : build ou validation difficile hors appareil, dépend d'apps tierces |

**Estimation agent IA** : durée d'horloge pour un agent autonome (lecture du code, écriture, builds et correction des échecs de tests), **hors validation manuelle sur le téléphone**. Ce sont des ordres de grandeur, à recalibrer avec les durées réelles notées dans chaque journal de cycle.

**Total :** ~40 h 00 d'agent cumulées sur 58 pulses (friction moyenne 3.0/5), soit environ 7 jours de travail à 6 h d'agent effectives par jour, séquentiellement. Les pulses d'une même vague peuvent tourner en parallèle.

---

## Attribution des modèles

Chaque pulse a un **modèle principal** et un **modèle de secours** (voir la ligne `Modèle assigné` dans chaque ticket). Principe : les pulses à faible friction vont aux modèles locaux (0 quota), les pulses à friction élevée ou critiques en sécurité vont à Claude.

| Famille | Modèle | Outil MCP | Usage principal |
| :--- | :--- | :--- | :--- |
| 🏠 local | GLM-4.7-Flash | `local_glm` | Config, schémas Room/DAO, tâches agentiques simples |
| 🏠 local | Qwen4-35B-A3B | `local_qwen4` | Code pur, UI Compose, génération Markdown (jamais les tests) |
| 🔷 agy | Gemini 4 Hydrogen (medium / high) | `agy_code_hydrogen` | Intégration Android standard (medium) ou délicate (high) |
| 🟣 claude | Sonnet 5.5 | `claude_code_task` | Friction 4 critique, logique de sécurité, cas limites nombreux |
| 🟣 claude | Opus 5.5 | `claude_code_task` | Friction 5 (NDK/JNI, AccessibilityService) et dernier recours |

**Règle tests :** toutes les pulses de tests (`Cxx-P5` / dernière pulse de chaque cycle) sont confiées à un modèle fermé (Claude ou agy), jamais à un modèle local. Sonnet 5.5 par défaut ; Hydrogen high quand le code du cycle a surtout été écrit par Claude (`C11`, `C12`), pour que testeur et auteur diffèrent ; Opus 5.5 pour `C10-P4` (garde-fou anti-paiement).

**Règle d'escalade :** le modèle principal échoue deux fois sur la même pulse (build ou tests rouges) → relancer avec le modèle de secours. Si le secours échoue aussi → diagnostic avec Gemini 4 Argon (`agy_brain_argon`), puis reprise par Claude Opus. Les revues d'architecture et le découpage d'un cycle restent confiés à Argon.

**Répartition :** 16 pulses locales, 21 agy, 21 claude sur 58.

> [!NOTE]
> Nemotron n'est pas exposé par les outils MCP disponibles (seuls `local_glm`, `local_qwen4`, `local_code_worker`, `local_inkling`, `local_olala` existent). Il n'est donc assigné à aucune pulse. Dites-moi comment l'appeler et je l'ajoute.

---

## Périmètre MVP

**Objectif :** un Cairn utilisable tous les jours sans LLM (Niveau 0 déterministe, 0 Mo de RAM LLM) : capturer, planifier, filtrer le bruit, être guidé au départ.

| Ordre | Cycle | Apport | Estimation agent IA | Friction moy. |
| :---: | :---: | :--- | :---: | :---: |
| 1 | [`C01`](C01-socle-room-orchestrateur.md) | Socle Room, orchestrateur, tests en CI, navigation | ~2 h 25 | 2,4 |
| 2 | [`C02`](C02-vault-obsidian-capture.md) | Capture voix/texte/presse-papiers vers Obsidian, tuile rapide, recherche | ~3 h 15 | 3,2 |
| 2 | [`C03`](C03-agenda-pending-actions.md) | Agenda en français + validation en 1 tap | ~2 h 35 | 3,0 |
| 2 | [`C05`](C05-departs-vocaux-tts.md) | Départs vocaux `T-60` / `T-30` / `T-10` + checklist | ~3 h 20 | 3,0 |
| 3 | [`C04`](C04-focus-notifs-temps-ecran.md) | Digest de notifications + challenge temps d'écran (requiert `C02`) | ~3 h 05 | 2,8 |

**Total MVP :** ~14 h 40 d'agent, 24 pulses. Les cycles de même ordre sont indépendants et peuvent tourner en parallèle après `C01`.

**Hors MVP (v1+) :** `C06` sport et journal, `C07` cuisine, `C08` OCR, `C09` mails/web, `C10` panier, `C11`–`C13` LLM local, contrats JSON et Deezer.

**Définition de « MVP terminé » :** `C01`, `C02`, `C03`, `C04`, `C05` à `[x]`, et usage réel d'une semaine sur le Nothing Phone (3a) Lite sans perte de permissions ni d'alarme manquée.

*Pour retirer `C04` du MVP, supprimer sa ligne et ramener le total à ~11 h 35 (19 pulses).*

---

## 2. Quoi faire et quand ? (Ordre d'exécution opérationnel)

Ne lance un cycle que lorsque tous ses prérequis (`Prérequis`) sont `[x] DONE`. À l'intérieur d'un cycle, exécute les **Vagues dans l'ordre numérique** (`Vague 1` → `Vague 2` → … → `Pulse Tests`), en parallélisant uniquement les pulses d'une **même vague**.

1. **Étape immédiate (Jalon Socle — obligatoire en premier) :**
   - 👉 **Lancer [`C01`](C01-socle-room-orchestrateur.md)** : pose Room, FTS5, `WaterfallOrchestrator`, la structure par domaines et les tests en CI. *Rien d'autre ne doit démarrer avant `C01`.*
2. **Palier A — Premiers usages quotidiens (débloqués dès `C01` terminé) :**
   - Ordre conseillé : **[`C02`](C02-vault-obsidian-capture.md)** *(Capture Obsidian & Tuile rapide)* → **[`C03`](C03-agenda-pending-actions.md)** *(Agenda FR & validation 1-tap)* → **[`C05`](C05-departs-vocaux-tts.md)** *(Départs vocaux `T-60`/`T-30`/`T-10`)*.
   - *(Note : `C02`, `C03`, `C05` et `C11` sont techniquement indépendants entre eux dès `C01` fini).*
3. **Palier B — Hygiène numérique, Sport & Placards (débloqués dès `C02` terminé) :**
   - Ordre conseillé : **[`C04`](C04-focus-notifs-temps-ecran.md)** *(Digest notifs & Temps d'écran)* → **[`C06`](C06-sport-gravel-journal.md)** *(Sport/Gravel & Journal du soir, requiert `C04`)* → **[`C07`](C07-cuisine-placards-courses.md)** *(Placards, Menu pivot & Liste de courses)*.
4. **Palier C — Capteurs avancés, Mails & Automatisation (débloqués par `C03`, `C06`, `C07`) :**
   - Ordre conseillé : **[`C08`](C08-ocr-mlkit-tickets-placards.md)** *(OCR ML Kit tickets & placards)* → **[`C09`](C09-mails-traduction-web.md)** *(Mails IMAP, 2FA/colis, Traduction & Web)* → **[`C10`](C10-automatisation-panier.md)** *(Automatisation panier Accessibility + `CheckoutGuard`)*.
   - *À la fin du Palier C, 100 % de l'application fonctionne déjà en mode déterministe Niveau 0 (0 Mo RAM LLM).*
5. **Palier D — Intelligence locale 3B & Pilotage vocal final :**
   - Ordre obligatoire : **[`C11`](C11-llm-local-llamacpp.md)** *(Moteur `llama.cpp` JNI + déchargement 45 s)* → **[`C12`](C12-contrats-json-cascade.md)** *(8 contrats JSON & enrichissement cascade Niveau 1/2)* → **[`C13`](C13-deezer-routines-polissage.md)** *(Pilotage Deezer, routines Bluetooth/Wi-Fi/lieux & release `v1.0.0`)*.

---

## 3. Tableau de suivi global des Cycles

*En validation sur appareil : **`C02`** · prochain cycle à lancer ensuite : **`C03`***

| État | Cycle | Phase | Fichier de tickets | Prérequis | Avancement Pulses | Pulse Tests | Validation Appareil | Friction moy. | Estimation agent IA | Modèles (local / agy / claude) |
| :---: | :---: | :---: | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `[x]` | **`C00`** | Pré-socle | *(Prototype diagnostic acquis `0.1.0-diag`)* | — | `5 / 5` | `[x]` | `[x]` Nothing Phone (3a) Lite | — | — | — |
| `[x]` | **`C01`** | Phase 1 | [C01 — Socle Room, FTS5 & Orchestrateur](C01-socle-room-orchestrateur.md) | `C00` | `5 / 5` | `[x]` `C01-P5` | `[x]` Nothing Phone (3a) Lite | 2.4/5 (max 3) | ~2 h 25 | 3 / 1 / 1 |
| `[?]` | **`C02`** | Phase 1 | [C02 — Vault Obsidian SAF, FTS5 & Capture](C02-vault-obsidian-capture.md) | `C01` | `5 / 5` | `[x]` `C02-P5` | `[ ]` | 3.2/5 (max 4) | ~3 h 15 | 1 / 3 / 1 |
| `[ ]` | **`C03`** | Phase 1 | [C03 — Agenda Déterministe & Pending Actions](C03-agenda-pending-actions.md) | `C01` | `0 / 4` | `[ ]` `C03-P4` | `[ ]` | 3.0/5 (max 3) | ~2 h 35 | 1 / 2 / 1 |
| `[ ]` | **`C04`** | Phase 2 | [C04 — Digest Notifications & Temps d'Écran](C04-focus-notifs-temps-ecran.md) | `C01`, `C02` | `0 / 5` | `[ ]` `C04-P5` | `[ ]` | 2.8/5 (max 4) | ~3 h 05 | 2 / 2 / 1 |
| `[ ]` | **`C05`** | Phase 2 | [C05 — Départs Vocaux T-60/T-30/T-10 & TTS](C05-departs-vocaux-tts.md) | `C01` | `0 / 5` | `[ ]` `C05-P5` | `[ ]` | 3.0/5 (max 4) | ~3 h 20 | 2 / 1 / 2 |
| `[ ]` | **`C06`** | Phase 2 | [C06 — Sport, Gravel & Journal Quotidien](C06-sport-gravel-journal.md) | `C02`, `C04` | `0 / 5` | `[ ]` `C06-P5` | `[ ]` | 2.8/5 (max 4) | ~3 h 05 | 2 / 1 / 2 |
| `[ ]` | **`C07`** | Phase 3 | [C07 — Placards, Menu Pivot & Liste de Courses](C07-cuisine-placards-courses.md) | `C01`, `C02` | `0 / 5` | `[ ]` `C07-P5` | `[ ]` | 2.2/5 (max 3) | ~3 h 00 | 3 / 1 / 1 |
| `[ ]` | **`C08`** | Phase 3 | [C08 — OCR Local ML Kit (Tickets & Placards)](C08-ocr-mlkit-tickets-placards.md) | `C02`, `C03`, `C07` | `0 / 4` | `[ ]` `C08-P4` | `[ ]` | 3.5/5 (max 4) | ~3 h 10 | 0 / 2 / 2 |
| `[ ]` | **`C09`** | Phase 3 | [C09 — Mails & Messages, Traduction & Web](C09-mails-traduction-web.md) | `C01`–`C04`, `C06` | `0 / 4` | `[ ]` `C09-P4` | `[ ]` | 3.2/5 (max 4) | ~3 h 10 | 0 / 2 / 2 |
| `[ ]` | **`C10`** | Phase 3 | [C10 — Automatisation Panier (Accessibility)](C10-automatisation-panier.md) | `C07` | `0 / 4` | `[ ]` `C10-P4` | `[ ]` | 3.2/5 (max 5) | ~2 h 55 | 1 / 0 / 3 |
| `[ ]` | **`C11`** | Phase 4 | [C11 — Moteur LLM Local (`llama.cpp` JNI & 45s)](C11-llm-local-llamacpp.md) | `C01` | `0 / 4` | `[ ]` `C11-P4` | `[ ]` | 3.8/5 (max 5) | ~3 h 45 | 0 / 2 / 2 |
| `[ ]` | **`C12`** | Phase 4 | [C12 — Contrats JSON (8 outils) & Cascade Niv. 1/2](C12-contrats-json-cascade.md) | `C02`–`C04`, `C06`, `C07`, `C09`, `C11` | `0 / 4` | `[ ]` `C12-P4` | `[ ]` | 3.5/5 (max 4) | ~3 h 10 | 0 / 2 / 2 |
| `[ ]` | **`C13`** | Phase 4 | [C13 — Pilotage Deezer, Routines & Polissage v1.0](C13-deezer-routines-polissage.md) | `C05`, `C11`, `C12` | `0 / 4` | `[ ]` `C13-P4` | `[ ]` | 3.2/5 (max 4) | ~3 h 05 | 1 / 2 / 1 |

**Progression globale :** `2 / 14` cycles terminés (`C00` et `C01` validés · `10 / 58` pulses terminées).

---

## 4. Routine de mise à jour (à suivre à chaque session)

1. **Au démarrage d'un cycle** : passer sa ligne à `[~]` dans ce fichier `INDEX.md` et noter la date de début dans `tickets/Cxx-*.md`.
2. **À chaque pulse terminée** : cocher les sous-tâches et l'en-tête `[x] Cxx-Py` dans `tickets/Cxx-*.md`, puis incrémenter `Avancement Pulses` ici (`1 / 5`, `2 / 5`…).
3. **Après la Pulse Tests** : cocher `Pulse Tests` (`[x] Cxx-Pn`), passer le cycle à `[?]` le temps de tester `cairn-debug.apk` sur le Nothing Phone (3a) Lite.
4. **À la validation finale** : cocher `Validation Appareil`, passer le cycle à `[x]` et mettre à jour *Prochain cycle à lancer*.
