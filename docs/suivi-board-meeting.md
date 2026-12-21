# Suivi du projet web board_meeting

Référence : [Njko/board_meeting](https://github.com/Njko/board_meeting), branche `main`, dernier commit suivi : `9518d89` (« Liaison avec l'adversaire toujours visible dans la barre du haut »).

## Jeux

| Jeu | Site | Application |
| --- | --- | --- |
| Touché-coulé (bataille navale) | ✓ | ✓ partie à deux en ligne, avec le site ou entre appareils |

## Touché-coulé : fonctions du site

| Fonction | Site (`js/`) | Application |
| --- | --- | --- |
| Règles : grille, flotte, placement, tirs, fin de manche | `bataille.js` | ✓ `jeux/bataille/Bataille.kt` |
| Empreinte SHA-256 et vérification de fin de manche | `bataille.js` | ✓ même empreinte que le site |
| Code de partie, prénoms, jetons | `partie.js` | ✓ `partie/Partie.kt` |
| Placement de la flotte (choisir, sens, hasard, effacer, valider) | `app.js` | ✓ `ui/bataille/PlacementEcran.kt` |
| Variantes : navires espacés, rejouer après un tir réussi | `bataille.js`, `table.js` | ✓ choisies en organisant la partie |
| Organiser / rejoindre une partie, QR code, lien | `app.js` | ✓ code, lien (le lien collé est accepté) et QR code (`partie/Qr.kt`, Kotlin pur) |
| Déroulement à deux : tour de jeu, tirs, réponses, revanche, score | `table.js` | ✓ `jeux/bataille/Table.kt`, `SessionBataille.kt` (hôte et invité) |
| Liaison pair-à-pair (WebRTC, relais Nostr, TURN) | `liaison.js`, `relais.js`, `turn.js`, `vendor/trystero.min.js` | ✓ `liaison/` : Trystero 0.27 (stratégie Nostr) réécrit en Kotlin, sans WebView ; Android et ordinateur, iOS à venir |
| Poste de tir à manivelles, compteurs à tambour, bouton Feu | `manivelle.js`, `app.js` | ✓ `jeux/bataille/Manivelle.kt` (mêmes tests), `ui/bataille/PosteTir.kt` ; on vise aussi au doigt sur le radar (loupe) |
| Bruitages, vibration au changement de tour | `son.js` | ✓ `son/Son.kt` : mêmes sons synthétisés (cliquet, boum, cloche) + plouf et impact, haptique native ; iOS muet pour l'instant |
| Écran de combat (deux grilles, historique) | `app.js` | repensé sans défilement : trois vues au choix (radar et vignette, radar ou flotte qui suit le tour, les deux plateaux), tableau des navires en silhouettes, onde sur le dernier tir ; pas d'historique des tirs |

## Liaison avec le site

L'application parle exactement le protocole de Trystero 0.27 utilisé par le site : mêmes relais Nostr (`reseau/Reseau.kt` reprend `js/relais.js`), même identifiant d'application, salle `<code>-table`, mot de passe = code, mêmes messages de jeu que `js/table.js`. Les trois combinaisons ont été jouées de bout en bout (deux manches, flottes vérifiées) : site hôte et application invitée, application hôte et site invité, application contre application.

À surveiller lors d'une mise à jour du site : version de `vendor/trystero.min.js` (sujets, clés, poignée de main, trames « action wire » v3), liste des relais, messages de `table.js`.

Reprise après fermeture de l'application : comme le site avec son localStorage, la partie est gardée sur l'appareil (`jeux/bataille/Sauvegarde.kt`, `partie/Stockage.kt`) ; l'accueil propose « Reprendre la partie ». Essayé : l'organisateur puis l'invité ferment en pleine manche et reprennent, la partie va au bout.

Pas encore repris : scanner un QR code depuis l'application (il ouvre le site), ouverture de l'application par le lien de partie.
