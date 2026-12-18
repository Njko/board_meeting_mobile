package io.github.njko.boardmeeting.jeux.bataille

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Table de jeu en ligne (portage de js/table.js) : l'état envoyé à l'invité se relit à l'identique. */
class TableTest {
    private val empreinte = "a".repeat(64)

    @Test
    fun etatPublicSeRelit() {
        var p = Table.nouvellePartie("ABC123", "Nicolas", Regles(ecart = true))
        assertEquals(Phase.ATTENTE, Table.phaseDe(p))
        p = assertNotNull(Table.accueillir(p, "jeton-invite-1234", "Camille"))
        assertNull(Table.accueillir(p, "autre-jeton-5678", "Intrus"), "la table est pleine")
        p = assertNotNull(Table.engager(p, Role.HOTE, empreinte))
        p = assertNotNull(Table.engager(p, Role.INVITE, empreinte.replace('a', 'b')) { 0.1 })
        assertEquals(Phase.COMBAT, p.phase)
        assertEquals(Role.HOTE, Table.aQui(p))
        p = assertNotNull(Table.tirer(p, Role.HOTE, 42))
        assertNull(Table.tirer(p, Role.HOTE, 43), "un tir attend sa réponse")

        val vue = assertNotNull(Table.lireEtat(Table.etatPublic(p)))
        assertEquals(Table.vue(p), vue)
    }
}
