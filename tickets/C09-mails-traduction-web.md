# Ticket Cycle `C09` — Mails & Messages (IMAP, Extractions), Traduction & Recherche Web

← [Retour à l'Index des Cycles](INDEX.md) · Réf. : [roadmap.md](../roadmap.md) · [spec.md](../spec.md)

* **Statut du cycle :** `[ ] TODO`
* **Phase :** Phase 3 — Cuisine, Placards, OCR, Mails & Web
* **Prérequis (`depends_on`) :** `C01`, `C02`, `C03`, `C04`, `C06`
* **Débloque :** `C12`
* **Branche cible :** `feat/C09-mails-traduction-web`
* **Charge estimée (agent IA) :** ~3 h 10 cumulées · friction moyenne 3.2/5 (max 4/5) · échelle dans [INDEX.md](INDEX.md#échelles-friction--estimation)

---

## 1. Quoi faire et dans quel ordre ?

1. **Vague 1** : `C09-P1` (connecteur IMAP lecture seule + filtrage d'urgence + intégration journal) et `C09-P2` (recherche Web `OkHttp` cachée SQLite + entrée traduction menu partage + `04 - Références/`) en parallèle.
2. **Vague 2** : `C09-P3` (extracteurs regex 2FA/colis/dates sur mails & notifications + validation 1-tap `MAIL_DRAFT`).
3. **Vague 3 (Gate Tests)** : `C09-P4` (décodage MIME, faux positifs regex 2FA, cache TTL Web et garde-fou zéro envoi SMTP).

---

## 2. Pulses à réaliser

### `[ ]` `C09-P1` — Connecteur IMAP sécurisé, Filtrage d'Urgence & Bilan Journal *(Vague 1 · `depends_on: C01..C06`)*

* **Friction :** 🟠 4/5 · **Estimation agent IA :** ~60 min · *IMAP + Keystore, serveur réel requis pour valider*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🟣 claude · Opus 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/mail/` (`ImapReadConnector.kt`, `RankMailUrgency.kt`), `app/build.gradle.kts`
* **Tâches :**
  - [ ] Stocker l'hôte IMAP, l'identifiant et le mot de passe d'application chiffrés via le Keystore Android (jamais en clair).
  - [ ] Synchroniser en lecture seule (`FOLDER.READ_ONLY`) les messages récents avec timeout strict (10 s) et taille de corps plafonnée.
  - [ ] Classer l'urgence en déterministe (expéditeurs prioritaires, réponse directe vs newsletter `List-Unsubscribe`) et injecter le compteur/récap dans `MorningBriefWorker` & `EveningJournalWorker`.
* **Critère de fin :** Lecture IMAP fiable et zéro méthode d'envoi SMTP présente dans le code.

---

### `[ ]` `C09-P2` — Recherche Web (`OkHttp` + Cache SQLite), Entrée Traduction & `04 - Références/` *(Vague 1 · `depends_on: C01, C02`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~45 min · *OkHttp + cache + intents de partage*
* **Modèle assigné :** 🔷 agy · Hydrogen medium (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/mail/` (`CachedWebSearch.kt`, `ShareTextEntryActivity.kt`), `AndroidManifest.xml`
* **Tâches :**
  - [ ] Ajouter `OkHttp` + une table Room `web_search_cache` (`query_hash`, `results_json`, `fetched_at`, `ttl_millis`) pour éviter tout appel réseau redondant.
  - [ ] Déclarer une cible légère `ACTION_PROCESS_TEXT` et `ACTION_SEND` (`text/plain`) dans le Manifest (« Cairn : Traduire / Résumer ») avec détection locale de la langue source.
  - [ ] Permettre de sauvegarder en 1 tap une synthèse web ou une traduction utile dans `04 - Références/`.
* **Critère de fin :** Requêtes web mises en cache SQLite et menu contextuel Android fonctionnel dans n'importe quelle app.

---

### `[ ]` `C09-P3` — Extracteurs déterministes (2FA, Colis, Dates) & Flux `MAIL_DRAFT` *(Vague 2 · `depends_on: C09-P1`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~45 min · *regex haute précision, risque de faux positifs*
* **Modèle assigné :** 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *secours :* 🟣 claude · Sonnet 5.5 (`claude_code_task`)
* **Package cible :** `app/src/main/java/dev/cairn/agent/domains/mail/` (`ExtractStructuredSignals.kt`, `ConfirmMailDraftAction.kt`)
* **Tâches :**
  - [ ] Implémenter les extracteurs regex appliqués à la fois aux mails IMAP et aux messages reçus par `CairnNotifListener` : codes 2FA/OTP (avec action notification « Copier le code »), numéros de suivi colis (Colissimo, Chronopost, Mondial Relay, La Poste, DHL, UPS) et échéances datées.
  - [ ] Gérer `MAIL_DRAFT` dans `pending_actions` (2 gabarits courts : *Accord* / *Report*) : la validation ouvre le client mail pré-rempli (`ACTION_SENDTO`) ou dépose un brouillon IMAP `/Drafts` — **jamais d'envoi automatique**.
* **Critère de fin :** Garde-fou de sécurité respecté à 100 % ; extraction instantanée des codes et colis.

---

### `[ ]` `C09-P4` — **Pulse Tests : MIME, Précision Regex 2FA, Cache Web & Zéro SMTP** *(Vague 3 · `depends_on: C09-P1..P3`)*

* **Friction :** 🟡 3/5 · **Estimation agent IA :** ~40 min · *fixtures MIME + MockWebServer*
* **Modèle assigné :** 🟣 claude · Sonnet 5.5 (`claude_code_task`) · *secours :* 🔷 agy · Hydrogen high (`agy_code_hydrogen`) · *tests : modèle fermé obligatoire*
* **Package cible :** `app/src/test/java/dev/cairn/agent/domains/mail/`
* **Cas de tests obligatoires :**
  - [ ] Décodage propre d'e-mails `multipart/alternative`, `quoted-printable` et sujets encodés `=?UTF-8?B?...?=`.
  - [ ] Précision regex 2FA : extrait `Votre code de vérification : 849201`, mais **ignore** une année (`2026`), un code postal (`75011 Paris`), un montant (`1450 €`) ou un numéro de commande long.
  - [ ] Cache SQLite Web (`MockWebServer`) : 2e requête identique avant expiration TTL → 0 appel HTTP ; après TTL → rafraîchissement.
  - [ ] Invariant de sécurité : tant qu'une `MAIL_DRAFT` est `PENDING` ou `REJECTED`, aucune écriture externe ni `Intent` n'est émis.
* **Critère de fin :** `./gradlew testDebugUnitTest` 100 % vert.

---

## 3. Checklist de clôture du Cycle `C09`

- [ ] Toutes les pulses `C09-P1` à `C09-P4` sont cochées.
- [ ] `./gradlew testDebugUnitTest assembleDebug` vert.
- [ ] **Validation Nothing Phone (3a) Lite :** sélection d'un texte anglais dans le navigateur → menu contextuel « Cairn » → archivage dans `04 - Références/` ; réception d'un message contenant un code OTP → détection et copie en 1 tap.
- [ ] Ligne `C09` passée à `[x]` dans [tickets/INDEX.md](INDEX.md).

## 4. Journal & Notes
* *Début :* —
* *Fin / PR :* —
* *Notes / Blocages :* —
