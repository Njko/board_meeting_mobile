package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.EtatSession
import io.github.njko.boardmeeting.jeux.bataille.Liaison
import io.github.njko.boardmeeting.jeux.bataille.Manivelle
import io.github.njko.boardmeeting.jeux.bataille.Phase
import io.github.njko.boardmeeting.jeux.bataille.Resultat
import io.github.njko.boardmeeting.jeux.bataille.SessionBataille
import io.github.njko.boardmeeting.jeux.bataille.Table
import io.github.njko.boardmeeting.partie.stockageLocal
import io.github.njko.boardmeeting.son.Bruitage
import io.github.njko.boardmeeting.son.Son
import io.github.njko.boardmeeting.ui.Couleurs
import io.github.njko.boardmeeting.ui.EcranJeu
import kotlinx.coroutines.delay
import io.github.njko.boardmeeting.jeux.bataille.Role as RoleJoueur

/*
 * Écran de jeu du touché-coulé (placement, combat, fin de manche) : rien ne défile, tout tient à l'écran,
 * en portrait comme en paysage. En bas, le poste de tir à manivelles ; au-dessus, les plateaux, présentés
 * selon la vue choisie dans la barre du haut (voir [VueCombat]).
 */

/** Trois façons de lire la partie sans faire défiler l'écran. */
enum class VueCombat(val libelle: String, val detail: String) {
    VIGNETTE("Radar et vignette", "Le radar en grand, votre flotte en vignette : touchez la vignette pour échanger."),
    BASCULE("Radar ou flotte", "Un plateau à la fois, qui suit le tour : votre flotte quand l'adversaire tire."),
    DOUBLE("Les deux plateaux", "Le radar et votre flotte côte à côte, en plus petit."),
    ;

    companion object {
        private const val CLE = "vue-combat"

        /** Vue choisie sur cet appareil (radar et vignette par défaut). */
        var choisie: VueCombat
            get() = stockageLocal()?.lire(CLE)?.let { c -> entries.firstOrNull { it.name == c } } ?: VIGNETTE
            set(v) {
                stockageLocal()?.ecrire(CLE, v.name)
            }
    }
}

/** Ce que l'écran de combat doit savoir, calculé à chaque état. */
class EtatCombat(val e: EtatSession, val nomAdv: String, val visee: Int) {
    val vue = e.vue!!
    val role = e.role
    val mesTirs = Table.tirsDe(vue.tirs, role)
    val recus = Table.tirsDe(vue.tirs, role.adversaire)
    val dernier = vue.tirs.lastOrNull { it.resultat != null }
    val fin = vue.phase == Phase.FIN
    val aMoi = vue.phase == Phase.COMBAT && Table.aQui(vue) == role && e.camp.tir == null
    val tirEnvoye = e.camp.tir != null || Table.tirEnAttente(vue.tirs)?.par == role
    val flotteAdv = if (fin) (if (role == RoleJoueur.INVITE) vue.devoileHote?.flotte else e.flotteInvite) else null
    fun dejaVisee(c: Int) = e.camp.tir?.case == c || mesTirs.any { it.case == c }
    val libre = !dejaVisee(visee)

    val texteTour = when {
        fin -> if (vue.gagnant == role) "Victoire !" else "Défaite"
        aMoi -> "À vous de tirer"
        tirEnvoye -> "Tir envoyé…"
        Table.tirEnAttente(vue.tirs) != null -> "$nomAdv a tiré…"
        else -> "$nomAdv vise…"
    }
    val texteDernier = dernier?.let {
        val qui = if (it.par == role) "Vous tirez" else "$nomAdv tire"
        val res = it.resultat!!.libelle + if (it.resultat == Resultat.COULE) " (${Bataille.NAVIRES[it.navire]?.nom?.lowercase() ?: ""})" else ""
        "$qui en ${Bataille.nomCase(it.case)} : $res${if (it.resultat == Resultat.EAU) "." else " !"}"
    } ?: "Premier tir : ${vue.premier?.let { if (it == role) "vous" else nomAdv } ?: "?"}."
}

