@file:OptIn(kotlin.time.ExperimentalTime::class)

package io.github.njko.boardmeeting.liaison

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.time.Clock

/*
 * Mise en relation par des relais Nostr, comme @trystero-p2p/nostr 0.27 : chaque message est un
 * événement éphémère (kind 20000–29999 tiré du sujet) marqué d'une étiquette « x » qui porte le sujet,
 * signé (Schnorr) par une clé jetable propre à la salle.
 */

/** Kind Nostr d'un sujet : FNV-1a 32 bits sur les unités UTF-16, ramené entre 20000 et 29999. */
fun kindDuSujet(sujet: String): Int {
    var h = 2166136261L.toInt()
    for (c in sujet) h = (h xor c.code) * 16777619
    return ((h.toLong() and 0xffffffffL) % 10000 + 20000).toInt()
}

private fun maintenantSecondes(): Long = Clock.System.now().epochSeconds

/** Événement Nostr signé, prêt à envoyer : `["EVENT", {...}]`. */
fun evenementNostr(sujet: String, contenu: String, cle: CleSchnorr, crypto: CryptoTrystero, date: Long = maintenantSecondes()): String {
    val kind = kindDuSujet(sujet)
    val pubkey = cle.publique.hexa()
    val tags = listOf(listOf("x", sujet))
    val id = crypto.sha256(jsonJs(0, pubkey, date, kind, tags, contenu).encodeToByteArray())
    val evenement = linkedMapOf(
        "kind" to kind,
        "tags" to tags,
        "created_at" to date,
        "content" to contenu,
        "pubkey" to pubkey,
        "id" to id.hexa(),
        "sig" to cle.signer(id).hexa(),
    )
    return jsonJs("EVENT", evenement)
}

/**
 * Un relais : connexion (et reconnexion) WebSocket, abonnement aux sujets, publication. Toutes les
 * méthodes s'appellent depuis la boucle de la salle ; les rappels y reviennent aussi.
 */
internal class RelaisNostr(
    val url: String,
    private val plateforme: PlateformeLiaison,
    private val boucle: CoroutineScope,
    private val sujets: List<String>,
    private val cle: CleSchnorr,
    private val surMessage: (sujet: String, contenu: String) -> Unit,
    private val surPret: () -> Unit,
) {
    private var prise: Prise? = null
    private var ouverte = false
    private var ferme = false
    private var tentatives = 0
    private var relance: Job? = null
    private val abonnement = nouvelIdentifiant(64, plateforme.crypto::aleatoire)
    private val enAttente = ArrayDeque<String>()

    fun demarrer() = connecter()

    private fun connecter() {
        if (ferme) return
        ouverte = false
        prise = plateforme.prises.ouvrir(url, object : EcouteurPrise {
            override fun ouverte() {
                boucle.launch { surOuverture() }
            }

            override fun message(texte: String) {
                boucle.launch { recevoir(texte) }
            }

            override fun fermee() {
                boucle.launch { surFermeture() }
            }
        })
    }

    private fun surOuverture() {
        if (ferme) return
        ouverte = true
        tentatives = 0
        abonner()
        while (enAttente.isNotEmpty()) prise?.envoyer(enAttente.removeFirst())
        surPret()
    }

    private fun abonner() {
        val filtre = linkedMapOf(
            "kinds" to sujets.map(::kindDuSujet).distinct(),
            "since" to maxOf(0L, maintenantSecondes() - 60),
            "#x" to sujets,
        )
        prise?.envoyer(jsonJs("REQ", abonnement, filtre))
    }

    private fun surFermeture() {
        if (ferme || !ouverte && prise == null) return
        ouverte = false
        prise = null
        plateforme.journal("relais $url fermé")
        val attente = minOf(30_000L, 1_000L shl minOf(tentatives++, 5))
        relance?.cancel()
        relance = boucle.launch {
            delay(attente)
            connecter()
        }
    }

    private fun recevoir(texte: String) {
        if (ferme) return
        val msg = lireJson(texte) as? JsonArray ?: return
        val type = (msg.getOrNull(0) as? JsonPrimitive)?.contentOrNull
        when (type) {
            "EVENT" -> {
                if ((msg.getOrNull(1) as? JsonPrimitive)?.contentOrNull != abonnement) return
                val ev = msg.getOrNull(2) as? JsonObject ?: return
                val contenu = (ev["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return
                val sujet = (ev["tags"] as? JsonArray)
                    ?.mapNotNull { it as? JsonArray }
                    ?.firstOrNull { (it.getOrNull(0) as? JsonPrimitive)?.contentOrNull == "x" }
                    ?.let { (it.getOrNull(1) as? JsonPrimitive)?.contentOrNull } ?: return
                if (sujet in sujets) surMessage(sujet, contenu)
            }
            "CLOSED" -> {
                if ((msg.getOrNull(1) as? JsonPrimitive)?.contentOrNull != abonnement) return
                plateforme.journal("relais $url : abonnement refusé (${msg.getOrNull(2)})")
                boucle.launch {
                    delay(5_333)
                    if (ouverte) abonner()
                }
            }
            "NOTICE" -> plateforme.journal("relais $url : ${msg.getOrNull(1)}")
            "OK" -> if ((msg.getOrNull(2) as? JsonPrimitive)?.contentOrNull == "false") {
                plateforme.journal("relais $url : événement refusé (${msg.getOrNull(3)})")
            }
        }
    }

    /** Publie un message sur un sujet (gardé en attente tant que la prise n'est pas ouverte). */
    fun publier(sujet: String, contenu: String) {
        if (ferme) return
        val ev = evenementNostr(sujet, contenu, cle, plateforme.crypto)
        if (ouverte) {
            prise?.envoyer(ev)
        } else {
            if (enAttente.size >= 32) enAttente.removeFirst()
            enAttente.addLast(ev)
        }
    }

    val pret: Boolean get() = ouverte

    fun fermer() {
        if (ferme) return
        if (ouverte) prise?.envoyer(jsonJs("CLOSE", abonnement))
        ferme = true
        relance?.cancel()
        prise?.fermer()
        prise = null
    }
}
