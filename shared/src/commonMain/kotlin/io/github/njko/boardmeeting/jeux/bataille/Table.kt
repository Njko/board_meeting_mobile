package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.jeux.bataille.Bataille.CASES_FLOTTE
import io.github.njko.boardmeeting.jeux.bataille.Bataille.FLOTTE
import io.github.njko.boardmeeting.jeux.bataille.Bataille.NAVIRES
import io.github.njko.boardmeeting.jeux.bataille.Bataille.TAILLE
import io.github.njko.boardmeeting.partie.Partie
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/*
 * Déroulement d'une partie de touché-coulé à deux : portage de `js/table.js` du site.
 *
 * L'organisateur (« hôte ») tient la partie ([PartieBataille]) : journal des tirs, ordre de jeu, score.
 * Son invité en reçoit la partie publique ([VueTable], au format JSON du site). Chacun garde sa flotte
 * pour lui ([Camp]) et répond lui-même aux tirs adverses ; empreintes et vérification de fin de manche
 * garantissent que personne n'a menti. Module pur : chaque action renvoie le nouvel état, ou null si
 * elle est refusée.
 */

@Serializable
enum class Role(val code: String) {
    HOTE("hote"),
    INVITE("invite");

    val adversaire: Role get() = if (this == HOTE) INVITE else HOTE

    companion object {
        fun de(code: String?): Role? = entries.firstOrNull { it.code == code }
    }
}

@Serializable
enum class Phase(val code: String) {
    ATTENTE("attente"),
    PLACEMENT("placement"),
    COMBAT("combat"),
    FIN("fin");

    companion object {
        fun de(code: String?): Phase? = entries.firstOrNull { it.code == code }
    }
}

/** Un tir de la partie ; [resultat] null tant que la cible n'a pas répondu. */
@Serializable
data class Coup(val par: Role, val case: Int, val resultat: Resultat? = null, val navire: String? = null) {
    val tir: Tir get() = Tir(case, resultat, navire)
}

@Serializable
data class Devoilement(val flotte: List<Navire>, val sel: String)

/** Vérification de la flotte d'un joueur par son adversaire. */
@Serializable
data class Controle(val ok: Boolean, val raison: String? = null)

@Serializable
data class Joueur(val prenom: String, val jeton: String? = null)

/** Tir préparé par l'invité, en attente d'être pris en compte par l'organisateur. */
@Serializable
data class TirPrevu(val i: Int, val case: Int)

/** Ce que chaque joueur garde pour lui pendant une manche. */
@Serializable
data class Camp(
    val manche: Int,
    val flotte: List<Navire>? = null,
    val sel: String? = null,
    val empreinte: String? = null,
    val empreinteAdv: String? = null,
    val verifAdv: Controle? = null,
    val tir: TirPrevu? = null,
)

/** La partie complète, chez l'organisateur. */
@Serializable
data class PartieBataille(
    val code: String,
    val regles: Regles,
    val hote: Joueur,
    val invite: Joueur? = null,
    val manche: Int = 1,
    val scores: Map<Role, Int> = mapOf(Role.HOTE to 0, Role.INVITE to 0),
    val phase: Phase = Phase.PLACEMENT,
    val empreintes: Map<Role, String> = emptyMap(),
    val premier: Role? = null,
    val tirs: List<Coup> = emptyList(),
    val gagnant: Role? = null,
    val anomalie: Boolean = false,
    val devoile: Map<Role, Devoilement> = emptyMap(),
    val verif: Map<Role, Controle> = emptyMap(),
)

/** Ce que voient les deux joueurs : la partie sans les secrets (l'invité la reçoit de l'organisateur). */
data class VueTable(
    val regles: Regles,
    val prenomHote: String,
    val prenomInvite: String?,
    val manche: Int,
    val scores: Map<Role, Int>,
    val phase: Phase,
    val empreintes: Map<Role, String>,
    val premier: Role?,
    val tirs: List<Coup>,
    val gagnant: Role?,
    val anomalie: Boolean,
    val devoileHote: Devoilement?,
    val devoileInvite: Boolean,
    val verifInvite: Controle?,
) {
    fun prenom(role: Role) = if (role == Role.HOTE) prenomHote else prenomInvite
}

