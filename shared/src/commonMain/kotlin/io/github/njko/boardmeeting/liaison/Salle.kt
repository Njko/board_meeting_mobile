package io.github.njko.boardmeeting.liaison

import kotlinx.serialization.json.JsonElement

/**
 * Une salle pair-à-pair, comme `joinRoom` de Trystero : des pairs arrivent et partent, on s'échange
 * des messages nommés (« actions »). Les rappels arrivent tous sur le même fil (la boucle de la salle).
 * Brancher les écouteurs, puis appeler [demarrer].
 */
interface Salle {
    fun surArrivee(f: (pair: String) -> Unit)
    fun surDepart(f: (pair: String) -> Unit)
    fun surMessage(action: String, f: (donnees: JsonElement, pair: String) -> Unit)

    /** Erreur notable (mot de passe faux, relais injoignables…), pour le journal. */
    fun surErreur(f: (String) -> Unit) {}
    fun demarrer()

    /** Envoie à un pair, ou à tous les pairs reliés si [cible] est null. */
    fun envoyer(action: String, donnees: JsonElement, cible: String? = null)
    fun quitter()
}
