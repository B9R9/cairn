# Ticket Cycle `C10` — Automatisation Déterministe du Panier (`AccessibilityService`)

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[ ] TODO`
* **Phase :** Phase 3 — Cuisine, Placards, OCR, Mails & Web
* **Prérequis (`depends_on`) :** `C07`
* **Débloque :** Fin des fonctionnalités déterministes Niveau 0
* **Branche cible :** `feat/C10-automatisation-panier`
* **Charge estimée (agent IA) :** ~2 h 55 cumulées · friction moyenne 3.2/5 (max 5/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C10-P1` (machine à états pure Kotlin + garde-fou verrouillé `CheckoutGuard`).
2. **Vague 2** : `C10-P2` (`ShoppingCartAccessibilityService` + bouton d'arrêt immédiat) et `C10-P3` (mise à jour des statuts `shopping_list` + UI de lancement/rapport) en parallèle.
3. **Vague 3 (Gate Tests)** : `C10-P4` (tests exhaustifs de sûreté anti-paiement, timeouts et ruptures de stock).

---

## 2. Pulses à réaliser

### `[ ]` `C10-P1` — Machine à états Panier & Garde-fou `CheckoutGuard` *(Vague 1 · `depends_on: C07`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~45 min · *moteur pur Kotlin mais garde-fou critique*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/kitchen/cart/` (`CartAutomationStateMachine.kt`, `CheckoutGuard.kt`)
* **Tâches :**
  - [ ] Modéliser un arbre d'accessibilité abstrait (`UiNodeSnapshot`) pour rendre la machine à états testable à 100 % sur JVM sans émulateur.
  - [ ] Implémenter `CheckoutGuard` : inspecter tout écran avant chaque action ; si un libellé/ID évoque le tunnel de paiement (`payer`, `commander`, `valider la commande`, `paiement`, `carte bancaire`, `cb`, `checkout`, `place order`), bloquer immédiatement tout clic et passer à `STOPPED_BEFORE_CHECKOUT`.
  - [ ] Implémenter les étapes déterministes : ouverture recherche → saisie article → sélection correspondance → clic ajout panier → article suivant → arrêt final sur la vue panier.
* **Critère de fin :** Moteur pur Kotlin déterministe avec timeout par étape (5 s max).

---

### `[ ]` `C10-P2` — `ShoppingCartAccessibilityService` & Arrêt d'urgence *(Vague 2 · `depends_on: C10-P1`)*

* **Friction :** 🔴 5/5 · **Estimation agent IA :** ~60 min · *AccessibilityService : dépend des apps tierces, aucune validation hors appareil*
* **Modèle assigné :** 🟣 claude · Opus 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Fichiers cibles :** `domains/kitchen/cart/ShoppingCartAccessibilityService.kt`, `res/xml/shopping_accessibility_service.xml`, `AndroidManifest.xml`
* **Tâches :**
  - [ ] Restreindre la configuration XML d'accessibilité aux seuls packages d'applications de courses autorisés par l'utilisateur (le service reste totalement passif le reste du temps).
  - [ ] Afficher une notification de contrôle permanent pendant l'exécution (« Remplissage panier : 4/9 — **STOP** ») et interrompre l'automate dès que l'utilisateur reprend la main ou quitte l'app cible.
* **Critère de fin :** Aucun impact performance/batterie hors session de remplissage lancée manuellement.

---

### `[ ]` `C10-P3` — Synchronisation `shopping_list` & Écran de Rapport Panier *(Vague 2 · `depends_on: C10-P1`)*

* **Friction :** 🟢 2/5 · **Estimation agent IA :** ~30 min · *mises à jour de statuts*
* **Modèle assigné :** 🏠 local · GLM-4.7-Flash (`local_glm`) · *secours :* 🔷 agy · Hydrogen medium (`agy_code_hydrogen`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/kitchen/cart/` (`RunCartAutomation.kt`, `CartAutomationReportSheet.kt`)
* **Tâches :**
  - [ ] Passer chaque article confirmé de `TO_BUY` à `ADDED_TO_CART` dans `shopping_list` au fil de l'exécution.
  - [ ] Conserver en `TO_BUY` les articles introuvables/indisponibles et afficher à la fin un récapitulatif clair (« 7 ajoutés au panier · 2 à choisir manuellement · Arrêté avant paiement »).
* **Critère de fin :** État `shopping_list` cohérent même en cas d'arrêt à mi-parcours.

---

### `[ ]` `C10-P4` — **Pulse Tests : Sûreté `CheckoutGuard` & Machine à États** *(Vague 3 · `depends_on: C10-P1..P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *corpus d'écrans de paiement à construire*
* **Modèle assigné :** 🟣 claude · Opus 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/kitchen/cart/`
* **Cas de tests obligatoires :**
  - [ ] **Invariant critique anti-paiement** : corpus de 20+ écrans simulés de paiement/validation FR & EN (casse variée, accents, boutons partiellement masqués) → `CheckoutGuard` déclenche **toujours** l'arrêt immédiat avec 0 action de clic émise.
  - [ ] Produit introuvable ou en rupture de stock → passage propre à l'article suivant sans blocage infini.
  - [ ] Gel réseau de l'application de courses (> 5 s sans changement d'arbre UI) → timeout propre et conservation des articles déjà marqués `ADDED_TO_CART`.
  - [ ] Changement de package au premier plan (appel entrant ou retour accueil) → arrêt immédiat de l'automate.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C10`

- [ ] Toutes les pulses `C10-P1` à `C10-P4` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** lancer le remplissage sur une liste de 3 articles, vérifier le bouton **STOP** immédiat, puis relancer jusqu'à la fin et vérifier l'arrêt net sur le panier sans jamais entrer dans le tunnel de paiement.
- [ ] Ligne `C10` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
