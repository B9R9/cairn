# Cairn

Agent personnel Android local-first (Kotlin + Jetpack Compose), pensé pour le Nothing Phone (3a) Lite.
La spécification complète est dans le dossier Drive « Cairn ».

## État actuel : socle

L'app a trois onglets (Aujourd'hui, Capture, Réglages), une base Room locale et un orchestrateur
de commandes sans LLM. **Réglages → Diagnostic système** vérifie que les briques système risquées
fonctionnent sur le téléphone :

1. **Prérequis** : notifications, batterie non restreinte, alarmes exactes.
2. **Alarme exacte + voix** : alarme `setExactAndAllowWhileIdle` téléphone verrouillé, annonce `TextToSpeech` avec atténuation de la musique.
3. **Vault Obsidian** : choix du dossier (Storage Access Framework) et écriture d'une note dans `00 - Inbox/`.
4. **Temps d'écran** : `UsageStatsManager`, top 5 du jour.

Le bouton « Copier le rapport » met tous les résultats dans le presse-papiers.

## Apps du catalogue

Onglet **Apps → Ajouter des apps** : 17 apps (Carnet, Papiers et entretien, École, Foyer…) qui s'activent une par une. Les illustrations (apps, plats, boissons) sont dessinées par le code : `AppArt.kt`, `DishArt.kt`, `DrinkArt.kt`.
Chacune est un `Module` dans `domains/modules` : ses sortes de fiches, les phrases du chat qu'elle comprend et ce qu'elle
en déduit. L'enregistrement, les rappels, les photos et les écrans sont communs. Pour apprendre une tournure, ajouter une
ligne à `app/src/main/resources/modules/tournures.txt`, et son exemple à `app/src/test/resources/modules/phrases.txt`.
Certaines apps cherchent en ligne, seulement après un tap : les sites acceptés sont dans `network_security_config.xml`.

**Notifications** (`domains/notifications`) : rappels à venir et reçus, réglage par app et heures calmes.

## Installer sur le téléphone

Chaque push sur `main` construit l'APK (GitHub Actions) et le publie dans la release **latest**
du dépôt. Depuis le téléphone : ouvrir la page Releases, télécharger `cairn-debug.apk`,
autoriser l'installation depuis le navigateur, installer. Les versions suivantes s'installent
par-dessus (même clé de signature debug, `app/debug.keystore`, à ne jamais utiliser pour une release publique).

## Compiler localement

```sh
./gradlew testDebugUnitTest assembleDebug
```
