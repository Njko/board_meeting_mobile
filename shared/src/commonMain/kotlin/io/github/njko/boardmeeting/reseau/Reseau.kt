package io.github.njko.boardmeeting.reseau

import io.github.njko.boardmeeting.liaison.PlateformeLiaison
import io.github.njko.boardmeeting.liaison.Salle
import io.github.njko.boardmeeting.liaison.SalleTrystero

/** Identifiant d'application Trystero du site (js/liaison.js) : les salles sont les mêmes. */
const val APP_ID = "njko.github.io/board_meeting"

/** Relais Nostr du site (js/relais.js). */
val RELAIS = listOf(
    "wss://relay.primal.net",
    "wss://relay.nostr.net",
    "wss://relay.snort.social",
    "wss://nostr-pub.wellorder.net",
    "wss://relay.ditto.pub",
)

/** Liaison réseau de cet appareil, ou null si la plateforme ne l'a pas encore. */
expect fun plateformeLiaison(): PlateformeLiaison?

/** Salle « <code>-table » d'une partie de touché-coulé, chiffrée avec le code, comme sur le site. */
fun salleBataille(code: String): Salle? = plateformeLiaison()?.let { SalleTrystero(it, APP_ID, "$code-table", code, RELAIS) }
