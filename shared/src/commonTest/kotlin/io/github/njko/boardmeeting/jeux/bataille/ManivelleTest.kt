package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.jeux.bataille.Manivelle.Axe
import io.github.njko.boardmeeting.jeux.bataille.Manivelle.DEPASSEMENT
import io.github.njko.boardmeeting.jeux.bataille.Manivelle.PAS
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

/** Manivelles de visée : mêmes cas que tests/manivelle.test.js du site. */
class ManivelleTest {
    @Test
    fun ecartAngleLePlusCourt() {
        assertEquals(30f, Manivelle.ecartAngle(10f, 40f))
        assertEquals(20f, Manivelle.ecartAngle(170f, -170f))
        assertEquals(-20f, Manivelle.ecartAngle(-170f, 170f))
        assertEquals(180f, Manivelle.ecartAngle(0f, 180f))
    }

    @Test
    fun angleZeroEnHautQuatreVingtDixADroite() {
        assertEquals(0, Manivelle.angleDepuisCentre(50f, 50f, 50f, 0f).roundToInt())
        assertEquals(90, Manivelle.angleDepuisCentre(50f, 50f, 100f, 50f).roundToInt())
        assertEquals(-90, Manivelle.angleDepuisCentre(50f, 50f, 0f, 50f).roundToInt())
    }

    @Test
    fun unCranParPas() {
        assertEquals(Manivelle.Rotation(5, 5 * PAS), Manivelle.tourner(2, PAS * 3, 9))
        assertEquals(2, Manivelle.tourner(2, PAS * 0.4f, 9).valeur)
        assertEquals(3, Manivelle.tourner(2, PAS * 0.6f, 9).valeur)
        assertEquals(2, Manivelle.tourner(4, -PAS * 2, 9).valeur)
    }

    @Test
    fun buteesAuxDeuxBouts() {
        assertEquals(Manivelle.Rotation(9, 9 * PAS + DEPASSEMENT), Manivelle.tourner(8, PAS * 5, 9))
        assertEquals(Manivelle.Rotation(0, -DEPASSEMENT), Manivelle.tourner(1, -PAS * 4, 9))
    }

    @Test
    fun colonneLigneEtCase() {
        assertEquals(7, Manivelle.valeur(Axe.COLONNE, 47))
        assertEquals(4, Manivelle.valeur(Axe.LIGNE, 47))
        assertEquals(42, Manivelle.avecValeur(Axe.COLONNE, 47, 2))
        assertEquals(97, Manivelle.avecValeur(Axe.LIGNE, 47, 9))
        assertEquals(99, Manivelle.avecValeur(Axe.LIGNE, 99, 12), "la valeur est bornée")
        assertEquals("H", Manivelle.libelle(Axe.COLONNE, 7))
        assertEquals("5", Manivelle.libelle(Axe.LIGNE, 4))
    }
}
