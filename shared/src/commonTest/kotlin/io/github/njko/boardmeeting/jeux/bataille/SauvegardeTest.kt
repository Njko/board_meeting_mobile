package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.partie.Stockage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Sauvegarde de la partie en ligne : relue à l'identique, refusée si elle est abîmée. */
class SauvegardeTest {
    private class Memoire : Stockage {
        val cles = mutableMapOf<String, String>()
        override fun lire(cle: String) = cles[cle]
        override fun ecrire(cle: String, valeur: String?) {
            if (valeur == null) cles.remove(cle) else cles[cle] = valeur
        }
    }

    private val flotte = listOf(
        Navire("porte-avions", 0, Sens.HORIZONTAL),
        Navire("croiseur", 20, Sens.HORIZONTAL),
        Navire("contre-torpilleur", 40, Sens.VERTICAL),
        Navire("sous-marin", 45, Sens.HORIZONTAL),
        Navire("torpilleur", 88, Sens.HORIZONTAL),
    )

    @Test
    fun partieDeLHoteRelueALIdentique() {
        val m = Memoire()
        var p = Table.nouvellePartie("ABC234", "Nicolas", Regles(rejouer = true))
        p = Table.accueillir(p, "jeton-invite-1234", "Camille")!!
        p = Table.engager(p, Role.HOTE, "a".repeat(64))!!
        p = Table.engager(p, Role.INVITE, "b".repeat(64)) { 0.9 }!!
        p = Table.tirer(p, Role.INVITE, 12)!!
        val camp = Camp(1, flotte, "sel", "a".repeat(64), tir = TirPrevu(0, 12))
        val s = SauvegardeBataille(Role.HOTE, "ABC234", "Nicolas", camp, partie = p)
        Sauvegardes.ecrire(m, s)
        assertEquals(s, Sauvegardes.lire(m))
        Sauvegardes.effacer(m)
        assertNull(Sauvegardes.lire(m))
    }

    @Test
    fun invite() {
        val m = Memoire()
        val s = SauvegardeBataille(Role.INVITE, "ABC234", "Camille", Camp(2, flotte, "sel"), jeton = "0123456789abcdef01234567")
        Sauvegardes.ecrire(m, s)
        assertEquals(s, assertNotNull(Sauvegardes.lire(m)))
    }

    @Test
    fun sauvegardeAbimeeIgnoree() {
        val m = Memoire()
        m.cles["bataille-en-cours"] = "{pas du json"
        assertNull(Sauvegardes.lire(m))
        Sauvegardes.ecrire(m, SauvegardeBataille(Role.INVITE, "ABC234", "Camille", Camp(1), jeton = "court"))
        assertNull(Sauvegardes.lire(m), "jeton invalide")
    }
}
