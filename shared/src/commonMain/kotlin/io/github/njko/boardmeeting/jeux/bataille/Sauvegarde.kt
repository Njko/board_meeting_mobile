package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.partie.Partie
import io.github.njko.boardmeeting.partie.Stockage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Partie en ligne gardée sur l'appareil pour la reprendre après la fermeture de l'application, comme le
 * site avec son localStorage. Une seule à la fois. L'organisateur garde toute la partie ; l'invité, son
 * jeton (l'organisateur le reconnaît à son retour) et sa flotte.
 */
@Serializable
data class SauvegardeBataille(
    val role: Role,
    val code: String,
    val prenom: String,
    val camp: Camp,
    val partie: PartieBataille? = null,
    val jeton: String? = null,
)

object Sauvegardes {
    private const val CLE = "bataille-en-cours"
    private val json = Json { ignoreUnknownKeys = true }

    fun lire(stockage: Stockage?): SauvegardeBataille? {
        val texte = stockage?.lire(CLE) ?: return null
        val s = try {
            json.decodeFromString(SauvegardeBataille.serializer(), texte)
        } catch (_: Exception) {
            return null
        }
        val valide = Partie.lireCode(s.code) == s.code && when (s.role) {
            Role.HOTE -> s.partie?.code == s.code
            Role.INVITE -> Partie.jetonValide(s.jeton)
        }
        return s.takeIf { valide }
    }

    fun ecrire(stockage: Stockage?, s: SauvegardeBataille) = stockage?.ecrire(CLE, json.encodeToString(SauvegardeBataille.serializer(), s))

    fun effacer(stockage: Stockage?) = stockage?.ecrire(CLE, null)
}
