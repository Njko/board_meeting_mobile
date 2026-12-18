@file:OptIn(kotlin.time.ExperimentalTime::class)

package io.github.njko.boardmeeting.liaison

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlin.time.Clock

/*
 * Salle Trystero 0.27 (stratégie Nostr) réécrite en Kotlin, compatible avec le site : mêmes sujets,
 * même chiffrement des signaux, même poignée de main, mêmes trames sur le canal de données.
 *
 *   1. Chacun s'abonne, sur chaque relais, au sujet de la salle et à son propre sujet, et s'annonce
 *      régulièrement sur le sujet de la salle : {"peerId", "nonce"}.
 *   2. À l'annonce d'un pair, le plus petit identifiant fait l'offre WebRTC ; le plus grand lui envoie
 *      un simple « ping » ({"peerId"}) sur son sujet pour qu'il la fasse.
 *   3. Offre, réponse et candidats ICE passent par le sujet du destinataire, chiffrés en AES-GCM avec
 *      une clé tirée du mot de passe (le code de la partie) ; données associées « type|émetteur|offre ».
 *   4. Canal ouvert : poignée de main (Poignee.kt), puis « @_hsready » de part et d'autre ; le pair est
 *      alors relié et les actions passent (Trames.kt).
 */
class SalleTrystero(
    private val plateforme: PlateformeLiaison,
    private val appId: String,
    private val salle: String,
    private val motDePasse: String,
    private val relais: List<String>,
) : Salle {
    private val crypto = plateforme.crypto

    // Une seule « boucle » : tout l'état de la salle n'est touché que depuis ce fil.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val boucle = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    private val arrivees = mutableListOf<(String) -> Unit>()
    private val departs = mutableListOf<(String) -> Unit>()
    private val erreurs = mutableListOf<(String) -> Unit>()
    private val ecouteurs = mutableMapOf<String, MutableList<(JsonElement, String) -> Unit>>()

    override fun surArrivee(f: (String) -> Unit) { arrivees += f }
    override fun surDepart(f: (String) -> Unit) { departs += f }
    override fun surErreur(f: (String) -> Unit) { erreurs += f }
    override fun surMessage(action: String, f: (JsonElement, String) -> Unit) {
        ecouteurs.getOrPut(action) { mutableListOf() } += f
    }

    private var ferme = false
    private lateinit var cleAes: ByteArray
    private lateinit var cleAcces: CleP256
    private lateinit var cleUtilisateur: CleP256
    private lateinit var moi: String
    private lateinit var monUid: String
    private lateinit var sujetSalle: String
    private lateinit var monSujet: String
    private lateinit var texteSujetSalle: String
    private var serveursIce: List<ServeurIce> = emptyList()
    private val clients = mutableListOf<RelaisNostr>()
    private val pairs = mutableMapOf<String, Pair>()
    private var prochainTransfert = 0L

    private fun journal(m: String) = plateforme.journal("[$salle] $m")

    override fun demarrer() {
        boucle.launch {
            try {
                preparer()
            } catch (e: Exception) {
                journal("échec au démarrage : $e")
                erreurs.forEach { it("échec au démarrage") }
                return@launch
            }
            if (ferme) return@launch
            val cleNostr = crypto.nouvelleCleSchnorr()
            for (url in relais) {
                val client = RelaisNostr(url, plateforme, boucle, listOf(monSujet, sujetSalle), cleNostr, ::surSignal) {
                    // Annonce dès qu'un relais est prêt.
                    annoncerSur(clients.firstOrNull { it.url == url })
                }
                clients += client
                client.demarrer()
            }
            boucle.launch { boucleAnnonces() }
        }
    }

    /** Clés, identités et sujets (PBKDF2 à 600 000 tours : hors de la boucle). */
    private suspend fun preparer() {
        val (aes, cles) = withContext(Dispatchers.Default) {
            cleAesSalle(crypto, appId, salle, motDePasse) to (crypto.nouvelleCleP256() to crypto.nouvelleCleP256())
        }
        cleAes = aes
        cleAcces = cles.first
        cleUtilisateur = cles.second
        moi = identifiantDePair(crypto, clePubliqueCompacte(cleAcces.x, cleAcces.y))
        monUid = identifiantUtilisateur(crypto, clePubliqueCompacte(cleUtilisateur.x, cleUtilisateur.y))
        texteSujetSalle = jsonJs("Trystero", appId, salle)
        sujetSalle = hacherSujet(texteSujetSalle)
        monSujet = hacherSujet(jsonJs(texteSujetSalle, moi))
        val turn = withTimeoutOrNull(5_000) { plateforme.serveursTurn() } ?: emptyList()
        serveursIce = STUN_PAR_DEFAUT + turn
        journal("prête : moi=$moi, TURN=${turn.size}")
    }

    private fun hacherSujet(texte: String) = hacherSujet(crypto, texte)
    private fun sujetDe(pair: String) = hacherSujet(jsonJs(texteSujetSalle, pair))

    // --- Annonces -----------------------------------------------------------------------------

    private suspend fun boucleAnnonces() {
        for (attente in listOf(233L, 533L, 1333L, 5333L)) {
            delay(attente)
            annoncer()
        }
        while (!ferme) {
            delay(20_000)
            annoncer()
        }
    }

    private fun annoncer() = clients.forEach { annoncerSur(it) }

    private fun annoncerSur(client: RelaisNostr?) {
        if (ferme || client == null || !client.pret) return
        client.publier(sujetSalle, jsonJs(JsonObject(mapOf("peerId" to JsonPrimitive(moi), "nonce" to JsonPrimitive(nouvelIdentifiant(8, crypto::aleatoire))))))
    }

    private fun publierVers(pair: String, message: String) {
        val sujet = sujetDe(pair)
        clients.forEach { if (it.pret) it.publier(sujet, message) }
    }

    // --- Signaux reçus des relais -------------------------------------------------------------

    private inner class Pair(val id: String) {
        var rtc: ConnexionRtc? = null
        var offreId: String? = null
        var initiateur = false
        var signalEnvoye = false
        var distanteAppliquee = false
        val candidatsLocaux = mutableListOf<CandidatIce>()
        val candidatsDistants = mutableListOf<CandidatIce>()
        val rejeu = mutableListOf<String>()
        var dernierRejeu = 0L
        var dernierPing = 0L
        var canalOuvert = false
        var poignee: Channel<JsonElement>? = null
        var pretLocal = false
        var pretDistant = false
        var actif = false
        var minuterie: Job? = null
        val recus = mutableMapOf<Long, Reception>()
        val envois = mutableMapOf<Long, kotlin.Pair<Int, ByteArray>>()
    }

    private class Reception(val type: String, val format: Int, val tampon: ByteArray, val morceau: Int, var recu: Int = 0)

    private fun maintenant() = Clock.System.now().toEpochMilliseconds()

    private val ID_PAIR = Regex("^[0-9A-Za-z]{20}$")
    private val ID_OFFRE = Regex("^[\\w.~:!-]{1,64}$")

    private fun surSignal(sujet: String, contenu: String) {
        if (ferme || contenu.length > 131072) return
        if (sujet != sujetSalle && sujet != monSujet) return
        val m = lireJson(contenu) as? JsonObject ?: return
        val id = m.texteOuNull("peerId") ?: return
        if (!ID_PAIR.matches(id) || id == moi) return
        val offre = m.texteOuNull("offer")
        val reponse = m.texteOuNull("answer")
        val candidat = m.texteOuNull("candidate")
        val offreId = m.texteOuNull("offerId")
        if ((offre != null || reponse != null || candidat != null) && (offreId == null || !ID_OFFRE.matches(offreId))) return
        val p = pairs[id]
        if (p != null && p.actif && p.rtc?.canalOuvert() == true) return
        when {
            offre != null -> boucle.launch { recevoirOffre(id, offre, offreId!!) }
            reponse != null -> boucle.launch { recevoirReponse(id, reponse, offreId!!) }
            candidat != null -> boucle.launch { recevoirCandidat(id, candidat, offreId!!) }
            else -> surAnnonce(id)
        }
    }

    /** Annonce ou « ping » d'un pair. */
    private fun surAnnonce(id: String) {
        val p = pairs.getOrPut(id) { Pair(id) }
        if (p.rtc != null) return
        if (moi >= id) {
            // À lui de faire l'offre : on lui signale qu'on est là.
            val t = maintenant()
            if (t - p.dernierPing < 1_000) return
            p.dernierPing = t
            publierVers(id, jsonJs(JsonObject(mapOf("peerId" to JsonPrimitive(moi)))))
        } else {
            boucle.launch { faireOffre(p) }
        }
    }

    private fun chiffrer(type: String, emetteur: String, offreId: String, clair: String): String {
        val iv = crypto.aleatoire(12)
        val chiffre = crypto.aesGcmChiffrer(cleAes, iv, clair.encodeToByteArray(), "$type|$emetteur|$offreId".encodeToByteArray())
        return versBase64Url(iv + chiffre)
    }

    private fun dechiffrer(type: String, emetteur: String, offreId: String, texte: String): String? {
        val octets = depuisBase64Url(texte) ?: return null
        if (octets.size < 28) return null
        return try {
            crypto.aesGcmDechiffrer(cleAes, octets.copyOfRange(0, 12), octets.copyOfRange(12, octets.size), "$type|$emetteur|$offreId".encodeToByteArray()).decodeToString()
        } catch (_: Exception) {
            journal("signal $type de $emetteur indéchiffrable (mauvais code ?)")
            null
        }
    }

    private fun nouvelleConnexion(p: Pair): ConnexionRtc {
        lateinit var rtc: ConnexionRtc
        rtc = plateforme.rtc.creer(serveursIce, object : EcouteurRtc {
            override fun candidat(c: CandidatIce) {
                boucle.launch { candidatLocal(p, rtc, c) }
            }

            override fun canalOuvert() {
                boucle.launch { if (p.rtc === rtc) ouvertureCanal(p) }
            }

            override fun donnees(octets: ByteArray) {
                boucle.launch { if (p.rtc === rtc) recevoirTrame(p, octets) }
            }

            override fun fermee() {
                boucle.launch { if (p.rtc === rtc) oublier(p, "connexion fermée") }
            }
        })
        p.rtc = rtc
        // Sans canal ouvert dans les 30 secondes, on abandonne (une prochaine annonce relancera).
        p.minuterie?.cancel()
        p.minuterie = boucle.launch {
            delay(30_000)
            if (p.rtc === rtc && !p.actif) oublier(p, "délai de connexion dépassé")
        }
        return rtc
    }

    private suspend fun faireOffre(p: Pair) {
        if (ferme || p.rtc != null || pairs[p.id] !== p) return
        p.initiateur = true
        val offreId = nouvelIdentifiant(12, crypto::aleatoire)
        p.offreId = offreId
        val rtc = nouvelleConnexion(p)
        val sdp = try {
            rtc.creerOffre()
        } catch (e: Exception) {
            oublier(p, "offre impossible : $e")
            return
        }
        if (p.rtc !== rtc) return
        val message = jsonJs(JsonObject(mapOf("peerId" to JsonPrimitive(moi), "offerId" to JsonPrimitive(offreId), "offer" to JsonPrimitive(chiffrer("offer", moi, offreId, sdp)))))
        repeat(3) { essai ->
            if (p.rtc !== rtc || p.distanteAppliquee || ferme) return
            publierVers(p.id, message)
            if (essai == 0) {
                p.signalEnvoye = true
                p.candidatsLocaux.toList().also { p.candidatsLocaux.clear() }.forEach { envoyerCandidat(p, offreId, it) }
            }
            delay(if (essai == 0) 2_000 else 4_800)
        }
    }

    private suspend fun recevoirOffre(id: String, offre: String, offreId: String) {
        if (ferme) return
        val existant = pairs[id]
        if (existant != null && !existant.initiateur && existant.offreId == offreId && existant.rtc != null) {
            // Offre renvoyée : on renvoie notre réponse et nos candidats.
            val t = maintenant()
            if (t - existant.dernierRejeu >= 1_000) {
                existant.dernierRejeu = t
                existant.rejeu.forEach { publierVers(id, it) }
            }
            return
        }
        if (existant != null && existant.rtc != null) {
            if (existant.initiateur && moi < id) return // c'est notre offre qui compte
            if (existant.actif) return
            oublier(existant, "remplacé par une nouvelle offre", annoncer = false)
        }
        val clair = dechiffrer("offer", id, offreId, offre) ?: return
        if (ferme) return
        val p = Pair(id).also { pairs[id] = it }
        p.offreId = offreId
        val rtc = nouvelleConnexion(p)
        val sdp = try {
            rtc.repondre(clair)
        } catch (e: Exception) {
            oublier(p, "réponse impossible : $e")
            return
        }
        if (p.rtc !== rtc) return
        p.distanteAppliquee = true
        appliquerCandidatsDistants(p)
        val message = jsonJs(JsonObject(mapOf("peerId" to JsonPrimitive(moi), "offerId" to JsonPrimitive(offreId), "answer" to JsonPrimitive(chiffrer("answer", moi, offreId, sdp)))))
        p.rejeu += message
        publierVers(id, message)
        p.signalEnvoye = true
        p.candidatsLocaux.toList().also { p.candidatsLocaux.clear() }.forEach { envoyerCandidat(p, offreId, it) }
    }

    private suspend fun recevoirReponse(id: String, reponse: String, offreId: String) {
        val p = pairs[id] ?: return
        val rtc = p.rtc ?: return
        if (!p.initiateur || p.offreId != offreId || p.distanteAppliquee) return
        val clair = dechiffrer("answer", id, offreId, reponse) ?: return
        if (p.rtc !== rtc || p.distanteAppliquee) return
        p.distanteAppliquee = true
        try {
            rtc.appliquerReponse(clair)
        } catch (e: Exception) {
            oublier(p, "réponse inapplicable : $e")
            return
        }
        appliquerCandidatsDistants(p)
    }

    private fun recevoirCandidat(id: String, candidat: String, offreId: String) {
        val p = pairs[id] ?: return
        if (p.rtc == null || p.offreId != offreId || candidat.length > 4096) return
        val clair = dechiffrer("candidate", id, offreId, candidat) ?: return
        val o = lireJson(clair) as? JsonObject ?: return
        val ligne = o.texteOuNull("candidate")?.takeIf { it.isNotEmpty() } ?: return
        val c = CandidatIce(ligne, o.texteOuNull("sdpMid"), (o["sdpMLineIndex"] as? JsonPrimitive)?.intOrNull, o.texteOuNull("usernameFragment"))
        if (p.distanteAppliquee) p.rtc?.ajouterCandidat(c) else p.candidatsDistants += c
    }

    private fun appliquerCandidatsDistants(p: Pair) {
        val rtc = p.rtc ?: return
        p.candidatsDistants.toList().also { p.candidatsDistants.clear() }.forEach { rtc.ajouterCandidat(it) }
    }

    private fun candidatLocal(p: Pair, rtc: ConnexionRtc, c: CandidatIce) {
        if (p.rtc !== rtc || p.actif) return
        val offreId = p.offreId ?: return
        if (p.signalEnvoye) envoyerCandidat(p, offreId, c) else p.candidatsLocaux += c
    }

    private fun envoyerCandidat(p: Pair, offreId: String, c: CandidatIce) {
        val json = buildJsonObject {
            put("candidate", c.candidat)
            put("sdpMid", c.sdpMid?.let { JsonPrimitive(it) } ?: JsonNull)
            put("sdpMLineIndex", c.sdpMLineIndex?.let { JsonPrimitive(it) } ?: JsonNull)
            put("usernameFragment", c.usernameFragment?.let { JsonPrimitive(it) } ?: JsonNull)
        }
        val message = jsonJs(JsonObject(mapOf("peerId" to JsonPrimitive(moi), "offerId" to JsonPrimitive(offreId), "candidate" to JsonPrimitive(chiffrer("candidate", moi, offreId, jsonJs(json))))))
        if (!p.initiateur) p.rejeu += message
        publierVers(p.id, message)
    }

    // --- Canal ouvert : poignée de main ----------------------------------------------------------

    private fun ouvertureCanal(p: Pair) {
        if (p.canalOuvert) return
        p.canalOuvert = true
        val boite = Channel<JsonElement>(16)
        p.poignee = boite
        val rtc = p.rtc ?: return
        boucle.launch {
            val ok = withTimeoutOrNull(10_000) {
                try {
                    poignee(p, rtc, boite)
                } catch (e: Exception) {
                    journal("poignée de main avec ${p.id} : $e")
                    false
                }
            } ?: false
            if (p.rtc !== rtc) return@launch
            if (!ok) {
                oublier(p, "poignée de main échouée")
                return@launch
            }
            p.poignee = null
            p.pretLocal = true
            envoyerTrame(p, "@_hsready", Trames.chargeTexte(""))
            activerSiPret(p)
        }
    }

    private suspend fun poignee(p: Pair, rtc: ConnexionRtc, boite: Channel<JsonElement>): Boolean {
        val dtlsLocal = empreintesDtls(rtc.sdpLocal())
        val dtlsDistant = empreintesDtls(rtc.sdpDistant())
        if (dtlsLocal.isEmpty() || dtlsDistant.isEmpty()) return false
        val pk = clePubliqueCompacte(cleAcces.x, cleAcces.y)
        val uk = clePubliqueCompacte(cleUtilisateur.x, cleUtilisateur.y)
        fun revendication(etape: Int, nonce: String, extra: Map<String, String> = emptyMap()) = buildJsonObject {
            put(CLE_ETAPE, etape)
            put("n", nonce)
            put("dtls", buildJsonArray { dtlsLocal.forEach { add(JsonPrimitive(it)) } })
            put("uid", monUid)
            put("pk", pk)
            put("uk", uk)
            extra.forEach { (k, v) -> put(k, v) }
        }
        fun signer(t: ByteArray) = mapOf("ps" to versBase64Url(cleAcces.signer(t)), "us" to versBase64Url(cleUtilisateur.signer(t)))
        fun dtlsDistantRetenu(annonce: List<String>) = dtlsDistant.ifEmpty { annonce }

        if (moi < p.id) {
            val nonce = uuidAleatoire(crypto::aleatoire)
            envoyerTrame(p, "@_hsdata", Trames.charge(revendication(1, nonce)))
            val r = verifierRevendication(crypto, boite.receive(), 2, p.id, dtlsDistant, dtlsLocal) ?: return false
            val t = transcription(appId, salle, moi, p.id, nonce, r.nonce, dtlsLocal, dtlsDistantRetenu(r.dtls), monUid, r.uid)
            if (!verifierSignatures(crypto, t, r.ps!!, r.us!!, r)) return false
            envoyerTrame(p, "@_hsdata", Trames.charge(JsonObject(mapOf(CLE_ETAPE to JsonPrimitive(3)) + signer(t).mapValues { JsonPrimitive(it.value) })))
            return true
        }
        val r = verifierRevendication(crypto, boite.receive(), 1, p.id, dtlsDistant, dtlsLocal) ?: return false
        val nonce = uuidAleatoire(crypto::aleatoire)
        val t = transcription(appId, salle, p.id, moi, r.nonce, nonce, dtlsDistantRetenu(r.dtls), dtlsLocal, r.uid, monUid)
        envoyerTrame(p, "@_hsdata", Trames.charge(revendication(2, nonce, signer(t))))
        val m3 = boite.receive() as? JsonObject ?: return false
        if ((m3[CLE_ETAPE] as? JsonPrimitive)?.intOrNull != 3) return false
        val ps = m3.texteOuNull("ps") ?: return false
        val us = m3.texteOuNull("us") ?: return false
        return verifierSignatures(crypto, t, ps, us, r)
    }

    private fun activerSiPret(p: Pair) {
        if (p.actif || !p.pretLocal || !p.pretDistant || pairs[p.id] !== p) return
        p.actif = true
        p.minuterie?.cancel()
        journal("relié à ${p.id}")
        arrivees.forEach { it(p.id) }
    }

    // --- Trames du canal de données ----------------------------------------------------------------

    private fun recevoirTrame(p: Pair, octets: ByteArray) {
        val t = Trames.lire(octets) ?: return oublier(p, "trame invalide")
        when (t) {
            is Trames.Recu.Message -> livrer(p, t.type, t.format, t.donnees)
            is Trames.Recu.Offre -> {
                if (!p.actif || t.taille > 4 * 1024 * 1024 || p.recus.size >= 8) {
                    envoyerOctets(p, Trames.controle(Trames.REFUS, t.id))
                    return
                }
                p.recus[t.id] = Reception(t.type, t.format, ByteArray(t.taille.toInt()), if (t.large) Trames.MORCEAU_LARGE else Trames.MORCEAU_ETROIT)
                envoyerOctets(p, Trames.controle(Trames.ACCORD, t.id))
            }
            is Trames.Recu.Morceau -> {
                val r = p.recus[t.id] ?: return
                val pos = t.position.toInt()
                if (pos % r.morceau != 0 || pos >= r.tampon.size || t.donnees.size != minOf(r.morceau, r.tampon.size - pos)) return oublier(p, "morceau invalide")
                t.donnees.copyInto(r.tampon, pos)
                r.recu += t.donnees.size
                if (r.recu >= r.tampon.size) {
                    p.recus.remove(t.id)
                    livrer(p, r.type, r.format, r.tampon)
                }
            }
            is Trames.Recu.Controle -> when (t.genre) {
                Trames.ACCORD -> p.envois.remove(t.id)?.let { (_, donnees) ->
                    var pos = 0
                    while (pos < donnees.size) {
                        val fin = minOf(donnees.size, pos + Trames.MORCEAU_ETROIT)
                        envoyerOctets(p, Trames.morceau(t.id, pos, donnees, pos, fin))
                        pos = fin
                    }
                }
                Trames.REFUS -> p.envois.remove(t.id)
                Trames.ANNULATION -> p.recus.remove(t.id)
            }
        }
    }

    private fun livrer(p: Pair, type: String, format: Int, donnees: ByteArray) {
        val valeur: JsonElement = when (format) {
            Trames.JSON -> lireJson(donnees.decodeToString()) ?: return oublier(p, "JSON invalide")
            Trames.TEXTE -> JsonPrimitive(donnees.decodeToString())
            else -> return
        }
        when (type) {
            "@_hsdata" -> p.poignee?.trySend(valeur)
            "@_hsready" -> {
                p.pretDistant = true
                activerSiPret(p)
            }
            "@_leave" -> oublier(p, "a quitté la salle")
            else -> if (p.actif && !type.startsWith("@_")) ecouteurs[type]?.forEach { it(valeur, p.id) }
        }
    }

    private fun envoyerOctets(p: Pair, octets: ByteArray) {
        if (p.rtc?.envoyer(octets) != true) journal("envoi impossible vers ${p.id}")
    }

    private fun envoyerTrame(p: Pair, type: String, charge: kotlin.Pair<Int, ByteArray>) {
        val (format, donnees) = charge
        val trame = Trames.enLigne(type, format, donnees)
        if (trame != null) {
            envoyerOctets(p, trame)
        } else {
            val id = prochainTransfert++ and 0xffffffffL
            p.envois[id] = charge
            envoyerOctets(p, Trames.offre(type, format, id, donnees.size))
        }
    }

    override fun envoyer(action: String, donnees: JsonElement, cible: String?) {
        boucle.launch {
            if (ferme) return@launch
            val charge = Trames.charge(donnees)
            pairs.values.filter { it.actif && (cible == null || it.id == cible) }.forEach { envoyerTrame(it, action, charge) }
        }
    }

    // --- Départs ----------------------------------------------------------------------------------

    private fun oublier(p: Pair, raison: String, annoncer: Boolean = true) {
        if (pairs[p.id] === p) pairs.remove(p.id)
        val rtc = p.rtc
        p.rtc = null
        p.minuterie?.cancel()
        p.poignee?.close()
        rtc?.fermer()
        journal("pair ${p.id} oublié : $raison")
        if (p.actif) {
            p.actif = false
            departs.forEach { it(p.id) }
        }
        if (annoncer && !ferme) annoncer()
    }

    override fun quitter() {
        boucle.launch {
            if (ferme) return@launch
            for (p in pairs.values.toList()) {
                if (p.actif) envoyerTrame(p, "@_leave", Trames.chargeTexte(""))
            }
            ferme = true
            delay(150)
            pairs.values.toList().forEach { it.rtc?.fermer() }
            pairs.clear()
            clients.forEach { it.fermer() }
            boucle.cancel()
        }
    }

    companion object {
        val STUN_PAR_DEFAUT = listOf(
            ServeurIce(listOf("stun:stun.l.google.com:19302")),
            ServeurIce(listOf("stun:stun1.l.google.com:19302")),
            ServeurIce(listOf("stun:stun2.l.google.com:19302")),
            ServeurIce(listOf("stun:stun.cloudflare.com:3478")),
        )
    }
}

