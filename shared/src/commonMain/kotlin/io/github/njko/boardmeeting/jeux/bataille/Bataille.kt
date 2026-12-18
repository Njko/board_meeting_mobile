package io.github.njko.boardmeeting.jeux.bataille

import io.github.njko.boardmeeting.partie.Sha256
import io.github.njko.boardmeeting.partie.enHexa
import io.github.njko.boardmeeting.partie.octetsAleatoires
import kotlin.random.Random
import kotlinx.serialization.Serializable

/*
 * Touché-coulé (bataille navale) : grille, flotte, tirs et vérification de fin de manche.
 * Portage de `js/bataille.js` du projet web board_meeting, mêmes règles et même empreinte.
 *
 * Une case est un numéro de 0 à 99 : ligne × 10 + colonne. Elle se lit « A1 » (colonne A, ligne 1)
 * jusqu'à « J10 ». Un navire placé est sa case de départ (en haut ou à gauche) et son sens.
 */

@Serializable
enum class Sens(val code: String, val libelle: String) {
    HORIZONTAL("h", "horizontal"),
    VERTICAL("v", "vertical");

    fun inverse(): Sens = if (this == HORIZONTAL) VERTICAL else HORIZONTAL
}

data class ModeleNavire(val id: String, val nom: String, val taille: Int)

@Serializable
data class Navire(val id: String, val case: Int, val sens: Sens)

/**
 * Règles choisies par l'organisateur :
 * - [ecart] : les navires ne peuvent pas se toucher, même en diagonale ;
 * - [rejouer] : un tir qui touche ou coule donne droit à un nouveau tir.
 */
@Serializable
data class Regles(val ecart: Boolean = false, val rejouer: Boolean = false)

@Serializable
enum class Resultat(val code: String, val libelle: String) {
    EAU("eau", "à l'eau"),
    TOUCHE("touche", "touché"),
    COULE("coule", "coulé"),
}

/** Réponse à un tir : le résultat et l'identifiant du navire touché (null à l'eau). */
data class ReponseTir(val resultat: Resultat, val navire: String?)

/** Un tir d'un camp ; [resultat] est null tant que l'adversaire n'a pas répondu. */
data class Tir(val case: Int, val resultat: Resultat?, val navire: String? = null)

/** Pourquoi un navire ne peut pas être posé là. */
enum class Obstacle(val raison: String) {
    INCONNU("navire inconnu"),
    DEHORS("le navire sortirait de la grille"),
    CHEVAUCHE("il chevaucherait un autre navire"),
    TOUCHE("les navires ne doivent pas se toucher dans cette partie"),
}

sealed interface Verification {
    data object Ok : Verification
    data class Echec(val raison: String) : Verification
}

object Bataille {
    const val TAILLE = 10
    const val LETTRES = "ABCDEFGHIJ"

    val FLOTTE = listOf(
        ModeleNavire("porte-avions", "Porte-avions", 5),
        ModeleNavire("croiseur", "Croiseur", 4),
        ModeleNavire("contre-torpilleur", "Contre-torpilleur", 3),
        ModeleNavire("sous-marin", "Sous-marin", 3),
        ModeleNavire("torpilleur", "Torpilleur", 2),
    )
    val NAVIRES: Map<String, ModeleNavire> = FLOTTE.associateBy { it.id }

    /** Nombre de cases occupées par toute la flotte (17). */
    val CASES_FLOTTE = FLOTTE.sumOf { it.taille }

    private val SEL = Regex("^[0-9a-f]{32}$")
    private val EMPREINTE = Regex("^[0-9a-f]{64}$")

    fun caseValide(c: Int) = c in 0 until TAILLE * TAILLE
    fun ligneDe(c: Int) = c / TAILLE
    fun colonneDe(c: Int) = c % TAILLE

    /** « A1 » … « J10 ». */
    fun nomCase(c: Int) = "${LETTRES[colonneDe(c)]}${ligneDe(c) + 1}"

    /** Cases occupées par un navire placé, ou null s'il sort de la grille. */
    fun casesNavire(navire: Navire): List<Int>? {
        val modele = NAVIRES[navire.id] ?: return null
        if (!caseValide(navire.case)) return null
        val l = ligneDe(navire.case)
        val col = colonneDe(navire.case)
        val dehors = if (navire.sens == Sens.HORIZONTAL) col + modele.taille > TAILLE else l + modele.taille > TAILLE
        if (dehors) return null
        return List(modele.taille) { i -> if (navire.sens == Sens.HORIZONTAL) navire.case + i else navire.case + i * TAILLE }
    }

    /** Cases voisines (8 directions) d'une case. */
    private fun voisines(c: Int): List<Int> {
        val l = ligneDe(c)
        val col = colonneDe(c)
        return buildList {
            for (dl in -1..1) for (dc in -1..1) {
                val nl = l + dl
                val nc = col + dc
                if ((dl != 0 || dc != 0) && nl in 0 until TAILLE && nc in 0 until TAILLE) add(nl * TAILLE + nc)
            }
        }
    }