object Table {
    fun nouvellePartie(code: String, prenom: String, regles: Regles) =
        PartieBataille(code = code, regles = regles, hote = Joueur(Partie.nettoyerPrenom(prenom)))

    /** Phase affichée : « attente » tant que personne n'a rejoint. */
    fun phaseDe(p: PartieBataille) = if (p.invite != null) p.phase else Phase.ATTENTE

    /** Un appareil se présente : la partie avec cet invité, ou null s'il n'y a pas sa place. */
    fun accueillir(p: PartieBataille, jeton: String, prenom: String?): PartieBataille? {
        val nom = Partie.nettoyerPrenom(prenom)
        if (nom.isEmpty()) return null
        if (p.invite != null && p.invite.jeton != jeton) return null
        return p.copy(invite = Joueur(nom, jeton))
    }

    /** Un joueur s'engage sur sa flotte ; le second engagement lance le combat. */
    fun engager(p: PartieBataille, role: Role, empreinte: String?, aleatoire: () -> Double = { kotlin.random.Random.nextDouble() }): PartieBataille? {
        if (phaseDe(p) != Phase.PLACEMENT || !Bataille.empreinteValide(empreinte) || p.empreintes.containsKey(role)) return null
        val empreintes = p.empreintes + (role to empreinte!!)
        return if (empreintes.size == 2) {
            p.copy(empreintes = empreintes, phase = Phase.COMBAT, premier = if (aleatoire() < 0.5) Role.HOTE else Role.INVITE)
        } else {
            p.copy(empreintes = empreintes)
        }
    }

    fun tirEnAttente(tirs: List<Coup>) = tirs.firstOrNull { it.resultat == null }

    /** À qui de tirer (null hors combat ou si un tir attend sa réponse). */
    fun aQui(phase: Phase, tirs: List<Coup>, premier: Role?, regles: Regles): Role? {
        if (phase != Phase.COMBAT || tirEnAttente(tirs) != null) return null
        val dernier = tirs.lastOrNull() ?: return premier
        if (regles.rejouer && dernier.resultat != Resultat.EAU) return dernier.par
        return dernier.par.adversaire
    }

    fun aQui(p: PartieBataille) = aQui(p.phase, p.tirs, p.premier, p.regles)
    fun aQui(v: VueTable) = aQui(v.phase, v.tirs, v.premier, v.regles)

    fun tirsDe(tirs: List<Coup>, role: Role) = tirs.filter { it.par == role }

    /** Tir de [role] sur la case [c] ; [i] doit être le numéro du tir (renvois ignorés). */
    fun tirer(p: PartieBataille, role: Role, c: Int, i: Int = p.tirs.size): PartieBataille? {
        if (i != p.tirs.size || aQui(p) != role || !Bataille.caseValide(c)) return null
        if (tirsDe(p.tirs, role).any { it.case == c }) return null
        return p.copy(tirs = p.tirs + Coup(role, c))
    }

    /** Réponse de [role] (la cible) au tir numéro [i]. */
    fun repondre(p: PartieBataille, role: Role, i: Int, resultat: Resultat?, navire: String?): PartieBataille? {
        val t = p.tirs.getOrNull(i) ?: return null
        if (p.phase != Phase.COMBAT || t.resultat != null || t.par != role.adversaire || resultat == null) return null
        if (if (resultat == Resultat.EAU) navire != null else navire !in NAVIRES) return null
        val tirs = p.tirs.toMutableList().also { it[i] = t.copy(resultat = resultat, navire = if (resultat == Resultat.EAU) null else navire) }
        var suite = p.copy(tirs = tirs)
        val siens = tirsDe(tirs, t.par)
        val touches = siens.count { it.resultat != Resultat.EAU }
        if (Bataille.flotteCoulee(siens.map { it.tir })) {
            suite = terminer(suite, t.par, false)
        } else if (siens.size >= TAILLE * TAILLE || touches > CASES_FLOTTE) {
            // Réponses impossibles : la manche s'arrête, la vérification dira qui a menti.
            suite = terminer(suite, t.par, true)
        }
        return suite
    }

