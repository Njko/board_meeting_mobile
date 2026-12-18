package io.github.njko.boardmeeting.partie

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Générateur de QR code. Le décodage réel a été vérifié avec ZXing pour les versions 1 à 10 ; ici, la
 * structure : taille, motifs de repère, informations de format, choix du masque.
 */
class QrTest {
    private val lien = "https://njko.github.io/board_meeting/#/rejoindre/ABC123"

    @Test
    fun versionSelonLaLongueur() {
        assertEquals(21, Qr.encoder("A")!!.taille)
        assertEquals(33, Qr.encoder(lien)!!.taille, "un lien de partie tient en version 4")
        assertEquals(57, Qr.encoder("z".repeat(213))!!.taille)
        assertNull(Qr.encoder("z".repeat(214)))
    }

    @Test
    fun motifsDeRepere() {
        val m = assertNotNull(Qr.encoder(lien))
        for ((cx, cy) in listOf(3 to 3, m.taille - 4 to 3, 3 to m.taille - 4)) {
            for (d in -3..3) {
                assertTrue(m[cx + d, cy - 3] && m[cx + d, cy + 3] && m[cx - 3, cy + d] && m[cx + 3, cy + d])
            }
            assertTrue(m[cx, cy])
            assertTrue(!m[cx - 2, cy] && !m[cx + 2, cy])
        }
        assertTrue(m[8, m.taille - 8], "module sombre obligatoire")
        for (i in 8 until m.taille - 8) assertEquals(i % 2 == 0, m[i, 6], "ligne de synchronisation")
    }

    @Test
    fun formatLisibleEtIdentiqueAuxDeuxEndroits() {
        for (masque in 0..7) {
            val m = Qr.encoder(lien, masque)!!
            // Première copie autour du repère en haut à gauche, seconde le long des deux autres.
            val premiere = (0..5).map { m[8, it] } + listOf(m[8, 7], m[8, 8], m[7, 8]) + (9..14).map { m[14 - it, 8] }
            val seconde = (0..7).map { m[m.taille - 1 - it, 8] } + (8..14).map { m[8, m.taille - 15 + it] }
            assertEquals(premiere, seconde)
            val bits = premiere.withIndex().sumOf { (i, b) -> if (b) 1 shl i else 0 } xor 0x5412
            assertEquals(masque, (bits ushr 10) and 7, "masque inscrit")
            assertEquals(0, (bits ushr 13) and 3, "niveau de correction M")
        }
    }

    @Test
    fun resultatStable() {
        val a = Qr.encoder(lien)!!
        val b = Qr.encoder(lien)!!
        for (y in 0 until a.taille) for (x in 0 until a.taille) assertEquals(a[x, y], b[x, y])
    }
}