/** Écran de jeu d'une partie en ligne : le placement, le combat et la fin de manche. */
@Composable
fun TableJeu(session: SessionBataille, e: EtatSession, retour: () -> Unit) {
    val vue = e.vue!!
    val nomAdv = vue.prenom(e.role.adversaire) ?: "Adversaire"
    var vueCombat by remember { mutableStateOf(VueCombat.choisie) }
    val enCombat = vue.phase == Phase.COMBAT || vue.phase == Phase.FIN
    EcranJeu(
        titre = "Manche ${vue.manche}",
        retour = retour,
        actions = {
            PastilleLiaison(e.liaison, nomAdv)
            BoutonSon()
            if (enCombat) ChoixVue(vueCombat) { vueCombat = it; VueCombat.choisie = it }
        },
    ) {
        when {
            vue.phase == Phase.PLACEMENT && e.camp.flotte == null -> PlacementEnLigne(session, e)
            vue.phase == Phase.PLACEMENT -> FlotteEnAttente(e, nomAdv)
            else -> {
                var visee by remember(e.code) { mutableStateOf(Manivelle.VISEE_DEPART) }
                CombatEcran(EtatCombat(e, nomAdv, visee), vueCombat, viser = { visee = it }, tirer = { session.tirer(it) }, revanche = session::revanche)
            }
        }
    }
}

@Composable
private fun PastilleLiaison(liaison: Liaison, nomAdv: String) {
    val (couleur, texte) = when (liaison) {
        Liaison.RELIE -> Couleurs.succes to "$nomAdv en ligne"
        else -> Couleurs.orTexte to "$nomAdv hors ligne : reconnexion…"
    }
    Box(
        Modifier.size(36.dp).semantics { contentDescription = texte; liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(12.dp).background(couleur, RoundedCornerShape(6.dp)))
    }
}

/** Couper ou remettre les bruitages (choix gardé sur l'appareil). */
@Composable
fun BoutonSon() {
    var coupe by remember { mutableStateOf(Son.coupe) }
    TextButton(
        onClick = { coupe = !coupe; Son.coupe = coupe },
        modifier = Modifier.semantics { contentDescription = if (coupe) "Son coupé : activer le son" else "Son activé : couper le son" },
    ) { Text(if (coupe) "🔇" else "🔊", fontSize = 18.sp) }
}

@Composable
private fun ChoixVue(actuelle: VueCombat, choisir: (VueCombat) -> Unit) {
    var ouvert by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { ouvert = true }, modifier = Modifier.semantics { contentDescription = "Vue : ${actuelle.libelle}. Changer de vue" }) {
            Text("Vue ▾", fontWeight = FontWeight.Bold)
        }
        DropdownMenu(expanded = ouvert, onDismissRequest = { ouvert = false }) {
            VueCombat.entries.forEach { v ->
                DropdownMenuItem(
                    leadingIcon = { RadioButton(selected = v == actuelle, onClick = null) },
                    text = {
                        Column(Modifier.width(230.dp)) {
                            Text(v.libelle, fontWeight = FontWeight.Bold)
                            Text(v.detail, fontSize = 12.sp, color = Couleurs.doux, lineHeight = 15.sp)
                        }
                    },
                    onClick = { choisir(v); ouvert = false },
                )
            }
        }
    }
}

// --- Placement -----------------------------------------------------------------------------------

@Composable
private fun PlacementEnLigne(session: SessionBataille, e: EtatSession) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanneauPlacement(e.placement, { session.placer(it) }, Modifier.fillMaxWidth().weight(1f))
        LigneMessage(e.message, e.erreur)
        val r = e.placement.restants
        Button(onClick = session::valider, enabled = e.placement.complet, modifier = Modifier.fillMaxWidth().height(52.dp).padding(bottom = 4.dp)) {
            Text(if (e.placement.complet) "Valider ma flotte" else "Encore $r navire${if (r > 1) "s" else ""} à placer", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
    }
}

@Composable
private fun FlotteEnAttente(e: EtatSession, nomAdv: String) {
    val vue = e.vue!!
    val pret = vue.empreintes.containsKey(e.role.adversaire)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Flotte prête", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(if (pret) "$nomAdv est prêt·e." else "$nomAdv place sa flotte…", fontWeight = FontWeight.Bold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Text(
            if (vue.empreintes.containsKey(e.role)) "Votre flotte est enregistrée : la bataille commence dès que les deux flottes sont prêtes." else "Envoi de votre flotte…",
            color = Couleurs.doux,
            fontSize = 14.sp,
        )
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Plateau({ caseFlotte(it, e.camp.flotte.orEmpty(), emptyList(), null) }, jouable = false, toucher = {}, modifier = Modifier)
        }
        TableauNavires("Ma flotte", etatMaFlotte(e.camp.flotte.orEmpty(), emptyList()))
    }
}

