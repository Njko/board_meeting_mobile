package io.github.njko.boardmeeting.jeux.bataille

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlacementTest {
    @Test
    fun placerPuisPasserAuNavireSuivant() {
        val etape = Placement().toucher(0)
        assertEquals("Porte-avions placé en A1, horizontal.", etape.message)
        assertEquals("croiseur", etape.placement.choisi)
        assertEquals(4, etape.placement.restants)
    }

    @Test
    fun refusAvecRaison() {
        val p = Placement().toucher(20).placement.tourner().placement
        val chevauche = p.toucher(0)
        assertTrue(chevauche.erreur)
        assertEquals("Impossible en A1 : il chevaucherait un autre navire.", chevauche.message)
        assertEquals(p, chevauche.placement)
        assertEquals("Impossible en A8 : le navire sortirait de la grille.", p.toucher(70).message)
    }

    @Test
    fun toucherUnNavirePlaceLeChoisit() {
        val p = Placement().toucher(0).placement.tourner().placement
        val etape = p.toucher(3)
        assertEquals("porte-avions", etape.placement.choisi)
        assertEquals(Sens.HORIZONTAL, etape.placement.sens)
    }

    @Test
    fun tournerLeNavireChoisi() {
        val p = Placement().toucher(0).placement.choisir("porte-avions").placement
        val tourne = p.tourner().placement
        assertEquals(Sens.VERTICAL, tourne.brouillon.single().sens)
    }

    @Test
    fun hasardPuisEffacer() {
        val p = Placement().auHasard(Random(1)).placement
        assertTrue(p.complet)
        assertNotNull(p.flotte())
        val vide = p.effacer().placement
        assertNull(vide.flotte())
        assertEquals(0, vide.occupation.size)
    }
}
