package io.github.njko.boardmeeting.liaison

import kotlinx.serialization.json.JsonElement

/*
 * Trames du canal de données, format « action wire » v3 de Trystero 0.27 :
 *
 *   en ligne (≤ 16 Kio) : [3][0 | format << 4][type sur 32 octets, complété de 0][méta u16][méta][données]
 *   gros envoi : offre  [3][1 | format << 4 | 64 si morceaux larges][type 32][méta u16][id u32][taille f64][méta]
 *                accord [3][3][id u32] ; refus [3][4][id u32][raison] ; annulation [3][5][id u32]
 *                morceau [3][2][id u32][position f64][données]
 *
 * Formats : 0 texte, 1 JSON, 2 binaire. Tous les entiers sont gros-boutistes.
 */
internal object Trames {
    const val VERSION: Byte = 3
    const val EN_LIGNE = 0
    const val OFFRE = 1
    const val MORCEAU = 2
    const val ACCORD = 3
    const val REFUS = 4
    const val ANNULATION = 5
    const val TEXTE = 0
    const val JSON = 1

    const val TAILLE_MAX_TRAME = 16384
    const val ENTETE_EN_LIGNE = 36
    const val ENTETE_OFFRE = 48
    const val ENTETE_MORCEAU = 14
    const val MORCEAU_ETROIT = TAILLE_MAX_TRAME - ENTETE_MORCEAU
    const val MORCEAU_LARGE = 65536 - ENTETE_MORCEAU

    /** Message reçu et décodé. */
    sealed interface Recu {
        data class Message(val type: String, val format: Int, val donnees: ByteArray) : Recu
        data class Offre(val type: String, val format: Int, val id: Long, val taille: Long, val large: Boolean) : Recu
        data class Morceau(val id: Long, val position: Long, val donnees: ByteArray) : Recu
        data class Controle(val genre: Int, val id: Long) : Recu
    }

    fun charge(e: JsonElement): Pair<Int, ByteArray> = JSON to jsonJs(e).encodeToByteArray()
    fun chargeTexte(t: String): Pair<Int, ByteArray> = TEXTE to t.encodeToByteArray()

    private fun type32(type: String): ByteArray {
        val b = type.encodeToByteArray()
        require(b.isNotEmpty() && b.size <= 32) { "type d'action invalide" }
        return b.copyOf(32)
    }

    /** Trame en ligne, ou null si trop grande (il faut alors une offre et des morceaux). */
    fun enLigne(type: String, format: Int, donnees: ByteArray): ByteArray? {
        if (ENTETE_EN_LIGNE + donnees.size > TAILLE_MAX_TRAME) return null
        val t = ByteArray(ENTETE_EN_LIGNE + donnees.size)
        t[0] = VERSION
        t[1] = (EN_LIGNE or (format shl 4)).toByte()
        type32(type).copyInto(t, 2)
        // méta : longueur 0
        donnees.copyInto(t, ENTETE_EN_LIGNE)
        return t
    }

    fun offre(type: String, format: Int, id: Long, taille: Int): ByteArray {
        val t = ByteArray(ENTETE_OFFRE)
        t[0] = VERSION
        t[1] = (OFFRE or (format shl 4)).toByte()
        type32(type).copyInto(t, 2)
        ecrireU32(t, 36, id)
        ecrireF64(t, 40, taille.toDouble())
        return t
    }

    fun morceau(id: Long, position: Int, donnees: ByteArray, debut: Int, fin: Int): ByteArray {
        val t = ByteArray(ENTETE_MORCEAU + fin - debut)
        t[0] = VERSION
        t[1] = MORCEAU.toByte()
        ecrireU32(t, 2, id)
        ecrireF64(t, 6, position.toDouble())
        donnees.copyInto(t, ENTETE_MORCEAU, debut, fin)
        return t
    }

    fun controle(genre: Int, id: Long): ByteArray {
        val t = ByteArray(6)
        t[0] = VERSION
        t[1] = genre.toByte()
        ecrireU32(t, 2, id)
        return t
    }

    /** Décode une trame ; null si elle est invalide (le pair est alors déconnecté). */
    fun lire(t: ByteArray): Recu? {
        if (t.size < 2 || t.size > 65536 || t[0] != VERSION) return null
        val genre = t[1].toInt() and 15
        val format = (t[1].toInt() ushr 4) and 3
        val drapeaux = (t[1].toInt() and 0xff) ushr 6
        if (genre > ANNULATION || format > 2 || drapeaux > (if (genre == OFFRE) 1 else 0)) return null
        if (genre != MORCEAU && t.size > TAILLE_MAX_TRAME) return null
        when (genre) {
            EN_LIGNE, OFFRE -> {
                val entete = if (genre == EN_LIGNE) ENTETE_EN_LIGNE else ENTETE_OFFRE
                if (t.size < entete) return null
                val type = t.copyOfRange(2, 34).decodeToString().replace("\u0000", "")
                val meta = lireU16(t, 34)
                val debut = entete + meta
                if (type.isEmpty() || debut > t.size) return null
                return if (genre == EN_LIGNE) {
                    Recu.Message(type, format, t.copyOfRange(debut, t.size))
                } else {
                    val taille = lireF64(t, 40)
                    if (taille <= 0 || taille > 16 * 1024 * 1024 || taille != kotlin.math.floor(taille) || debut != t.size) return null
                    Recu.Offre(type, format, lireU32(t, 36), taille.toLong(), drapeaux == 1)
                }
            }
            MORCEAU -> {
                if (t.size <= ENTETE_MORCEAU) return null
                val pos = lireF64(t, 6)
                if (pos < 0 || pos != kotlin.math.floor(pos)) return null
                return Recu.Morceau(lireU32(t, 2), pos.toLong(), t.copyOfRange(ENTETE_MORCEAU, t.size))
            }
            else -> {
                if (t.size < 6) return null
                return Recu.Controle(genre, lireU32(t, 2))
            }
        }
    }

    private fun ecrireU32(t: ByteArray, i: Int, v: Long) {
        for (k in 0 until 4) t[i + k] = (v ushr (24 - 8 * k)).toByte()
    }

    private fun ecrireF64(t: ByteArray, i: Int, v: Double) {
        val b = v.toRawBits()
        for (k in 0 until 8) t[i + k] = (b ushr (56 - 8 * k)).toByte()
    }

    private fun lireU16(t: ByteArray, i: Int) = ((t[i].toInt() and 0xff) shl 8) or (t[i + 1].toInt() and 0xff)

    private fun lireU32(t: ByteArray, i: Int): Long {
        var v = 0L
        for (k in 0 until 4) v = (v shl 8) or (t[i + k].toLong() and 0xff)
        return v
    }

    private fun lireF64(t: ByteArray, i: Int): Double {
        var b = 0L
        for (k in 0 until 8) b = (b shl 8) or (t[i + k].toLong() and 0xff)
        return Double.fromBits(b)
    }
}
