package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.jeux.bataille.Bataille.CASES_FLOTTE
import io.github.njko.boardmeeting.jeux.bataille.Bataille.casesNavire
import io.github.njko.boardmeeting.jeux.bataille.Bataille.engagement
import io.github.njko.boardmeeting.jeux.bataille.Bataille.flotteAleatoire
import io.github.njko.boardmeeting.jeux.bataille.Bataille.flotteCoulee
import io.github.njko.boardmeeting.jeux.bataille.Bataille.lireFlotte
import io.github.njko.boardmeeting.jeux.bataille.Bataille.nomCase
import io.github.njko.boardmeeting.jeux.bataille.Bataille.obstacle
import io.github.njko.boardmeeting.jeux.bataille.Bataille.resultatTir
import io.github.njko.boardmeeting.jeux.bataille.Bataille.verifierFlotte
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BatailleTest {
    private val h = Sens.HORIZONTAL
    private val v = Sens.VERTICAL

    /** Flotte de référence, la même que dans le test d'empreinte croisée avec le site web. */
    private val flotte = listOf(
        Navire("porte-avions", 0, h),
        Navire("croiseur", 20, h),
        Navire("contre-torpilleur", 40, v),
        Navire("sous-marin", 45, h),
        Navire("torpilleur", 98, h),
    )
    private val sel = "00112233445566778899aabbccddeeff"

    @Test
    fun nomsDesCases() {
        assertEquals("A1", nomCase(0))
        assertEquals("J1", nomCase(9))
        assertEquals("C5", nomCase(42))
        assertEquals("J10", nomCase(99))
        assertEquals(17, CASES_FLOTTE)
    }

    @Test
    fun casesDUnNavire() {
        assertEquals(listOf(0, 1, 2, 3, 4), casesNavire(Navire("porte-avions", 0, h)))
        assertEquals(listOf(40, 50, 60), casesNavire(Navire("contre-torpilleur", 40, v)))
        assertNull(casesNavire(Navire("porte-avions", 6, h)), "sort à droite")
        assertNull(casesNavire(Navire("torpilleur", 90, v)), "sort en bas")
        assertNull(casesNavire(Navire("radeau", 0, h)), "navire inconnu")
    }

    @Test
    fun obstacles() {
        val partielle = listOf(Navire("porte-avions", 0, h))
        assertNull(obstacle(partielle, Navire("croiseur", 20, h)))
        assertEquals(Obstacle.CHEVAUCHE, obstacle(partielle, Navire("croiseur", 2, v)))
        assertEquals(Obstacle.DEHORS, obstacle(partielle, Navire("croiseur", 8, h)))
        assertEquals(Obstacle.INCONNU, obstacle(partielle, Navire("radeau", 50, h)))
        // Contact en diagonale : permis par défaut, interdit avec « navires espacés ».
        assertNull(obstacle(partielle, Navire("torpilleur", 15, h)))
        assertEquals(Obstacle.TOUCHE, obstacle(partielle, Navire("torpilleur", 15, h), Regles(ecart = true)))
        // Le navire de même id est remplacé, pas compté comme un obstacle.
        assertNull(obstacle(partielle, Navire("porte-avions", 1, h)))
    }

    @Test
    fun flotteLueEtRangee() {
        assertEquals(flotte, lireFlotte(flotte.reversed()))
        assertNull(lireFlotte(flotte.dropLast(1)), "incomplète")
        assertNull(lireFlotte(flotte.dropLast(1) + Navire("sous-marin", 70, h)), "doublon")
        assertNotNull(lireFlotte(flotte, Regles(ecart = true)), "aucun contact")
        val collee = listOf(flotte[0], Navire("croiseur", 10, h)) + flotte.drop(2)
        assertNotNull(lireFlotte(collee))
        assertNull(lireFlotte(collee, Regles(ecart = true)), "navires espacés")
    }

    @Test
    fun flotteAuHasardToujoursValide() {
        val alea = Random(42)
        repeat(50) {
            assertNotNull(lireFlotte(flotteAleatoire(Regles(), alea)))
            assertNotNull(lireFlotte(flotteAleatoire(Regles(ecart = true), alea), Regles(ecart = true)))
        }
    }

    @Test
    fun tirs() {
        assertEquals(ReponseTir(Resultat.EAU, null), resultatTir(flotte, 10))
        assertEquals(ReponseTir(Resultat.TOUCHE, "torpilleur"), resultatTir(flotte, 98))
        assertEquals(ReponseTir(Resultat.COULE, "torpilleur"), resultatTir(flotte, 99, listOf(98)))
    }

    @Test
    fun finDeManche() {
        val tirs = Bataille.FLOTTE.map { Tir(0, Resultat.COULE, it.id) }
        assertTrue(flotteCoulee(tirs))
        assertTrue(!flotteCoulee(tirs.drop(1)))
    }

    @Test
    fun empreinteIdentiqueAuSiteWeb() {
        // Valeur calculée par js/bataille.js (engagement) du projet board_meeting.
        assertEquals("d0204476050c4254fe1aa360fa61e166a8be987ca726e216b47be31d4fa49303", engagement(flotte, sel))
    }

    @Test
    fun verificationDeFinDeManche() {
        val empreinte = engagement(flotte, sel)
        val justes = listOf(Tir(10, Resultat.EAU), Tir(98, Resultat.TOUCHE, "torpilleur"), Tir(99, Resultat.COULE, "torpilleur"), Tir(50, null))
        assertEquals(Verification.Ok, verifierFlotte(flotte, sel, empreinte, justes))

        val menteur = justes.toMutableList().also { it[1] = Tir(98, Resultat.EAU) }
        val echec = assertIs<Verification.Echec>(verifierFlotte(flotte, sel, empreinte, menteur))
        assertEquals("Réponse fausse en I10 : « à l'eau » au lieu de « touché ».", echec.raison)

        val deplacee = flotte.toMutableList().also { it[4] = Navire("torpilleur", 88, h) }
        assertIs<Verification.Echec>(verifierFlotte(deplacee, sel, empreinte, emptyList()))
        assertIs<Verification.Echec>(verifierFlotte(flotte, "pas-un-sel", empreinte, emptyList()))
    }

    @Test
    fun selAleatoire() {
        val s = Bataille.nouveauSel()
        assertTrue(Bataille.selValide(s), s)
        assertTrue(Bataille.empreinteValide(engagement(flotte, s)))
    }
}
