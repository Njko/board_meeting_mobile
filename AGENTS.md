# Consignes pour les agents de code

Board Meeting Mobile : version Kotlin Multiplateforme (Compose Multiplatform) du site [board_meeting](https://github.com/Njko/board_meeting), jeux de société classiques entre amis. Cibles : Android (priorité actuelle), iOS, Windows, Linux, macOS. Code, commentaires, interface et commits **en français**, comme le projet d'origine.

## Commandes

```bash
./gradlew :shared:desktopTest        # tests du code commun, après toute modification de shared/ (et captures des écrans de jeu)
./gradlew :androidApp:assembleDebug  # APK de debug
./gradlew :desktopApp:run            # version ordinateur
```

## Structure

| Chemin | Rôle |
| --- | --- |
| `shared/src/commonMain/.../jeux/` | Catalogue des jeux et règles, **code pur** sans Compose ni plateforme (testé dans `commonTest`) |
| `shared/src/commonMain/.../jeux/bataille/Bataille.kt` | Touché-coulé : portage de `js/bataille.js` (grille, flotte, tirs, empreinte, vérification) |
| `shared/src/commonMain/.../jeux/bataille/Placement.kt` | Placement de la flotte : état et actions, chaque action renvoie un message à annoncer |
| `shared/src/commonMain/.../partie/` | Code de partie, prénoms, jetons (`js/partie.js`), SHA-256 et QR code en Kotlin pur, hasard cryptographique et stockage local (`expect`/`actual`) |
| `shared/src/commonMain/.../jeux/bataille/Table.kt`, `SessionBataille.kt`, `Sauvegarde.kt` | Partie à deux en ligne : portage de `js/table.js`, déroulement côté hôte et côté invité, sauvegarde pour reprendre la partie |
| `shared/src/commonMain/.../liaison/` | Liaison pair-à-pair compatible avec le site : Trystero 0.27 (relais Nostr, WebRTC, poignée de main, trames) réécrit en Kotlin ; la plateforme fournit crypto, WebSocket et WebRTC (`Plateforme.kt`) |
| `shared/src/jvmCommunMain/.../liaison/` | Partagé Android + ordinateur : crypto JCA (dont Schnorr BIP-340), WebSocket OkHttp, TURN |
| `shared/src/commonMain/.../reseau/` | Paramètres réseau du site (APP_ID, relais) et `plateformeLiaison()` par plateforme (`expect`/`actual`, null sur iOS pour l'instant) |
| `shared/src/commonMain/.../ui/bataille/` | Touché-coulé : `TableJeu.kt` (écran de jeu sans défilement, trois vues `VueCombat`), `PosteTir.kt` (manivelles, tambours, bouton Feu dessinés), `Plateau.kt`, `TableauNavires.kt`, `PanneauPlacement.kt` |
| `shared/src/commonMain/.../son/` | Bruitages synthétisés en Kotlin pur (portage de `js/son.js`), joués par AudioTrack (Android) ou javax.sound (ordinateur) |
| `shared/src/commonMain/.../ui/` | Écrans Compose communs, thème « classique-moderne » (`Theme.kt`, jetons de `docs/design-system.md` du site), navigation |
| `shared/src/{androidMain,desktopMain,iosMain}/` | Implémentations propres à chaque plateforme |
| `androidApp/`, `desktopApp/` | Points d'entrée des applications, sans logique |

## Suivre le projet web

- **WebView interdite** dans tout le projet, y compris pour la liaison réseau.
- Chaque jeu du site est **réimplémenté** ici, pas emballé dans une WebView : règles portées en Kotlin commun, interface pensée pour l'appareil (gestes, vibrations, sons natifs, grands écrans).
- Les **formats échangés restent compatibles** avec le site (code de partie, messages, empreinte SHA-256 : `Bataille.texteEngagement` reproduit `JSON.stringify` du site), pour qu'une partie puisse réunir un joueur sur le site et un autre sur l'application. Un test vérifie l'empreinte calculée par `js/bataille.js`.
- Tenir à jour `docs/suivi-board-meeting.md` (jeux et fonctions du site, état ici).

## Ajouter un jeu

Un module pur de règles dans `jeux/<jeu>/` avec ses tests, son entrée dans `Catalogue.JEUX`, ses écrans dans `ui/<jeu>/` et ses routes dans `App.kt`.

## Règles à respecter

- **Pas de backend** : comme le site, les parties circulent en pair-à-pair ; une information secrète (flotte, main) reste sur l'appareil de son joueur, avec empreinte et vérification en fin de partie.
- **Données reçues** toujours validées (`lireFlotte`, `lireCode`…) avant usage.
- **Accessibilité** (équivalent WCAG 2.2 AA) : chaque case ou commande a un nom lu par TalkBack / VoiceOver (`contentDescription`), toute action annonce son résultat (région live), cibles tactiles d'au moins 48 dp sauf cases de plateau, contrastes du design system.
- **Pas de défilement sur les écrans de jeu** (placement, combat, fin de manche) : tout tient à l'écran, petits téléphones et paysage compris (`EcranJeu`, tailles calculées avec `BoxWithConstraints`). Le défilement reste permis sur les écrans de paramétrage (organiser, rejoindre, règles, accueil). `CapturesTest` (desktopTest) rend les écrans de jeu à trois tailles dans `shared/build/captures`.
- **Thème clair uniquement**, une seule couleur d'action (vermillon) par écran.
- Versions des dépendances dans `gradle/libs.versions.toml` uniquement.
