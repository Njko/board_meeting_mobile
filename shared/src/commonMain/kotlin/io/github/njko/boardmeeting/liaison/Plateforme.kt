package io.github.njko.boardmeeting.liaison

/*
 * Ce que la liaison demande à la plateforme : cryptographie, prises WebSocket (relais Nostr), WebRTC.
 * Le protocole lui-même (Trystero.kt, Nostr.kt, Poignee.kt, Trames.kt) est du Kotlin commun.
 */

/** Clé ECDSA P-256 : coordonnées publiques (32 octets chacune) et signature SHA-256 au format IEEE P1363 (64 octets, S bas). */
interface CleP256 {
    val x: ByteArray
    val y: ByteArray
    fun signer(donnees: ByteArray): ByteArray
}

/** Clé secp256k1 pour signer les événements Nostr (Schnorr BIP-340). */
interface CleSchnorr {
    /** Clé publique x seule, 32 octets. */
    val publique: ByteArray
    fun signer(message32: ByteArray): ByteArray
}

interface CryptoTrystero {
    fun aleatoire(n: Int): ByteArray
    fun sha256(donnees: ByteArray): ByteArray
    fun hmacSha256(cle: ByteArray, donnees: ByteArray): ByteArray
    fun pbkdf2Sha256(motDePasse: ByteArray, sel: ByteArray, iterations: Int, octets: Int): ByteArray

    /** Chiffré suivi de l'étiquette de 16 octets, comme WebCrypto. */
    fun aesGcmChiffrer(cle: ByteArray, iv: ByteArray, clair: ByteArray, aad: ByteArray): ByteArray

    /** Lève une exception si l'étiquette ne correspond pas. */
    fun aesGcmDechiffrer(cle: ByteArray, iv: ByteArray, chiffre: ByteArray, aad: ByteArray): ByteArray
    fun nouvelleCleP256(): CleP256
    fun verifierP256(x: ByteArray, y: ByteArray, signature: ByteArray, donnees: ByteArray): Boolean
    fun nouvelleCleSchnorr(): CleSchnorr
}

interface EcouteurPrise {
    fun ouverte()
    fun message(texte: String)
    fun fermee()
}

interface Prise {
    fun envoyer(texte: String): Boolean
    fun fermer()
}

interface FabriquePrise {
    fun ouvrir(url: String, ecouteur: EcouteurPrise): Prise
}

/** Serveur STUN ou TURN. */
data class ServeurIce(val urls: List<String>, val utilisateur: String? = null, val secret: String? = null)

/** Candidat ICE au format de `RTCIceCandidate.toJSON()`. */
data class CandidatIce(val candidat: String, val sdpMid: String?, val sdpMLineIndex: Int?, val usernameFragment: String? = null)

interface EcouteurRtc {
    fun candidat(c: CandidatIce)
    fun canalOuvert()
    fun donnees(octets: ByteArray)

    /** Connexion ou canal fermé, ou échec définitif. */
    fun fermee()
}

/** Connexion WebRTC avec un seul canal de données « data » (ordonné, fiable), comme Trystero. */
interface ConnexionRtc {
    /** Côté initiateur : crée le canal « data », puis l'offre, appliquée en description locale. Renvoie le SDP. */
    suspend fun creerOffre(): String

    /** Côté répondant : applique l'offre, crée et applique la réponse. Renvoie le SDP de la réponse. */
    suspend fun repondre(offre: String): String

    /** Côté initiateur : applique la réponse reçue. */
    suspend fun appliquerReponse(reponse: String)
    fun ajouterCandidat(c: CandidatIce)
    fun sdpLocal(): String?
    fun sdpDistant(): String?
    fun canalOuvert(): Boolean

    /** Envoie une trame binaire ; false si le canal n'est pas ouvert. */
    fun envoyer(octets: ByteArray): Boolean
    fun fermer()
}

interface FabriqueRtc {
    fun creer(serveurs: List<ServeurIce>, ecouteur: EcouteurRtc): ConnexionRtc
}

/** Tout ce qu'il faut à une salle Trystero. */
class PlateformeLiaison(
    val crypto: CryptoTrystero,
    val prises: FabriquePrise,
    val rtc: FabriqueRtc,
    /** Identifiants TURN (relais pour les réseaux mobiles) ; liste vide en cas d'échec. */
    val serveursTurn: suspend () -> List<ServeurIce> = { emptyList() },
    val journal: (String) -> Unit = {},
)

/** Fragment d'utilisateur ICE d'une ligne de candidat (« ufrag … »), comme `RTCIceCandidate.usernameFragment`. */
fun ufragDe(candidat: String): String? = Regex(" ufrag (\\S+)").find(candidat)?.groupValues?.get(1)