@Composable
private fun LigneMessage(message: String, erreur: Boolean) {
    Text(
        message,
        color = if (erreur) Couleurs.danger else Couleurs.doux,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
}

// --- Combat --------------------------------------------------------------------------------------

/**
 * Le combat et la fin de manche. [viser] : nouvelle case pointée ; [tirer] : tir sur une case ;
 * [revanche] : nouvelle manche (organisateur).
 */
@Composable
fun CombatEcran(c: EtatCombat, vueCombat: VueCombat, viser: (Int) -> Unit, tirer: (Int) -> Unit, revanche: () -> Unit) {
    var refus by remember { mutableStateOf<String?>(null) }
    val haptique = LocalHapticFeedback.current
    val visee = c.visee

    // Bruitages et vibrations : résultat de chaque tir, et « à vous » quand le tour revient.
    val resolus = c.vue.tirs.count { it.resultat != null }
    var resolusVus by remember { mutableStateOf(resolus) }
    LaunchedEffect(resolus) {
        if (resolus > resolusVus) {
            c.dernier?.let { d ->
                if (d.par == c.role) delay(350) // le boum du canon d'abord
                Son.jouer(if (d.resultat == Resultat.EAU) Bruitage.PLOUF else Bruitage.IMPACT)
                if (d.par != c.role && d.resultat != Resultat.EAU) haptique.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
        resolusVus = resolus
    }
    var aMoiAvant by remember { mutableStateOf(c.aMoi) }
    LaunchedEffect(c.aMoi) {
        if (c.aMoi && !aMoiAvant) {
            delay(900)
            Son.jouer(Bruitage.A_VOUS)
            haptique.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        aMoiAvant = c.aMoi
    }
    LaunchedEffect(refus) {
        if (refus != null) {
            delay(3000)
            refus = null
        }
    }

    // Toucher une case la pointe ; toucher à nouveau la case pointée tire (si c'est à vous).
    val toucherCase: (Int) -> Unit = { n ->
        when {
            c.dejaVisee(n) -> haptique.performHapticFeedback(HapticFeedbackType.Reject)
            n == visee && c.aMoi -> {
                haptique.performHapticFeedback(HapticFeedbackType.Confirm)
                Son.jouer(Bruitage.BOUM)
                tirer(n)
            }
            else -> {
                viser(n)
                haptique.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }
    }
    val glisser: (Int) -> Unit = { n -> if (c.dejaVisee(n)) haptique.performHapticFeedback(HapticFeedbackType.Reject) else viser(n) }

    val radar: @Composable (Modifier) -> Unit = { m ->
        Plateau(
            case = { caseTir(it, c.mesTirs, c.e.camp.tir?.case, c.flotteAdv, c.dernier?.takeIf { d -> d.par == c.role }?.case, if (c.fin) null else visee) },
            jouable = !c.fin,
            toucher = toucherCase,
            cerclee = c.aMoi,
            mire = if (c.fin) null else Mire(visee, glisser),
            modifier = m,
            impact = c.dernier?.takeIf { d -> d.par == c.role }?.case,
        )
    }
    val flotte: @Composable (Modifier) -> Unit = { m ->
        Plateau(
            case = { caseFlotte(it, c.e.camp.flotte.orEmpty(), c.recus, c.dernier?.takeIf { d -> d.par != c.role }?.case) },
            jouable = false,
            toucher = {},
            modifier = m,
            impact = c.dernier?.takeIf { d -> d.par != c.role }?.case,
        )
    }
    val zone: @Composable (Modifier) -> Unit = { m ->
        when (vueCombat) {
            VueCombat.VIGNETTE -> ZoneVignette(c, radar, flotte, m)
            VueCombat.BASCULE -> ZoneBascule(c, radar, flotte, m)
            VueCombat.DOUBLE -> ZoneDouble(c, radar, flotte, m)
        }
    }
    val bas: @Composable (Modifier) -> Unit = { m ->
        if (c.fin) {
            PanneauFin(c, revanche, m)
        } else {
            PosteTir(
                visee = visee,
                viser = viser,
                peutTirer = c.aMoi,
                libre = c.libre,
                feu = { tirer(visee) },
                refus = { refus = it },
                modifier = m,
            )
        }
    }
    val message = refus ?: c.e.message.takeIf { c.e.erreur }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val largeur = maxWidth
        val hauteur = maxHeight
        val paysage = largeur > hauteur * 1.15f
        if (!paysage) {
            val hauteurPoste = (maxHeight * 0.3f).coerceIn(HAUTEUR_MIN_POSTE, HAUTEUR_POSTE)
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Bandeau(c, message)
                zone(Modifier.fillMaxWidth().weight(1f))
                bas(Modifier.fillMaxWidth().height(hauteurPoste))
            }
        } else {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                zone(Modifier.fillMaxHeight().weight(1f))
                Column(Modifier.fillMaxHeight().width(min(largeur * 0.48f, 420.dp)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bandeau(c, message)
                    Box(Modifier.weight(1f))
                    bas(Modifier.fillMaxWidth().height(min(hauteur - 64.dp, HAUTEUR_POSTE)))
                }
            }
        }
    }
}

/** Bandeau du haut : à qui c'est, le score, et le dernier tir (ou le message à lire). */
@Composable
private fun Bandeau(c: EtatCombat, message: String?) {
    val moi = c.vue.prenom(c.role) ?: "Vous"
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                c.texteTour,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (c.aMoi) Couleurs.accentFort else Couleurs.texte,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Score en pastille : « 1 – 0 » (moi d'abord), lu en entier par TalkBack.
            Text(
                "${c.vue.scores[c.role] ?: 0} – ${c.vue.scores[c.role.adversaire] ?: 0}",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Couleurs.texte,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .background(Couleurs.creux, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .clearAndSetSemantics { contentDescription = "Score : $moi ${c.vue.scores[c.role] ?: 0}, ${c.nomAdv} ${c.vue.scores[c.role.adversaire] ?: 0}" },
            )
        }
        Text(
            message ?: c.texteDernier,
            fontSize = 14.sp,
            color = if (message != null) Couleurs.danger else Couleurs.doux,
            fontWeight = if (message != null) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Plus grand carré qui tient dans [largeur] × [hauteur]. */
private fun carre(largeur: Dp, hauteur: Dp) = max(0.dp, min(largeur, hauteur))

/**
 * Vue 1 — Radar et vignette : le radar (mes tirs) en grand ; ma flotte en vignette à côté du tableau des
 * navires. Toucher la vignette échange les deux plateaux.
 */
@Composable
private fun ZoneVignette(c: EtatCombat, radar: @Composable (Modifier) -> Unit, flotte: @Composable (Modifier) -> Unit, modifier: Modifier) {
    var echange by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        val vignette = (maxHeight - maxWidth - 8.dp).coerceIn(88.dp, 128.dp)
        val grand = carre(maxWidth, maxHeight - vignette - 8.dp)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(vignette), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val nomPetit = if (echange) "le radar" else "ma flotte"
                Box(
                    Modifier
                        .size(vignette)
                        .clearAndSetSemantics {
                            role = Role.Button
                            contentDescription = "Vignette : $nomPetit. Touchez pour l'agrandir."
                            onClick { echange = !echange; true }
                        },
                ) {
                    if (echange) radar(Modifier.fillMaxSize()) else flotte(Modifier.fillMaxSize())
                    // Couche qui capte le toucher : la vignette entière est un bouton.
                    Box(Modifier.matchParentSize().clickable { echange = !echange })
                    Text(
                        "⇄",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .background(Couleurs.plateau.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 4.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TableauNavires("Navires de ${c.nomAdv}", etatFlotteAdverse(c.mesTirs))
                    TableauNavires("Ma flotte", etatMaFlotte(c.e.camp.flotte.orEmpty(), c.recus))
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (echange) flotte(Modifier.size(grand)) else radar(Modifier.size(grand))
            }
        }
    }
}

private enum class Onglet { RADAR, FLOTTE }

/**
 * Vue 2 — Radar ou flotte : un seul plateau, en grand, qui suit le tour (le radar quand c'est à vous, votre
 * flotte pendant que l'adversaire vise, et l'impact de son tir pendant un instant). Les onglets portent le
 * tableau des navires ; les toucher choisit le plateau jusqu'au prochain tir.
 */
@Composable
private fun ZoneBascule(c: EtatCombat, radar: @Composable (Modifier) -> Unit, flotte: @Composable (Modifier) -> Unit, modifier: Modifier) {
    val tirs = c.vue.tirs.size
    var manuel by remember(tirs) { mutableStateOf<Onglet?>(null) }
    var impact by remember { mutableStateOf(false) }
    val recusResolus = c.recus.count { it.resultat != null }
    var recusVus by remember { mutableStateOf(recusResolus) }
    LaunchedEffect(recusResolus) {
        if (recusResolus > recusVus) {
            impact = true
            delay(1800)
            impact = false
        }
        recusVus = recusResolus
    }
    val auto = when {
        c.fin -> Onglet.RADAR
        impact -> Onglet.FLOTTE
        c.aMoi || c.tirEnvoye -> Onglet.RADAR
        else -> Onglet.FLOTTE
    }
    val montre = manuel ?: auto
    BoxWithConstraints(modifier) {
        val ongletH = 60.dp
        val cote = carre(maxWidth, maxHeight - ongletH - 8.dp)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(ongletH), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OngletPlateau("Radar", etatFlotteAdverse(c.mesTirs), montre == Onglet.RADAR, c.aMoi, Modifier.weight(1f)) { manuel = Onglet.RADAR }
                OngletPlateau("Ma flotte", etatMaFlotte(c.e.camp.flotte.orEmpty(), c.recus), montre == Onglet.FLOTTE, impact, Modifier.weight(1f)) { manuel = Onglet.FLOTTE }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                AnimatedContent(montre, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) }) { o ->
                    if (o == Onglet.RADAR) radar(Modifier.size(cote)) else flotte(Modifier.size(cote))
                }
            }
        }
    }
}

@Composable
private fun OngletPlateau(titre: String, navires: List<EtatNavire>, choisi: Boolean, signal: Boolean, modifier: Modifier, choisir: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Box(
        modifier
            .fillMaxHeight()
            .background(if (choisi) Couleurs.plateau else Couleurs.fondClair, forme)
            .border(if (signal) 2.dp else 1.dp, if (signal) Couleurs.or else Couleurs.bord, forme)
            .selectable(selected = choisi, role = Role.Tab, onClick = choisir)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        TableauNavires(titre, navires, piece = 6.dp, clair = !choisi)
    }
}

/**
 * Vue 3 — Les deux plateaux : radar et flotte ensemble, en plus petit (côte à côte, ou l'un sous l'autre si
 * c'est plus grand). On vise aux manivelles : pas besoin de grandes cases.
 */
@Composable
private fun ZoneDouble(c: EtatCombat, radar: @Composable (Modifier) -> Unit, flotte: @Composable (Modifier) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val titre = 34.dp
        val coteRang = carre((maxWidth - 8.dp) / 2, maxHeight - titre - 4.dp)
        val coteColonne = carre(maxWidth, (maxHeight - titre * 2 - 16.dp) / 2)
        val bloc: @Composable (String, List<EtatNavire>, Dp, @Composable (Modifier) -> Unit) -> Unit = { titreBloc, navires, cote, plateau ->
            Column(Modifier.width(cote), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TableauNavires(titreBloc, navires, Modifier.heightIn(max = titre), piece = 5.dp)
                plateau(Modifier.size(cote))
            }
        }
        val navAdv = etatFlotteAdverse(c.mesTirs)
        val navMoi = etatMaFlotte(c.e.camp.flotte.orEmpty(), c.recus)
        if (coteRang >= coteColonne) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                bloc("Radar · ${c.nomAdv}", navAdv, coteRang, radar)
                bloc("Ma flotte", navMoi, coteRang, flotte)
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                bloc("Radar · ${c.nomAdv}", navAdv, coteColonne, radar)
                bloc("Ma flotte", navMoi, coteColonne, flotte)
            }
        }
    }
}