    private fun terminer(p: PartieBataille, gagnant: Role, anomalie: Boolean) =
        p.copy(phase = Phase.FIN, gagnant = gagnant, anomalie = anomalie, scores = p.scores + (gagnant to (p.scores[gagnant] ?: 0) + 1))

    /** Réponse de l'organisateur à un tir de l'invité, calculée avec sa propre flotte. */
    fun repondreAvecFlotte(p: PartieBataille, role: Role, i: Int, flotte: List<Navire>): PartieBataille? {
        val t = p.tirs.getOrNull(i) ?: return null
        val deja = p.tirs.take(i).filter { it.par == t.par }.map { it.case }
        val r = Bataille.resultatTir(flotte, t.case, deja)
        return repondre(p, role, i, r.resultat, r.navire)
    }

    /** Fin de manche : un joueur dévoile sa flotte (vérifiée ensuite par l'autre). */
    fun devoiler(p: PartieBataille, role: Role, flotte: List<Navire>?, sel: String?): PartieBataille? {
        if (p.phase != Phase.FIN || p.devoile.containsKey(role) || flotte == null || !Bataille.selValide(sel)) return null
        return p.copy(devoile = p.devoile + (role to Devoilement(flotte, sel!!)))
    }

    /** Nouvelle manche entre les mêmes joueurs. */
    fun revanche(p: PartieBataille): PartieBataille? {
        if (p.phase != Phase.FIN) return null
        return p.copy(
            manche = p.manche + 1, phase = Phase.PLACEMENT, empreintes = emptyMap(), premier = null, tirs = emptyList(),
            gagnant = null, anomalie = false, devoile = emptyMap(), verif = emptyMap(),
        )
    }

    /** Vue des joueurs (celle de l'organisateur sur son appareil). */
    fun vue(p: PartieBataille) = VueTable(
        regles = p.regles, prenomHote = p.hote.prenom, prenomInvite = p.invite?.prenom, manche = p.manche, scores = p.scores,
        phase = phaseDe(p), empreintes = p.empreintes, premier = p.premier, tirs = p.tirs, gagnant = p.gagnant,
        anomalie = p.anomalie, devoileHote = if (p.phase == Phase.FIN) p.devoile[Role.HOTE] else null,
        devoileInvite = p.devoile.containsKey(Role.INVITE), verifInvite = p.verif[Role.INVITE],
    )

    // --- Format JSON du site -------------------------------------------------------------------------

    fun flotteJson(flotte: List<Navire>) = buildJsonArray {
        flotte.forEach { n -> add(buildJsonObject { put("id", n.id); put("case", n.case); put("sens", n.sens.code) }) }
    }

    private fun regleJson(r: Regles) = buildJsonObject { put("ecart", r.ecart); put("rejouer", r.rejouer) }

    private fun coupJson(t: Coup) = buildJsonObject {
        put("par", t.par.code)
        put("case", t.case)
        put("resultat", t.resultat?.code?.let(::JsonPrimitive) ?: JsonNull)
        put("navire", t.navire?.let(::JsonPrimitive) ?: JsonNull)
    }

    private fun controleJson(c: Controle?): JsonElement = c?.let {
        buildJsonObject {
            put("ok", it.ok)
            it.raison?.let { r -> put("raison", r) }
        }
    } ?: JsonNull