/** HKDF-SHA256 (RFC 5869), comme `crypto.subtle.deriveKey({ name: "HKDF" })`. */
/** Sujet Nostr : base64url(sha256(texte)), comme hashTopic de Trystero. */
fun hacherSujet(crypto: CryptoTrystero, texte: String): String = versBase64Url(crypto.sha256(texte.encodeToByteArray()))

/** Clé AES-GCM de la salle tirée du mot de passe (PBKDF2 600 000 tours, puis HKDF), comme genKey de Trystero. */
fun cleAesSalle(crypto: CryptoTrystero, appId: String, salle: String, motDePasse: String): ByteArray {
    val sel = crypto.sha256(jsonJs("trystero:pbkdf2-master:v3", appId, salle).encodeToByteArray())
    val maitre = crypto.pbkdf2Sha256(motDePasse.encodeToByteArray(), sel, 600_000, 32)
    return hkdfSha256(crypto, maitre, ByteArray(32), "trystero:room-aes:v3".encodeToByteArray(), 32).also { maitre.fill(0) }
}

fun hkdfSha256(crypto: CryptoTrystero, ikm: ByteArray, sel: ByteArray, info: ByteArray, longueur: Int): ByteArray {
    val prk = crypto.hmacSha256(sel, ikm)
    val sortie = ByteArray(longueur)
    var t = ByteArray(0)
    var n = 1
    var pos = 0
    while (pos < longueur) {
        t = crypto.hmacSha256(prk, t + info + byteArrayOf(n.toByte()))
        val k = minOf(t.size, longueur - pos)
        t.copyInto(sortie, pos, 0, k)
        pos += k
        n++
    }
    return sortie
}
