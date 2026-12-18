package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.jeux.bataille.Bataille.FLOTTE
import io.github.njko.boardmeeting.jeux.bataille.Bataille.NAVIRES
import kotlin.random.Random

/**
 * Placement de sa flotte, avant la partie : navire choisi, sens, brouillon. Chaque action renvoie le
 * nouvel état et un message à annoncer (même parcours que la page web).
 */
data class Placement(
    val brouillon: List<Navire> = emptyList(),
    val choisi: String = FLOTTE.first().id,
    val sens: Sens = Sens.HORIZONTAL,
    val regles: Regles = Regles(),
) {
    data class Etape(val placement: Placement, val message: String, val erreur: Boolean = false)

    val complet: Boolean get() = brouillon.size == FLOTTE.size
    val restants: Int get() = FLOTTE.size - brouillon.size
    fun estPlace(id: String) = brouillon.any { it.id == id }

    /** Navire occupant chaque case. */
    val occupation: Map<Int, Navire>
        get() = brouillon.flatMap { n -> (Bataille.casesNavire(n) ?: emptyList()).map { it to n } }.toMap()

    /** Flotte prête à engager, ou null si incomplète. */
    fun flotte(): List<Navire>? = Bataille.lireFlotte(brouillon, regles)

    fun choisir(id: String) = Etape(copy(choisi = id), "${nom(id)} choisi.")

    fun tourner(): Etape {
        val sens = sens.inverse()
        val navire = brouillon.firstOrNull { it.id == choisi }?.copy(sens = sens)
        val brouillon = if (navire != null && Bataille.obstacle(brouillon, navire, regles) == null) {
            brouillon.map { if (it.id == navire.id) navire else it }
        } else {
            brouillon
        }
        return Etape(copy(sens = sens, brouillon = brouillon), "Sens : ${sens.libelle}.")
    }

    fun auHasard(aleatoire: Random = Random.Default) =
        Etape(copy(brouillon = Bataille.flotteAleatoire(regles, aleatoire)), "Flotte placée au hasard.")

    fun effacer() = Etape(copy(brouillon = emptyList(), choisi = FLOTTE.first().id), "Grille effacée.")

    /** Toucher une case : choisit le navire qui s'y trouve, ou y pose la proue du navire choisi. */
    fun toucher(case: Int): Etape {
        val ici = brouillon.firstOrNull { case in (Bataille.casesNavire(it) ?: emptyList()) }
        if (ici != null && ici.id != choisi) {
            return Etape(copy(choisi = ici.id, sens = ici.sens), "${nom(ici.id)} choisi : touchez une autre case pour le déplacer.")
        }
        val navire = Navire(choisi, case, sens)
        Bataille.obstacle(brouillon, navire, regles)?.let {
            return Etape(this, "Impossible en ${Bataille.nomCase(case)} : ${it.raison}.", erreur = true)
        }
        val place = brouillon.filter { it.id != navire.id } + navire
        val suivant = FLOTTE.firstOrNull { m -> place.none { it.id == m.id } }?.id ?: choisi
        return Etape(
            copy(brouillon = place, choisi = suivant),
            "${nom(navire.id)} placé en ${Bataille.nomCase(case)}, ${sens.libelle}.",
        )
    }

    private fun nom(id: String) = NAVIRES[id]?.nom ?: id
}
