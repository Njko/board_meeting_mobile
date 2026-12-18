package io.github.njko.boardmeeting.liaison

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Briques du protocole Trystero. Les valeurs attendues viennent de Trystero 0.27 exécuté sous Node. */
class LiaisonTest {
    @Test
    fun jsonCommeJavaScript() {
        val objet = buildJsonObject {
            put("a", "é\u2028\"\\\n\u0001")
            put("b", JsonArray(listOf(JsonPrimitive(1), JsonPrimitive(2.5), JsonPrimitive(-0.0), JsonPrimitive(1e21), JsonNull, JsonPrimitive(true))))
        }
        assertEquals("{\"a\":\"é\u2028\\\"\\\\\\n\\u0001\",\"b\":[1,2.5,0,1e+21,null,true]}", jsonJs(objet))
        assertEquals("[\"Trystero\",\"njko.github.io/board_meeting\",\"ABC123-table\"]", jsonJs("Trystero", "njko.github.io/board_meeting", "ABC123-table"))
    }

    @Test
    fun nombresCommeJavaScript() {
        val attendus = mapOf(
            "42" to "42", "-7" to "-7", "2.5" to "2.5", "-0.0" to "0", "1.0E21" to "1e+21", "1.0E20" to "100000000000000000000",
            "1.5E-7" to "1.5e-7", "1.0E-6" to "0.000001", "123.456" to "123.456", "1.2345678E8" to "123456780", "3.0" to "3",
        )
        for ((texte, js) in attendus) assertEquals(js, nombreJs(texte), texte)
    }

    @Test
    fun kindNostrDuSujet() {
        assertEquals(26941, kindDuSujet("1HRiivWLsbfW4-Qyl1wf2g8mmSAZ9aLxPqV96Cz0lXU"))
    }

    @Test
    fun base64UrlSansRemplissage() {
        val octets = byteArrayOf(-5, -1, 0, 1, 2)
        assertEquals("-_8AAQI", versBase64Url(octets))
        assertContentEquals(octets, depuisBase64Url("-_8AAQI"))
        assertNull(depuisBase64Url("pas du base64 !"))
    }

    @Test
    fun base62ALongueurFixe() {
        assertEquals("00000", base62(ByteArray(4), 5))
        assertEquals("0004", base62(byteArrayOf(4), 4))
        assertEquals("000z", base62(byteArrayOf(61), 4))
        assertEquals("0010", base62(byteArrayOf(62), 4))
    }

    @Test
    fun trameEnLigneAllerRetour() {
        val (format, donnees) = Trames.charge(buildJsonObject { put("case", 42) })
        val trame = Trames.enLigne("tir", format, donnees)!!
        assertEquals(3, trame[0].toInt())
        val recu = assertIs<Trames.Recu.Message>(Trames.lire(trame))
        assertEquals("tir", recu.type)
        assertEquals(Trames.JSON, recu.format)
        assertEquals("{\"case\":42}", recu.donnees.decodeToString())
    }

    @Test
    fun grosEnvoiEnMorceaux() {
        val offre = assertIs<Trames.Recu.Offre>(Trames.lire(Trames.offre("etat", Trames.JSON, 7, 40_000)))
        assertEquals(7L, offre.id)
        assertEquals(40_000L, offre.taille)
        val bout = ByteArray(100) { it.toByte() }
        val morceau = assertIs<Trames.Recu.Morceau>(Trames.lire(Trames.morceau(7, 16_370, bout, 10, 60)))
        assertEquals(16_370L, morceau.position)
        assertContentEquals(bout.copyOfRange(10, 60), morceau.donnees)
        assertEquals(Trames.Recu.Controle(Trames.ACCORD, 7L), Trames.lire(Trames.controle(Trames.ACCORD, 7)))
        assertNull(Trames.lire(byteArrayOf(2, 0)))
    }
}
