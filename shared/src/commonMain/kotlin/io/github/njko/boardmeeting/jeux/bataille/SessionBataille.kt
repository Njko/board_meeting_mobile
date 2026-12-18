package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.liaison.Salle
import io.github.njko.boardmeeting.liaison.jsonJs
import io.github.njko.boardmeeting.partie.Partie
import io.github.njko.boardmeeting.partie.Stockage
import io.github.njko.boardmeeting.partie.stockageLocal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/*
 * Une partie de touché-coulé en ligne, d'un côté de la table : portage de liaisonHote / liaisonInvite
 * (js/liaison.js) et de la tenue de partie de js/app.js. Les messages et l'état échangés sont ceux du
 * site : l'appareil peut être face au site ou à un autre appareil, organisateur comme invité.
 *
 * Tout se passe sur un seul fil (la boucle de la session) ; l'écran observe [etat].
 */

enum class Liaison { RECHERCHE, RELIE, PLEIN }

data class EtatSession(
    val role: Role,
    val code: String,
    /** Partie vue par les joueurs ; null tant que l'invité n'a rien reçu. */
    val vue: VueTable?,
    val camp: Camp,
    val placement: Placement,
    val liaison: Liaison = Liaison.RECHERCHE,
    /** Dernier message à annoncer (région live). */
    val message: String = "",
    val erreur: Boolean = false,
    /** Côté hôte, en fin de manche : la flotte que l'invité a dévoilée (l'invité la lit dans [vue]). */
    val flotteInvite: List<Navire>? = null,
)

private val MESSAGES_INVITE = listOf("pret", "tir", "reponse", "devoile")

abstract class SessionBataille(protected val salle: Salle, initial: EtatSession, private val stockage: Stockage?) {
    @OptIn(ExperimentalCoroutinesApi::class)
    protected val boucle = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    protected val _etat = MutableStateFlow(initial)
    val etat: StateFlow<EtatSession> = _etat.asStateFlow()
    val role get() = _etat.value.role

    protected fun dans(f: () -> Unit) {
        boucle.launch { f() }
    }

    protected fun annoncer(message: String, erreur: Boolean = false) = _etat.update { it.copy(message = message, erreur = erreur) }

    // --- Placement (commun aux deux rôles) ----------------------------------------------------------

    fun placer(action: (Placement) -> Placement.Etape) = dans {
        val e = _etat.value
        if (e.camp.flotte != null) return@dans
        val etape = action(e.placement)
        _etat.value = e.copy(placement = etape.placement, message = etape.message, erreur = etape.erreur)
    }

    fun valider() = dans {
        val e = _etat.value
        if (e.camp.flotte != null) return@dans
        val flotte = e.placement.flotte() ?: return@dans
        val sel = Bataille.nouveauSel()
        _etat.value = e.copy(camp = e.camp.copy(flotte = flotte, sel = sel, empreinte = Bataille.engagement(flotte, sel)), message = "Flotte validée.", erreur = false)
        apresValidation()
    }

    /** Ce qu'il faut garder pour reprendre la partie après la fermeture de l'application. */
    protected abstract fun sauvegarde(): SauvegardeBataille

    protected fun sauver() {
        Sauvegardes.ecrire(stockage, sauvegarde())
    }

    protected abstract fun apresValidation()
    abstract fun tirer(case: Int)
    open fun revanche() {}

    fun fermer() {
        salle.quitter()
        boucle.cancel()
    }

    protected fun nouveauPlacement(regles: Regles) = Placement(regles = regles)
}

