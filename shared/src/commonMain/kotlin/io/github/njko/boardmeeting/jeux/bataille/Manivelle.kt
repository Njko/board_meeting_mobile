package io.github.njko.boardmeeting.jeux.bataille

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Manivelles de visée du touché-coulé (code pur, portage de `js/manivelle.js` du site) : on vise une case
 * en tournant deux volants, comme les artilleurs pointent un canon, l'un pour la colonne (A–J), l'autre
 * pour la ligne (1–10). Un cran = [PAS] degrés ; un tour complet fait donc 12 crans. Butée à chaque bout.
 */
object Manivelle {
    const val PAS = 30f

    /** Au-delà de la butée, le volant ne suit le doigt que de ce dépassement, puis revient en place. */
    const val DEPASSEMENT = 12f

    /** Trop près de l'axe (en fraction du rayon), l'angle du doigt n'a plus de sens : on l'ignore. */
    const val ZONE_MORTE = 0.18f

    /** Case visée au départ : E5, au milieu du plateau. */
    const val VISEE_DEPART = 44

    enum class Axe { COLONNE, LIGNE }

    /** Écart d'angle (en degrés) le plus court de [a] vers [b], dans ]-180, 180]. */
    fun ecartAngle(a: Float, b: Float): Float {
        var d = (b - a) % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /** Angle (en degrés, 0 vers le haut, sens des aiguilles d'une montre) du point (x, y) autour de (cx, cy). */
    fun angleDepuisCentre(cx: Float, cy: Float, x: Float, y: Float): Float = (atan2(x - cx, cy - y) * 180.0 / PI).toFloat()

    /** Rotation suivie au doigt : valeur de départ + angle cumulé → valeur atteinte (bornée) et angle du volant. */
    data class Rotation(val valeur: Int, val angle: Float)

    fun tourner(depart: Int, cumul: Float, max: Int): Rotation {
        val valeur = (depart + (cumul / PAS).roundToInt()).coerceIn(0, max)
        val angle = (depart * PAS + cumul).coerceIn(-DEPASSEMENT, max * PAS + DEPASSEMENT)
        return Rotation(valeur, angle)
    }

    fun valeur(axe: Axe, case: Int) = when (axe) {
        Axe.COLONNE -> Bataille.colonneDe(case)
        Axe.LIGNE -> Bataille.ligneDe(case)
    }

    /** La case [case] dont la colonne (ou la ligne) devient [v]. */
    fun avecValeur(axe: Axe, case: Int, v: Int): Int {
        val w = v.coerceIn(0, Bataille.TAILLE - 1)
        return when (axe) {
            Axe.COLONNE -> Bataille.ligneDe(case) * Bataille.TAILLE + w
            Axe.LIGNE -> w * Bataille.TAILLE + Bataille.colonneDe(case)
        }
    }

    /** Libellé d'une valeur sur le compteur : lettre pour une colonne, numéro pour une ligne. */
    fun libelle(axe: Axe, v: Int) = when (axe) {
        Axe.COLONNE -> Bataille.LETTRES[v].toString()
        Axe.LIGNE -> (v + 1).toString()
    }
}
