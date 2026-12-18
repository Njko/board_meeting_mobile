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
        val p = Placement().toucher(0).placement
        val refus = p.toucher(2)
        assertTrue(refus.erreur)
        assertEquals("Impossible en C1 : il chevaucherait un autre navire.", refus.message)
        assertEquals(p, refus.placement)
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