    /**
     * Peut-on ajouter ce navire à une flotte (incomplète) ? Renvoie null si oui, sinon l'obstacle.
     * Le navire de même id déjà placé est ignoré (il sera remplacé).
     */
    fun obstacle(flotte: List<Navire>, navire: Navire, regles: Regles = Regles()): Obstacle? {
        if (navire.id !in NAVIRES) return Obstacle.INCONNU
        val cases = casesNavire(navire) ?: return Obstacle.DEHORS
        val prises = flotte.filter { it.id != navire.id }.flatMap { casesNavire(it) ?: emptyList() }.toSet()
        if (cases.any { it in prises }) return Obstacle.CHEVAUCHE
        if (regles.ecart && cases.any { c -> voisines(c).any { it in prises } }) return Obstacle.TOUCHE
        return null
    }

    /** Flotte nettoyée et rangée dans l'ordre de [FLOTTE] ; null si elle n'est pas complète et valide. */
    fun lireFlotte(brute: List<Navire>, regles: Regles = Regles()): List<Navire>? {
        if (brute.size != FLOTTE.size) return null
        val flotte = mutableListOf<Navire>()
        for (navire in brute) {
            if (flotte.any { it.id == navire.id } || obstacle(flotte, navire, regles) != null) return null
            flotte += navire
        }
        // Même ordre que FLOTTE : deux flottes identiques donnent le même engagement.
        return FLOTTE.map { m -> flotte.first { it.id == m.id } }
    }

    /** Flotte complète tirée au hasard. */
    fun flotteAleatoire(regles: Regles = Regles(), aleatoire: Random = Random.Default): List<Navire> {
        repeat(200) {
            val flotte = mutableListOf<Navire>()
            for (m in FLOTTE) {
                var place: Navire? = null
                var essai = 0
                while (place == null && essai++ < 200) {
                    val n = Navire(m.id, aleatoire.nextInt(TAILLE * TAILLE), if (aleatoire.nextBoolean()) Sens.HORIZONTAL else Sens.VERTICAL)
                    if (obstacle(flotte, n, regles) == null) place = n
                }
                if (place == null) break
                flotte += place
            }
            if (flotte.size == FLOTTE.size) return flotte
        }
        error("placement impossible")
    }

    /** Navire de la flotte qui occupe la case, ou null. */
    fun navireEn(flotte: List<Navire>, c: Int): Navire? = flotte.firstOrNull { c in (casesNavire(it) ?: emptyList()) }

    /** Résultat d'un tir sur la case [c], sachant les cases déjà visées. */
    fun resultatTir(flotte: List<Navire>, c: Int, dejaVisees: Collection<Int> = emptyList()): ReponseTir {
        val navire = navireEn(flotte, c) ?: return ReponseTir(Resultat.EAU, null)
        val visees = dejaVisees.toSet() + c
        val coule = casesNavire(navire)!!.all { it in visees }
        return ReponseTir(if (coule) Resultat.COULE else Resultat.TOUCHE, navire.id)
    }

    /** Le camp qui a tiré ces coups a-t-il coulé toute la flotte adverse ? */
    fun flotteCoulee(tirs: List<Tir>): Boolean =
        tirs.filter { it.resultat == Resultat.COULE }.mapNotNull { it.navire }.toSet().size == FLOTTE.size

    // --- Engagement : chaque joueur garde sa flotte secrète, mais s'engage sur elle ----------------
    // Avant le premier tir, chacun envoie l'empreinte SHA-256 de sa flotte et d'un sel aléatoire. À la
    // fin de la manche, chacun dévoile flotte et sel : l'adversaire vérifie l'empreinte et chaque
    // réponse donnée pendant la partie.

    fun nouveauSel(aleatoire: (Int) -> ByteArray = ::octetsAleatoires): String = aleatoire(16).enHexa()
    fun selValide(sel: String?) = sel != null && SEL.matches(sel)
    fun empreinteValide(empreinte: String?) = empreinte != null && EMPREINTE.matches(empreinte)

    /**
     * Texte haché : exactement `JSON.stringify({ flotte: [[id, case, sens], …], sel })` du site web,
     * pour que les empreintes soient les mêmes sur toutes les plateformes.
     */
    fun texteEngagement(flotte: List<Navire>, sel: String): String =
        flotte.joinToString(",", prefix = "{\"flotte\":[", postfix = "],\"sel\":\"$sel\"}") {
            "[\"${it.id}\",${it.case},\"${it.sens.code}\"]"
        }

    /** Empreinte (hexadécimal) de la flotte et du sel. */
    fun engagement(flotte: List<Navire>, sel: String): String = Sha256.hexa(texteEngagement(flotte, sel))

    /** Vérifie une flotte dévoilée : empreinte, validité, et réponses données aux tirs adverses. */
    fun verifierFlotte(
        flotte: List<Navire>,
        sel: String,
        empreinte: String,
        tirsRecus: List<Tir>,
        regles: Regles = Regles(),
    ): Verification {
        val lue = lireFlotte(flotte, regles)
        if (lue == null || !selValide(sel)) return Verification.Echec("Flotte dévoilée invalide.")
        if (engagement(lue, sel) != empreinte) return Verification.Echec("La flotte dévoilée n'est pas celle du début de la manche.")
        val visees = mutableListOf<Int>()
        for (t in tirsRecus) {
            val resultat = t.resultat ?: continue
            val attendu = resultatTir(lue, t.case, visees)
            visees += t.case
            if (attendu.resultat != resultat || attendu.navire != t.navire) {
                return Verification.Echec(
                    "Réponse fausse en ${nomCase(t.case)} : « ${resultat.libelle} » au lieu de « ${attendu.resultat.libelle} ».",
                )
            }
        }
        return Verification.Ok
    }
}
