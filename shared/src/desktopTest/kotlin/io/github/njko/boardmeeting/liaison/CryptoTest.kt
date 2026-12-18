package io.github.njko.boardmeeting.liaison

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Cryptographie de la liaison : vecteurs officiels BIP-340 et valeurs produites par Trystero 0.27 sous Node. */
class CryptoTest {
    private val appId = "njko.github.io/board_meeting"

    @Test
    fun schnorrVecteurBip340() {
        val secret = depuisHexa("0000000000000000000000000000000000000000000000000000000000000003")
        val publique = Schnorr.clePublique(secret)
        assertEquals("f9308a019258c31049344f85f89d5229b531c845836f99b08601f113bce036f9", publique.hexa())
        val signature = Schnorr.signer(secret, ByteArray(32), ByteArray(32))
        assertEquals(
            "e907831f80848d1069a5371b402410364bdf1c5f8307b0084c55f1ce2dca821525f66a4a85ea8b71e482a74f382d2ce5ebeee8fdb2172f477df4900d310536c0",
            signature.hexa(),
        )
        assertTrue(Schnorr.verifier(publique, ByteArray(32), signature))
        assertFalse(Schnorr.verifier(publique, ByteArray(32) { 1 }, signature))
    }

    @Test
    fun sujetDeLaSalle() {
        assertEquals("1HRiivWLsbfW4-Qyl1wf2g8mmSAZ9aLxPqV96Cz0lXU", hacherSujet(CryptoJvm, jsonJs("Trystero", appId, "ABC123-table")))
    }

    @Test
    fun cleDuCodeDechiffreLeSite() {
        val cle = cleAesSalle(CryptoJvm, appId, "ABC123-table", "ABC123")
        val octets = depuisBase64Url("rysHIw71KTltdNmM5As9Odcxsx6L2xEVM0V7p976iPZYPwkqjGM")!!
        val clair = CryptoJvm.aesGcmDechiffrer(cle, octets.copyOfRange(0, 12), octets.copyOfRange(12, octets.size), "offer|pairA|offre1".encodeToByteArray())
        assertEquals("bonjour é", clair.decodeToString())
    }

    @Test
    fun signatureP256() {
        val cle = CryptoJvm.nouvelleCleP256()
        val message = "transcription".encodeToByteArray()
        val signature = cle.signer(message)
        assertEquals(64, signature.size)
        assertTrue(CryptoJvm.verifierP256(cle.x, cle.y, signature, message))
        assertFalse(CryptoJvm.verifierP256(cle.x, cle.y, signature, "autre".encodeToByteArray()))
        assertTrue(signatureBasse(signature))
    }
}