    /** État envoyé à l'invité (etatPublic du site) : rien de secret. */
    fun etatPublic(p: PartieBataille): JsonObject {
        val v = vue(p)
        return buildJsonObject {
            put("jeu", "bataille")
            put("regles", regleJson(p.regles))
            put("joueurs", buildJsonObject {
                put("hote", buildJsonObject { put("prenom", p.hote.prenom) })
                put("invite", p.invite?.let { buildJsonObject { put("prenom", it.prenom) } } ?: JsonNull)
            })
            put("manche", p.manche)
            put("scores", buildJsonObject { put("hote", p.scores[Role.HOTE] ?: 0); put("invite", p.scores[Role.INVITE] ?: 0) })
            put("phase", v.phase.code)
            put("empreintes", buildJsonObject {
                Role.entries.forEach { r -> put(r.code, p.empreintes[r]?.let(::JsonPrimitive) ?: JsonNull) }
            })
            put("premier", p.premier?.code?.let(::JsonPrimitive) ?: JsonNull)
            put("tirs", JsonArray(p.tirs.map(::coupJson)))
            put("gagnant", p.gagnant?.code?.let(::JsonPrimitive) ?: JsonNull)
            put("anomalie", p.anomalie)
            put("devoile", buildJsonObject {
                put("hote", v.devoileHote?.let { d -> buildJsonObject { put("flotte", flotteJson(d.flotte)); put("sel", d.sel) } } ?: JsonNull)
                put("invite", v.devoileInvite)
            })
            put("verif", buildJsonObject { put("invite", controleJson(p.verif[Role.INVITE])) })
        }
    }

    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonElement?.texte() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** Entier JSON (comme Number.isInteger), ou null. */
    fun entier(e: JsonElement?): Int? {
        val p = e as? JsonPrimitive ?: return null
        if (p.isString) return null
        val d = p.doubleOrNull ?: return null
        return if (d == kotlin.math.floor(d) && kotlin.math.abs(d) < 1e9) d.toInt() else null
    }

    /** Nombre JSON quelconque converti comme `Number(x)` pour un entier, ou null. */
    fun nombre(e: JsonElement?): Int? {
        val p = e as? JsonPrimitive ?: return null
        val d = if (p.isString) p.content.trim().toDoubleOrNull() else p.doubleOrNull
        return d?.takeIf { it == kotlin.math.floor(it) && kotlin.math.abs(it) < 1e9 }?.toInt()
    }

    private fun Int?.borne(min: Int, max: Int) = this?.takeIf { it in min..max }

    /** Flotte reçue en JSON ([{ id, case, sens }]) ; null si elle n'est pas complète et valide. */
    fun lireFlotteJson(e: JsonElement?, regles: Regles): List<Navire>? {
        val brut = e as? JsonArray ?: return null
        if (brut.size != FLOTTE.size) return null
        val navires = brut.map { n ->
            val o = n.obj() ?: return null
            val id = o["id"].texte() ?: return null
            val case = nombre(o["case"]) ?: return null
            val sens = when (o["sens"].texte()) {
                "h" -> Sens.HORIZONTAL
                "v" -> Sens.VERTICAL
                else -> return null
            }
            Navire(id, case, sens)
        }
        return Bataille.lireFlotte(navires, regles)
    }