/** Fin de manche : à la place du poste de tir, le verdict, la vérification de la flotte adverse, la revanche. */
@Composable
private fun PanneauFin(c: EtatCombat, revanche: () -> Unit, modifier: Modifier) {
    val gagne = c.vue.gagnant == c.role
    Column(
        modifier
            .background(Couleurs.fondClair, RoundedCornerShape(22.dp))
            .border(1.dp, Couleurs.bord, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Text(if (gagne) "🏆 Vous avez coulé toute la flotte !" else "⚓ ${c.nomAdv} a coulé votre flotte.", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        if (c.vue.anomalie) Text("Manche arrêtée : des réponses impossibles ont été données.", color = Couleurs.danger, fontSize = 13.sp)
        val v = c.e.camp.verifAdv
        when {
            v == null -> Text("En attente de la flotte de ${c.nomAdv} pour vérifier ses réponses…", color = Couleurs.doux, fontSize = 13.sp)
            v.ok -> Text("✓ Flotte de ${c.nomAdv} vérifiée : toutes ses réponses étaient justes.", color = Couleurs.succes, fontSize = 13.sp)
            else -> Text("✕ Tricherie détectée chez ${c.nomAdv} : ${v.raison ?: "flotte non conforme"}", color = Couleurs.danger, fontSize = 13.sp)
        }
        if (c.role == RoleJoueur.HOTE) {
            Button(onClick = revanche, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Revanche", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
        } else {
            Text("${c.nomAdv} peut lancer une revanche.", color = Couleurs.doux, fontSize = 13.sp)
        }
    }
}
