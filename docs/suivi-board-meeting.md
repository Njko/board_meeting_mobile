# Suivi du projet web board_meeting

Référence : [Njko/board_meeting](https://github.com/Njko/board_meeting), branche `main`, dernier commit suivi : `9518d89` (« Liaison avec l'adversaire toujours visible dans la barre du haut »).

## Jeux

| Jeu | Site | Application |
| --- | --- | --- |
| Touché-coulé (bataille navale) | ✓ | règles et placement ✓, partie à deux à venir |

## Touché-coulé : fonctions du site

| Fonction | Site (`js/`) | Application |
| --- | --- | --- |
| Règles : grille, flotte, placement, tirs, fin de manche | `bataille.js` | ✓ `jeux/bataille/Bataille.kt` |
| Empreinte SHA-256 et vérification de fin de manche | `bataille.js` | ✓ même empreinte que le site |
| Code de partie, prénoms, jetons | `partie.js` | ✓ `partie/Partie.kt` |
| Placement de la flotte (choisir, sens, hasard, effacer, valider) | `app.js` | ✓ `ui/bataille/PlacementEcran.kt` |
| Variantes : navires espacés, rejouer après un tir réussi | `bataille.js`, `table.js` | règles ✓, choix à l'organisation à venir |
| Organiser / rejoindre une partie, QR code, lien | `app.js` | à venir |
| Déroulement à deux : tour de jeu, tirs, réponses, revanche, score | `table.js` | à venir |
| Liaison pair-à-pair (WebRTC, relais Nostr, TURN) | `liaison.js`, `relais.js`, `turn.js` | à venir (à choisir : compatible avec le site ou propre à l'application) |
| Poste de tir à manivelles, bouton Feu | `manivelle.js`, `app.js` | à venir, à repenser pour le tactile natif |
| Bruitages, vibration au changement de tour | `son.js` | à venir (sons et retour haptique natifs) |