    fun lireRegles(e: JsonElement?) = Regles(
        ecart = (e.obj()?.get("ecart") as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
        rejouer = (e.obj()?.get("rejouer") as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
    )

    /** État reçu de l'organisateur, vérifié et nettoyé (lireEtat du site) ; null s'il n'est pas lisible. */
    fun lireEtat(brut: JsonElement?): VueTable? {
        val o = brut.obj() ?: return null
        if (o["jeu"].texte() != "bataille") return null
        val phase = Phase.de(o["phase"].texte()) ?: return null
        val manche = entier(o["manche"]).borne(1, 9999) ?: return null
        val brutsTirs = o["tirs"] as? JsonArray ?: return null
        if (brutsTirs.size > 2 * TAILLE * TAILLE) return null
        val tirs = brutsTirs.map { t ->
            val to = t.obj() ?: return null
            val par = Role.de(to["par"].texte()) ?: return null
            val case = entier(to["case"])?.takeIf(Bataille::caseValide) ?: return null
            val resultat = Resultat.entries.firstOrNull { it.code == to["resultat"].texte() }
            val navire = to["navire"].texte()?.takeIf { resultat != null && resultat != Resultat.EAU && it in NAVIRES }
            Coup(par, case, resultat, navire)
        }
        val regles = lireRegles(o["regles"])
        fun prenom(j: JsonElement?) = j.obj()?.let { Partie.nettoyerPrenom(it["prenom"].texte()).ifEmpty { "?" } }
        val joueurs = o["joueurs"].obj()
        val empreintes = Role.entries.mapNotNull { r -> o["empreintes"].obj()?.get(r.code).texte()?.takeIf(Bataille::empreinteValide)?.let { r to it } }.toMap()
        val scores = Role.entries.associateWith { r -> entier(o["scores"].obj()?.get(r.code)).borne(0, 9999) ?: 0 }
        val dh = o["devoile"].obj()?.get("hote").obj()
        val devoileHote = dh?.let { d ->
            val flotte = d["flotte"] as? JsonArray
            val sel = d["sel"].texte()
            if (flotte == null || flotte.size != FLOTTE.size || !Bataille.selValide(sel)) {
                null
            } else {
                // Gardée telle quelle : la vérification dira si elle est valide.
                val navires = flotte.mapNotNull { n ->
                    val no = n.obj() ?: return@mapNotNull null
                    val sens = when (no["sens"].texte()) { "h" -> Sens.HORIZONTAL; "v" -> Sens.VERTICAL; else -> null }
                    val id = no["id"].texte()
                    val case = nombre(no["case"])
                    if (id == null || sens == null || case == null) null else Navire(id, case, sens)
                }
                Devoilement(navires, sel!!)
            }
        }
        val vi = o["verif"].obj()?.get("invite").obj()
        return VueTable(
            regles = regles,
            prenomHote = prenom(joueurs?.get("hote")) ?: "?",
            prenomInvite = joueurs?.get("invite")?.takeIf { it !is JsonNull }?.let { prenom(it) },
            manche = manche,
            scores = scores,
            phase = phase,
            empreintes = empreintes,
            premier = Role.de(o["premier"].texte()),
            tirs = tirs,
            gagnant = Role.de(o["gagnant"].texte()),
            anomalie = (o["anomalie"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
            devoileHote = devoileHote,
            devoileInvite = (o["devoile"].obj()?.get("invite") as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
            verifInvite = vi?.let {
                Controle(
                    ok = (it["ok"] as? JsonPrimitive)?.takeIf { p -> !p.isString }?.booleanOrNull == true,
                    raison = it["raison"].texte()?.take(200),
                )
            },
        )
    }

    /**
     * Messages que l'invité doit (r)envoyer à l'organisateur d'après l'état reçu et son camp
     * (messagesInvite du site) : tout est idempotent, on peut renvoyer après une coupure.
     */
    fun messagesInvite(v: VueTable, camp: Camp): List<Pair<String, JsonObject>> {
        val msgs = mutableListOf<Pair<String, JsonObject>>()
        if (camp.manche != v.manche || camp.empreinte == null || camp.flotte == null) return msgs
        if (v.phase == Phase.PLACEMENT && !v.empreintes.containsKey(Role.INVITE)) {
            msgs += "pret" to buildJsonObject { put("empreinte", camp.empreinte) }
        }
        val i = v.tirs.indexOfFirst { it.resultat == null }
        if (v.phase == Phase.COMBAT && i >= 0 && v.tirs[i].par == Role.HOTE) {
            val t = v.tirs[i]
            val deja = v.tirs.take(i).filter { it.par == Role.HOTE }.map { it.case }
            val r = Bataille.resultatTir(camp.flotte, t.case, deja)
            msgs += "reponse" to buildJsonObject {
                put("i", i)
                put("resultat", r.resultat.code)
                put("navire", r.navire?.let(::JsonPrimitive) ?: JsonNull)
            }
        }
        if (v.phase == Phase.COMBAT && camp.tir != null && camp.tir.i == v.tirs.size && aQui(v) == Role.INVITE) {
            msgs += "tir" to buildJsonObject { put("i", camp.tir.i); put("case", camp.tir.case) }
        }
        if (v.phase == Phase.FIN && !v.devoileInvite) {
            msgs += "devoile" to buildJsonObject { put("flotte", flotteJson(camp.flotte)); put("sel", camp.sel ?: "") }
        }
        return msgs
    }

    /** Vérifie la flotte dévoilée par l'adversaire de [role] en fin de manche. */
    fun verifier(d: Devoilement, empreinte: String?, tirsRecus: List<Coup>, regles: Regles): Controle {
        if (empreinte == null) return Controle(false, "Empreinte de la flotte inconnue.")
        return when (val r = Bataille.verifierFlotte(d.flotte, d.sel, empreinte, tirsRecus.map { it.tir }, regles)) {
            Verification.Ok -> Controle(true)
            is Verification.Echec -> Controle(false, r.raison)
        }
    }
}
