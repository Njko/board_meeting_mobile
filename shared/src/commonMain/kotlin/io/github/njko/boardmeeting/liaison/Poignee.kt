package io.github.njko.boardmeeting.liaison

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/*
 * Identités et poignée de main de Trystero 0.27 (identity.mjs, handshake.mjs).
 *
 * Chaque appareil a une clé ECDSA P-256 « de point d'accès » : son identifiant de pair en est tiré
 * (base62 de SHA-256("trystero:pid:v1:" + clé), 20 caractères). Avec identity: "none", l'utilisateur
 * a aussi une clé jetable (identifiant de 22 caractères). Une fois le canal ouvert, les deux pairs
 * échangent leurs clés et les empreintes DTLS de la connexion, puis signent la transcription : un pair
 * ne peut pas usurper l'identifiant d'un autre.
 */

/** Clé publique compacte : `base64url(x).base64url(y)`. */
fun clePubliqueCompacte(x: ByteArray, y: ByteArray) = "${versBase64Url(x)}.${versBase64Url(y)}"

fun identifiantDePair(crypto: CryptoTrystero, compacte: String) = base62(crypto.sha256("trystero:pid:v1:$compacte".encodeToByteArray()), 20)

fun identifiantUtilisateur(crypto: CryptoTrystero, compacte: String) = base62(crypto.sha256("trystero:uid:v1:$compacte".encodeToByteArray()), 22)

/** Coordonnées (x, y) d'une clé compacte, ou null. */
fun lireCleCompacte(compacte: String): Pair<ByteArray, ByteArray>? {
    if (compacte.length != 87 || compacte[43] != '.') return null
    val x = depuisBase64Url(compacte.substring(0, 43)) ?: return null
    val y = depuisBase64Url(compacte.substring(44)) ?: return null
    return if (x.size == 32 && y.size == 32) x to y else null
}

/** Empreintes DTLS d'un SDP : lignes `a=fingerprint:`, en minuscules, sans doublon, triées. */
fun empreintesDtls(sdp: String?): List<String> {
    if (sdp == null) return emptyList()
    return Regex("^a=fingerprint:([^\\r\\n]+)$", RegexOption.MULTILINE).findAll(sdp)
        .map { it.groupValues[1].trim().lowercase() }
        .filter { it.isNotEmpty() }
        .toSet().sorted()
}

/** Identifiant aléatoire au format de `crypto.randomUUID()`. */
fun uuidAleatoire(aleatoire: (Int) -> ByteArray): String {
    val o = aleatoire(16)
    o[6] = ((o[6].toInt() and 0x0f) or 0x40).toByte()
    o[8] = ((o[8].toInt() and 0x3f) or 0x80).toByte()
    val h = o.hexa()
    return "${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}"
}

private val ID_UTILISATEUR = Regex("^[0-9A-Za-z]{22}$")

/** Signature P-256 valide pour Trystero : 64 octets, S « bas » (≤ n/2). */
internal fun signatureBasse(sig: ByteArray): Boolean {
    if (sig.size != 64) return false
    val r = sig.copyOfRange(0, 32)
    val s = sig.copyOfRange(32, 64)
    return !r.all { it == 0.toByte() } && !s.all { it == 0.toByte() } && compareNonSigne(r, ORDRE_P256) < 0 && compareNonSigne(s, DEMI_ORDRE_P256) <= 0
}

internal val ORDRE_P256 = depuisHexa("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551")
internal val DEMI_ORDRE_P256 = depuisHexa("7fffffff800000007fffffffffffffffde737d56d38bcf4279dce5617e3192a8")

internal fun compareNonSigne(a: ByteArray, b: ByteArray): Int {
    for (i in a.indices) {
        val d = (a[i].toInt() and 0xff) - (b[i].toInt() and 0xff)
        if (d != 0) return d
    }
    return 0
}

/** Ce qu'un pair a prouvé pendant la poignée de main. */
internal class Revendication(
    val nonce: String,
    val dtls: List<String>,
    val uid: String,
    val cleX: ByteArray,
    val cleY: ByteArray,
    val userX: ByteArray,
    val userY: ByteArray,
    val ps: String?,
    val us: String?,
)

internal const val CLE_ETAPE = "__trystero_id"

/**
 * Vérifie un message d'étape 1 ou 2 venu de [idDistant] ; null s'il est invalide.
 */
internal fun verifierRevendication(
    crypto: CryptoTrystero,
    brut: JsonElement,
    etape: Int,
    idDistant: String,
    dtlsDistantVu: List<String>,
    dtlsLocal: List<String>,
): Revendication? {
    val m = brut as? JsonObject ?: return null
    fun texte(cle: String) = (m[cle] as? JsonPrimitive)?.takeIf { it.isString }?.content
    if ((m[CLE_ETAPE] as? JsonPrimitive)?.intOrNull != etape) return null
    val n = texte("n")?.takeIf { it.length >= 16 } ?: return null
    val dtls = (m["dtls"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content } ?: return null
    val uid = texte("uid")?.takeIf { it.isNotEmpty() } ?: return null
    val pk = texte("pk") ?: return null
    val uk = texte("uk") ?: return null
    val ps = texte("ps")
    val us = texte("us")
    if (etape == 2 && (ps == null || us == null)) return null
    if (dtlsDistantVu.isNotEmpty() && dtlsDistantVu.joinToString(",") != dtls.joinToString(",")) return null
    if (dtlsLocal.isNotEmpty() && dtls.isEmpty()) return null
    val (x, y) = lireCleCompacte(pk) ?: return null
    val (ux, uy) = lireCleCompacte(uk) ?: return null
    if (identifiantDePair(crypto, pk) != idDistant) return null
    if (!ID_UTILISATEUR.matches(uid) || identifiantUtilisateur(crypto, uk) != uid) return null
    return Revendication(n, dtls, uid, x, y, ux, uy, ps, us)
}

/** Vérifie les deux signatures (point d'accès et utilisateur) d'une transcription. */
internal fun verifierSignatures(crypto: CryptoTrystero, transcription: ByteArray, ps: String, us: String, r: Revendication): Boolean {
    val sp = depuisBase64Url(ps) ?: return false
    val su = depuisBase64Url(us) ?: return false
    return signatureBasse(sp) && signatureBasse(su) &&
        crypto.verifierP256(r.cleX, r.cleY, sp, transcription) &&
        crypto.verifierP256(r.userX, r.userY, su, transcription)
}

internal fun transcription(
    appId: String,
    salle: String,
    idInitiateur: String,
    idRepondant: String,
    nonceInitiateur: String,
    nonceRepondant: String,
    dtlsInitiateur: List<String>,
    dtlsRepondant: List<String>,
    uidInitiateur: String,
    uidRepondant: String,
): ByteArray = jsonJs(
    "trystero:id-hs:v2", appId, salle, idInitiateur, idRepondant, nonceInitiateur, nonceRepondant,
    dtlsInitiateur, dtlsRepondant, uidInitiateur, uidRepondant,
).encodeToByteArray()

internal fun JsonElement.texteOuNull(cle: String): String? = ((this as? JsonObject)?.get(cle) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
