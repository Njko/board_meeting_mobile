package io.github.njko.boardmeeting.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.Camp
import io.github.njko.boardmeeting.jeux.bataille.Controle
import io.github.njko.boardmeeting.jeux.bataille.Coup
import io.github.njko.boardmeeting.jeux.bataille.EtatSession
import io.github.njko.boardmeeting.jeux.bataille.Liaison
import io.github.njko.boardmeeting.jeux.bataille.Navire
import io.github.njko.boardmeeting.jeux.bataille.Phase
import io.github.njko.boardmeeting.jeux.bataille.Placement
import io.github.njko.boardmeeting.jeux.bataille.Regles
import io.github.njko.boardmeeting.jeux.bataille.Resultat
import io.github.njko.boardmeeting.jeux.bataille.Role
import io.github.njko.boardmeeting.jeux.bataille.VueTable
import io.github.njko.boardmeeting.ui.bataille.BoutonSon
import io.github.njko.boardmeeting.ui.bataille.CombatEcran
import io.github.njko.boardmeeting.ui.bataille.EtatCombat
import io.github.njko.boardmeeting.ui.bataille.PanneauPlacement
import io.github.njko.boardmeeting.ui.bataille.PlacementEcran
import io.github.njko.boardmeeting.ui.bataille.VueCombat
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Captures des écrans de jeu à plusieurs tailles (téléphone, petit téléphone, paysage) : vérifie qu'ils se
 * composent sans erreur et les enregistre dans shared/build/captures pour les regarder.
 */
class CapturesTest {
    private val dossier = File("build/captures").apply { mkdirs() }

    private data class Format(val nom: String, val largeur: Int, val hauteur: Int)

    // Zone d'affichage en dp, barres système déduites (téléphone moyen 412 × 915, petit 360 × 640).
    private val formats = listOf(
        Format("telephone", 412, 868),
        Format("petit", 360, 600),
        Format("paysage", 868, 380),
    )

    private fun capturer(nom: String, format: Format, contenu: @Composable () -> Unit) {
        val densite = 2f
        ImageComposeScene((format.largeur * densite).toInt(), (format.hauteur * densite).toInt(), Density(densite)) {
            BoardMeetingTheme { contenu() }
        }.use { scene ->
            scene.render(0)
            scene.render(400_000_000)
            val image = scene.render(2_000_000_000)
            val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            File(dossier, "$nom-${format.nom}.png").writeBytes(png)
        }
    }

    private val maFlotte: List<Navire> = Placement().auHasard(Random(3)).placement.flotte()!!
    private val flotteAdv: List<Navire> = Placement().auHasard(Random(8)).placement.flotte()!!

    private fun coup(par: Role, case: Int, cible: List<Navire>, deja: List<Coup>): Coup {
        val navire = Bataille.navireEn(cible, case)
        val touchees = (deja.filter { it.par == par }.map { it.case } + case).toSet()
        val coule = navire != null && Bataille.casesNavire(navire)!!.all { it in touchees }
        val res = when {
            navire == null -> Resultat.EAU
            coule -> Resultat.COULE
            else -> Resultat.TOUCHE
        }
        return Coup(par, case, res, if (coule) navire!!.id else null)
    }

    /** Une partie en cours : quelques tirs de chaque côté, dont un navire adverse coulé. */
    private fun tirs(): List<Coup> {
        val l = mutableListOf<Coup>()
        val adv = flotteAdv.first { it.id == "torpilleur" }
        val casesTorpilleur = Bataille.casesNavire(adv)!!
        val mesCases = (listOf(0, 22, 55) + casesTorpilleur + listOf(77, 13)).distinct()
        val sesCases = (listOf(44, 45, 11, 98, 60) + Bataille.casesNavire(maFlotte.first { it.id == "croiseur" })!!.take(2) + 33).distinct()
        for (i in 0 until maxOf(mesCases.size, sesCases.size)) {
            mesCases.getOrNull(i)?.let { l += coup(Role.HOTE, it, flotteAdv, l) }
            sesCases.getOrNull(i)?.let { l += coup(Role.INVITE, it, maFlotte, l) }
        }
        return l
    }

    private fun etat(phase: Phase, tirs: List<Coup>, gagnant: Role? = null) = EtatSession(
        role = Role.HOTE,
        code = "K7XQ2M",
        vue = VueTable(
            regles = Regles(),
            prenomHote = "Nicolas",
            prenomInvite = "Camille",
            manche = 1,
            scores = mapOf(Role.HOTE to (if (gagnant == Role.HOTE) 1 else 0), Role.INVITE to 0),
            phase = phase,
            empreintes = mapOf(Role.HOTE to "a".repeat(64), Role.INVITE to "b".repeat(64)),
            premier = Role.HOTE,
            tirs = tirs,
            gagnant = gagnant,
            anomalie = false,
            devoileHote = null,
            devoileInvite = gagnant != null,
            verifInvite = null,
        ),
        camp = Camp(1, flotte = maFlotte, verifAdv = if (gagnant != null) Controle(true) else null),
        placement = Placement(),
        liaison = Liaison.RELIE,
        flotteInvite = if (gagnant != null) flotteAdv else null,
    )

    @Test
    fun ecransDeJeu() {
        val enCours = tirs()
        // À vous : le dernier tir est celui de l'adversaire.
        val aVous = enCours.dropLastWhile { it.par == Role.HOTE }
        for (f in formats) {
            for (v in VueCombat.entries) {
                capturer("combat-${v.name.lowercase()}", f) {
                    EcranJeu("Manche 1", retour = {}, actions = { BoutonSon() }) {
                        CombatEcran(EtatCombat(etat(Phase.COMBAT, aVous), "Camille", 47), v, viser = {}, tirer = {}, revanche = {})
                    }
                }
            }
            capturer("attente", f) {
                EcranJeu("Manche 1", retour = {}) {
                    CombatEcran(EtatCombat(etat(Phase.COMBAT, aVous + Coup(Role.HOTE, 99, Resultat.EAU)), "Camille", 99), VueCombat.BASCULE, viser = {}, tirer = {}, revanche = {})
                }
            }
            capturer("fin", f) {
                EcranJeu("Manche 1", retour = {}) {
                    CombatEcran(EtatCombat(etat(Phase.FIN, enCours, gagnant = Role.HOTE), "Camille", 47), VueCombat.VIGNETTE, viser = {}, tirer = {}, revanche = {})
                }
            }
            capturer("placement", f) { PlacementEcran(retour = {}) }
            capturer("placement-partiel", f) {
                val p = Placement().auHasard(Random(3)).placement.let { it.copy(brouillon = it.brouillon.take(3)) }
                EcranJeu("Manche 1", retour = {}) { PanneauPlacement(p, {}, androidx.compose.ui.Modifier.padding(horizontal = 16.dp)) }
            }
        }
        assertTrue(dossier.listFiles()!!.isNotEmpty())
    }
}