/** Organisateur : tient la partie, l'envoie à son invité à chaque changement. */
class SessionHote(
    salle: Salle,
    code: String,
    prenom: String,
    regles: Regles,
    reprise: SauvegardeBataille? = null,
    stockage: Stockage? = stockageLocal(),
) : SessionBataille(salle, initialHote(code, prenom, regles, reprise), stockage) {

    private var partie = reprise?.partie ?: Table.nouvellePartie(code, prenom, regles)
    private var invite: String? = null
    private var dernier: String? = null

    init {
        salle.surMessage("bonjour") { d, pair -> dans { bonjour(d, pair) } }
        for (type in MESSAGES_INVITE) salle.surMessage(type) { d, pair -> dans { if (pair == invite) message(type, d) } }
        salle.surDepart { pair ->
            dans {
                if (pair == invite) {
                    invite = null
                    publier(liaison = Liaison.RECHERCHE)
                }
            }
        }
        salle.demarrer()
        sauver()
    }

    override fun sauvegarde() = SauvegardeBataille(Role.HOTE, partie.code, partie.hote.prenom, _etat.value.camp, partie = partie)

    private fun bonjour(d: JsonElement, pair: String) {
        val o = d as? JsonObject ?: return
        val jeton = (o["jeton"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (!Partie.jetonValide(jeton)) return
        val prenom = (o["prenom"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val suite = Table.accueillir(partie, jeton!!, prenom)
        if (suite == null) {
            salle.envoyer("plein", JsonObject(emptyMap()), pair)
            return
        }
        val nouveau = partie.invite == null
        partie = suite
        invite = pair
        dernier = null
        if (nouveau) annoncer("${suite.invite?.prenom} a rejoint la partie.")
        apresChangement(Liaison.RELIE)
    }

    private fun message(type: String, d: JsonElement) {
        val o = d as? JsonObject ?: return
        val camp = _etat.value.camp
        val suite = when (type) {
            "pret" -> Table.engager(partie, Role.INVITE, (o["empreinte"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
            "tir" -> {
                val flotte = camp.flotte ?: return
                val i = Table.nombre(o["i"]) ?: return
                val c = Table.nombre(o["case"]) ?: return
                Table.tirer(partie, Role.INVITE, c, i)?.let { Table.repondreAvecFlotte(it, Role.HOTE, i, flotte) ?: it }
            }
            "reponse" -> {
                val i = Table.nombre(o["i"]) ?: return
                val resultat = Resultat.entries.firstOrNull { it.code == (o["resultat"] as? JsonPrimitive)?.content }
                val navire = (o["navire"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                Table.repondre(partie, Role.INVITE, i, resultat, navire)
            }
            "devoile" -> Table.devoiler(partie, Role.INVITE, Table.lireFlotteJson(o["flotte"], partie.regles) ?: brute(o["flotte"]), (o["sel"] as? JsonPrimitive)?.content)
            else -> null
        } ?: return
        partie = suite
        apresChangement()
    }

    /** Flotte dévoilée invalide : gardée pour que la vérification le dise. */
    private fun brute(e: JsonElement?): List<Navire>? = (e as? kotlinx.serialization.json.JsonArray)?.let { emptyList() }

    /** Après chaque changement : dévoiler sa flotte et vérifier celle de l'invité en fin de manche, diffuser. */
    private fun apresChangement(liaison: Liaison? = null) {
        var camp = _etat.value.camp
        if (camp.manche != partie.manche) camp = Camp(partie.manche)
        if (partie.phase == Phase.FIN && !partie.devoile.containsKey(Role.HOTE) && camp.flotte != null) {
            partie = partie.copy(devoile = partie.devoile + (Role.HOTE to Devoilement(camp.flotte!!, camp.sel!!)))
        }
        val di = partie.devoile[Role.INVITE]
        if (partie.phase == Phase.FIN && di != null && partie.verif[Role.INVITE] == null) {
            val v = Table.verifier(di, partie.empreintes[Role.INVITE], Table.tirsDe(partie.tirs, Role.HOTE), partie.regles)
            partie = partie.copy(verif = partie.verif + (Role.INVITE to v))
            camp = camp.copy(verifAdv = v)
        }
        _etat.update {
            it.copy(
                vue = Table.vue(partie),
                camp = camp,
                flotteInvite = partie.devoile[Role.INVITE]?.flotte?.takeIf { partie.phase == Phase.FIN && it.isNotEmpty() },
                placement = if (it.camp.manche != camp.manche) nouveauPlacement(partie.regles) else it.placement,
            )
        }
        publier(liaison)
        diffuser()
        sauver()
    }

    private fun publier(liaison: Liaison? = null) {
        if (liaison != null) _etat.update { it.copy(liaison = liaison) }
    }

    /** Envoie l'état à l'invité s'il a changé depuis le dernier envoi. */
    private fun diffuser() {
        val cible = invite ?: return
        val e = Table.etatPublic(partie)
        val texte = jsonJs(e)
        if (texte == dernier) return
        dernier = texte
        salle.envoyer("etat", e, cible)
    }

    override fun apresValidation() {
        val empreinte = _etat.value.camp.empreinte
        Table.engager(partie, Role.HOTE, empreinte)?.let { partie = it }
        apresChangement()
    }

    override fun tirer(case: Int) = dans {
        val suite = Table.tirer(partie, Role.HOTE, case) ?: return@dans
        partie = suite
        annoncer("Tir en ${Bataille.nomCase(case)}.")
        apresChangement()
    }

    override fun revanche() = dans {
        partie = Table.revanche(partie) ?: return@dans
        annoncer("Nouvelle manche.")
        apresChangement()
    }

    private companion object {
        fun initialHote(code: String, prenom: String, regles: Regles, reprise: SauvegardeBataille?): EtatSession {
            val partie = reprise?.partie ?: Table.nouvellePartie(code, prenom, regles)
            val camp = reprise?.camp?.takeIf { it.manche == partie.manche } ?: Camp(partie.manche)
            return EtatSession(Role.HOTE, code, Table.vue(partie), camp, Placement(regles = partie.regles))
        }
    }
}

/** Invité : se présente à l'organisateur, suit son état, lui envoie ce qu'il attend. */
class SessionInvite(
    salle: Salle,
    code: String,
    private val prenom: String,
    private val jeton: String = Partie.nouveauJeton(),
    camp: Camp = Camp(0),
    stockage: Stockage? = stockageLocal(),
) : SessionBataille(salle, EtatSession(Role.INVITE, code, null, camp, Placement()), stockage) {

    private var hote: String? = null

    init {
        salle.surArrivee { pair ->
            salle.envoyer("bonjour", buildJsonObject { put("jeton", jeton); put("prenom", prenom) }, pair)
        }
        salle.surDepart { pair ->
            dans {
                if (pair == hote) {
                    hote = null
                    _etat.update { it.copy(liaison = Liaison.RECHERCHE) }
                }
            }
        }
        salle.surMessage("plein") { _, _ -> dans { if (hote == null) _etat.update { it.copy(liaison = Liaison.PLEIN) } } }
        salle.surMessage("etat") { d, pair ->
            dans {
                if (hote != pair) {
                    hote = pair
                    _etat.update { it.copy(liaison = Liaison.RELIE) }
                }
                val vue = Table.lireEtat(d) ?: return@dans
                _etat.update { e ->
                    val nouvelleManche = e.camp.manche != vue.manche
                    e.copy(
                        vue = vue,
                        camp = if (nouvelleManche) Camp(vue.manche) else e.camp,
                        placement = if (nouvelleManche || e.placement.regles != vue.regles) Placement(regles = vue.regles) else e.placement,
                    )
                }
                synchro()
            }
        }
        salle.demarrer()
        sauver()
    }

    override fun sauvegarde() = SauvegardeBataille(Role.INVITE, _etat.value.code, prenom, _etat.value.camp, jeton = jeton)

    /** Envoie à l'organisateur ce que l'état reçu ne montre pas encore, et vérifie sa flotte en fin de manche. */
    private fun synchro() {
        val e = _etat.value
        val vue = e.vue ?: return
        var camp = e.camp
        vue.empreintes[Role.HOTE]?.let { if (camp.empreinteAdv == null) camp = camp.copy(empreinteAdv = it) }
        camp.tir?.let { if (vue.tirs.size > it.i || vue.phase != Phase.COMBAT) camp = camp.copy(tir = null) }
        val dh = vue.devoileHote
        if (vue.phase == Phase.FIN && dh != null && camp.verifAdv == null && camp.empreinteAdv != null) {
            camp = camp.copy(verifAdv = Table.verifier(dh, camp.empreinteAdv, Table.tirsDe(vue.tirs, Role.INVITE), vue.regles))
        }
        _etat.update { it.copy(camp = camp) }
        sauver()
        val cible = hote ?: return
        for ((type, d) in Table.messagesInvite(vue, camp)) salle.envoyer(type, d, cible)
    }

    override fun apresValidation() = synchro()

    override fun tirer(case: Int) = dans {
        val e = _etat.value
        val vue = e.vue ?: return@dans
        if (Table.aQui(vue) != Role.INVITE || e.camp.tir != null) return@dans
        if (Table.tirsDe(vue.tirs, Role.INVITE).any { it.case == case }) return@dans
        _etat.update { it.copy(camp = it.camp.copy(tir = TirPrevu(vue.tirs.size, case)), message = "Tir en ${Bataille.nomCase(case)}.", erreur = false) }
        synchro()
    }
}
