# Ticket Cycle `C12` — Contrats d'Outils JSON (8 Outils) & Enrichissement Cascade Niveau 1/2

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[ ] TODO`
* **Phase :** Phase 4 — LLM Local (`llama.cpp` JNI) & Audio
* **Prérequis (`depends_on`) :** `C02`, `C03`, `C04`, `C06`, `C07`, `C09`, `C11`
* **Débloque :** `C13`
* **Branche cible :** `feat/C12-contrats-json-cascade`
* **Charge estimée (agent IA) :** ~3 h 10 cumulées · friction moyenne 3.5/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C12-P1` (`JsonContractValidator` et schémas stricts pour les 8 outils de `spec.md` §4).
2. **Vague 2** : `C12-P2` (tâches structurées JSON `temp = 0.2`) et `C12-P3` (synthèse, traduction, recettes & coaching `temp = 0.6` + bascule Niveau 2 > 4096 tokens) en parallèle.
3. **Vague 3 (Gate Tests)** : `C12-P4` (validation anti-hallucination sur sorties 3B dégradées et repli garanti sur Niveau 0).

---

## 2. Pulses à réaliser

### `[ ]` `C12-P1` — `JsonContractValidator` & Schémas des 8 Outils *(Vague 1 · `depends_on: C11`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *schémas stricts pour 8 outils*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/llm/contracts/`
* **Tâches :**
  - [ ] Extraire proprement l'objet JSON même si le modèle 3B ajoute des balises ```` ```json ```` ou une ligne parasite.
  - [ ] Valider strictement les types, champs obligatoires, dates ISO et bornes pour les **8 outils** :
    1. `create_calendar_event(title, start_iso, duration_min, location)`
    2. `save_obsidian_note(folder, title, tags, body)`
    3. `draft_mail_replies(mail_id, option_positive, option_defer)`
    4. `log_sport_session(type, duration_min, distance_km, notes)`
    5. `send_coaching_nudge(category, message)`
    6. `update_pantry_stock(action, items[])`
    7. `propose_recipes(available_ingredients, pivot_ingredient, days_count)`
    8. `trigger_shopping_cart_automation(app_package, items_to_buy)`
  - [ ] Rejeter immédiatement tout nom d'outil hors liste ou dossier Obsidian hors des 6 dossiers autorisés.
* **Critère de fin :** 0 exécution d'un appel d'outil mal typé ou halluciné.

---

### `[ ]` `C12-P2` — Enrichissement Structuré (`temp = 0.2`) dans `WaterfallOrchestrator` *(Vague 2 · `depends_on: C12-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~55 min · *qualité des sorties du 3B non prévisible, prompts à itérer*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/shared/orchestrator/` & connecteurs domaines
* **Tâches :**
  - [ ] Nettoyer, taguer en YAML et classer les notes capturées lorsque demandé (`save_obsidian_note`).
  - [ ] Prendre le relais en Niveau 1 (`temp = 0.2`) quand une demande d'agenda, un texte OCR ticket/placard ou un mail extrait est trop ambigu pour la regex Niveau 0.
  - [ ] Générer les 2 options courtes de brouillons mails (*accord* / *report*, `draft_mail_replies`) et le tri intelligent par rayon de `shopping_list`, toujours soumis aux garde-fous de validation (`pending_actions`).
* **Critère de fin :** En cas d'échec ou d'absence du LLM, repli transparent sur la sauvegarde brute Niveau 0 (zéro perte de donnée).

---

### `[ ]` `C12-P3` — Synthèse, Traduction, Recettes & Coaching (`temp = 0.6`) + Bascule Niveau 2 *(Vague 2 · `depends_on: C12-P1`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~55 min · *idem, plus bascule Niveau 2*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/` (adaptateurs LLM par domaine)
* **Tâches :**
  - [ ] Activer les synthèses courtes (2–4 phrases max, faits en premier, zéro politesse superflue) : résumé presse-papiers en 3 points clés, digest groupé des notifications, synthèse mails/recherche web et traduction fluide.
  - [ ] Proposer 2–3 idées de recettes et le plan autour de l'aliment pivot en croisant stock disponible, dates courtes et charge sportive de la semaine (`propose_recipes`), plus débriefing gravel / challenge temps d'écran (`send_coaching_nudge`) et reformulation optionnelle des départs.
  - [ ] Basculer vers `RemoteFallbackClient` (Niveau 2) **uniquement** si l'option est activée par l'utilisateur et que l'entrée dépasse la fenêtre locale de 4096 tokens (longs fils de mails, synthèse web multi-sources).
* **Critère de fin :** Respect strict du ton Cairn et de la limite de 2–4 phrases.

---

### `[ ]` `C12-P4` — **Pulse Tests : Validation des 8 Contrats JSON & Repli Cascade** *(Vague 3 · `depends_on: C12-P1..P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *fakes LLM dégradés*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/shared/llm/contracts/` & `orchestrator/`
* **Cas de tests obligatoires :**
  - [ ] Cas nominaux et cas invalides pour chacun des **8 contrats JSON** (`duration_min <= 0`, `start_iso` invalide, dossier Obsidian inconnu `../../etc`, `action` stock inconnue, liste vide).
  - [ ] Sorties 3B réalistes bruitées : JSON entouré de ```` ```json ````, JSON tronqué au milieu, outil halluciné `delete_all_emails` → rejet propre.
  - [ ] Repli cascade : si `LlmEnginePort` renvoie un timeout, un JSON invalide ou `ModelNotConfigured`, la note ou l'action reste conservée par le Niveau 0 déterministe.
  - [ ] Bascule Niveau 2 : appelée uniquement si `tokens > 4096` **et** `remoteFallbackEnabled == true` ; jamais appelée sinon.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C12`

- [ ] Toutes les pulses `C12-P1` à `C12-P4` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** tester sur le téléphone avec le modèle 3B local un résumé de presse-papiers en 3 points, une demande d'agenda en langage libre, une suggestion de recette autour d'un aliment pivot et une traduction hors-ligne.
- [ ] Ligne `C12` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
