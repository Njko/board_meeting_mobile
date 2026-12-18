package io.github.njko.boardmeeting.partie

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartieTest {
    @Test
    fun codes() {
        val code = Partie.nouveauCode()
        assertEquals(Partie.LONGUEUR_CODE, code.length)
        assertEquals(code, Partie.lireCode(code))
        assertEquals("ABC234", Partie.lireCode(" abc-234 "))
        assertNull(Partie.lireCode("ABC23"), "trop court")
        assertNull(Partie.lireCode("ABC230"), "0 exclu de l'alphabet")
        assertEquals("AAAAAA", Partie.nouveauCode { ByteArray(it) })
    }

    @Test
    fun prenoms() {
        assertEquals("Anne Marie", Partie.nettoyerPrenom("  Anne\t<Marie>  "))
        assertEquals("", Partie.nettoyerPrenom("   "))
        assertEquals(Partie.PRENOM_MAX, Partie.nettoyerPrenom("x".repeat(50)).length)
    }

    @Test
    fun jetons() {
        assertTrue(Partie.jetonValide(Partie.nouveauJeton()))
        assertTrue(!Partie.jetonValide("zz"))
    }

    @Test
    fun sha256() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Sha256.hexa(""))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.hexa("abc"))
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            Sha256.hexa("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq"),
        )
        assertEquals("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0", Sha256.hexa("a".repeat(1_000_000)))
    }
}
