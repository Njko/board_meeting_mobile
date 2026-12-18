package io.github.njko.boardmeeting.liaison

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Prises WebSocket vers les relais Nostr, avec OkHttp. */
object PrisesOkHttp : FabriquePrise {
    internal val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .pingInterval(25, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    override fun ouvrir(url: String, ecouteur: EcouteurPrise): Prise {
        val ws = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = ecouteur.ouverte()
            override fun onMessage(webSocket: WebSocket, text: String) = ecouteur.message(text)
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = ecouteur.fermee()
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = ecouteur.fermee()
        })
        return object : Prise {
            override fun envoyer(texte: String) = ws.send(texte)
            override fun fermer() {
                ws.close(1000, null)
            }
        }
    }
}

/**
 * Relais TURN Metered, compte partagé avec le site (js/turn.js) : la clé est publique par nature, elle
 * ne sert qu'à obtenir des identifiants TURN temporaires.
 */
object TurnMetered {
    const val ORIGINE = "https://prono-party.metered.live"
    const val CLE = "91cc5302388a11d2151bb7ce5e06ebaa342e"

    @Volatile
    private var cache: Pair<Long, List<ServeurIce>>? = null

    suspend fun serveurs(): List<ServeurIce> = withContext(Dispatchers.IO) {
        cache?.let { (expire, s) -> if (expire > System.currentTimeMillis() && s.isNotEmpty()) return@withContext s }
        try {
            val requete = Request.Builder().url("$ORIGINE/api/v1/turn/credentials?apiKey=${URLEncoder.encode(CLE, "UTF-8")}").build()
            PrisesOkHttp.client.newBuilder().callTimeout(4, TimeUnit.SECONDS).build().newCall(requete).execute().use { r ->
                if (!r.isSuccessful) return@withContext emptyList()
                val serveurs = nettoyer(lireJson(r.body.string()))
                cache = System.currentTimeMillis() + 6 * 3600_000L to serveurs
                serveurs
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Garde les entrées turn:/turns: plausibles, comme nettoyerServeurs du site. */
    fun nettoyer(brut: kotlinx.serialization.json.JsonElement?): List<ServeurIce> =
        (brut as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val urls = when (val u = o["urls"]) {
                is JsonPrimitive -> listOf(u.content)
                is JsonArray -> u.mapNotNull { (it as? JsonPrimitive)?.content }
                else -> emptyList()
            }.filter { Regex("^turns?:", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            val utilisateur = o.texteOuNull("username")
            val secret = o.texteOuNull("credential")
            if (urls.isEmpty() || utilisateur == null || secret == null) null else ServeurIce(urls, utilisateur, secret)
        }.take(8)
}
