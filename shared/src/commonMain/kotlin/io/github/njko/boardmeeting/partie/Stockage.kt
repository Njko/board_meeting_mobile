package io.github.njko.boardmeeting.partie

/** Petit stockage clé → texte propre à l'appareil (équivalent du localStorage du site). */
interface Stockage {
    fun lire(cle: String): String?

    /** [valeur] null efface la clé. */
    fun ecrire(cle: String, valeur: String?)
}

/** Stockage de cet appareil, ou null s'il n'est pas encore prêt (Android avant le lancement de l'activité). */
expect fun stockageLocal(): Stockage?
