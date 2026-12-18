package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.floor
import kotlin.math.roundToInt
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.Coup
import io.github.njko.boardmeeting.jeux.bataille.Navire
import io.github.njko.boardmeeting.jeux.bataille.Placement
import io.github.njko.boardmeeting.jeux.bataille.Resultat
import io.github.njko.boardmeeting.ui.Couleurs

/** Apparence d'une case de plateau et son nom lu par les lecteurs d'écran. */
data class CaseVue(
    val fond: Color,
    val description: String,
    val texte: String = "",
    val couleurTexte: Color = Color.White,
    val choisie: Boolean = false,
    val contour: Color? = null,
)

/**
 * Visée tactile sur un plateau : le doigt glisse sur la grille, une loupe montre la case sous le doigt
 * (qu'il cache) et une mire éclaire sa ligne et sa colonne. Lâcher après avoir glissé appelle [glisser] ;
 * un simple toucher appelle `toucher` du plateau, comme un clic.
 */
class Mire(val visee: Int?, val glisser: (Int) -> Unit)

private val MARGE = 8.dp
private val ECART = 2.dp
private val CASE_LOUPE = 30.dp
private val LARGEUR_LOUPE = CASE_LOUPE * 3 + 16.dp
private val HAUTEUR_LOUPE = CASE_LOUPE * 3 + 44.dp

/**
 * Plateau bleu nuit 10 × 10, en-têtes A–J et 1–10. Chaque case est un bouton nommé (« B5 : touché »).
 * [cerclee] : plateau cerclé d'or (c'est à vous de jouer). [mire] : visée au doigt (voir [Mire]).
 */
@Composable
fun Plateau(case: (Int) -> CaseVue, jouable: Boolean, toucher: (Int) -> Unit, cerclee: Boolean = false, mire: Mire? = null) {
    val avecMire = jouable && mire != null
    val haptique = LocalHapticFeedback.current
    var survol by remember { mutableStateOf<Int?>(null) }
    var doigt by remember { mutableStateOf(Offset.Zero) }
    var largeur by remember { mutableStateOf(0) }
    val toucherActuel by rememberUpdatedState(toucher)
    val mireActuelle by rememberUpdatedState(mire)
    // Case éclairée par la mire : celle sous le doigt, sinon la case visée.
    val sousDoigt = if (avecMire) survol else null
    val cible = if (avecMire) sousDoigt ?: mire?.visee else null
    val ligneCible = cible?.div(Bataille.TAILLE)
    val colonneCible = cible?.rem(Bataille.TAILLE)

    Box(Modifier.fillMaxWidth().onSizeChanged { largeur = it.width }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Couleurs.plateau, RoundedCornerShape(18.dp))
                .border(3.dp, if (cerclee) Couleurs.or else Couleurs.plateau, RoundedCornerShape(18.dp))
                .pointerInput(avecMire) {
                    if (!avecMire) return@pointerInput
                    awaitEachGesture {
                        val appui = awaitFirstDown()
                        appui.consume()
                        // Toutes les lignes ont la hauteur d'une colonne : en-tête + 10 cases de même pas.
                        val marge = MARGE.toPx()
                        val pas = (size.width - 2 * marge + ECART.toPx()) / (Bataille.TAILLE + 1)
                        fun caseEn(p: Offset): Int {
                            val colonne = (floor((p.x - marge) / pas).toInt() - 1).coerceIn(0, Bataille.TAILLE - 1)
                            val ligne = (floor((p.y - marge) / pas).toInt() - 1).coerceIn(0, Bataille.TAILLE - 1)
                            return ligne * Bataille.TAILLE + colonne
                        }
                        var courante = caseEn(appui.position)
                        var glisse = false
                        doigt = appui.position
                        survol = courante
                        try {
                            while (true) {
                                val evenement = awaitPointerEvent()
                                val ch = evenement.changes.firstOrNull { it.id == appui.id } ?: break
                                ch.consume()
                                if (!ch.pressed) {
                                    if (glisse) mireActuelle?.glisser?.invoke(courante) else toucherActuel(courante)
                                    break
                                }
                                doigt = ch.position
                                val c = caseEn(ch.position)
                                if (c != courante) {
                                    courante = c
                                    glisse = true
                                    survol = c
                                    haptique.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                }
                            }
                        } finally {
                            survol = null
                        }
                    }
                }
                .padding(MARGE),
            verticalArrangement = Arrangement.spacedBy(ECART),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(ECART)) {
                Spacer(Modifier.weight(1f))
                Bataille.LETTRES.forEachIndexed { i, lettre -> Entete("$lettre", Modifier.weight(1f), actif = i == colonneCible) }
            }
            for (ligne in 0 until Bataille.TAILLE) {
                Row(horizontalArrangement = Arrangement.spacedBy(ECART), verticalAlignment = Alignment.CenterVertically) {
                    Entete("${ligne + 1}", Modifier.weight(1f), actif = ligne == ligneCible)
                    for (colonne in 0 until Bataille.TAILLE) {
                        val n = ligne * Bataille.TAILLE + colonne
                        val v = case(n)
                        val dansMire = cible != null && n != cible && (ligne == ligneCible || colonne == colonneCible)
                        val sousLeDoigt = n == sousDoigt
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .background(if (v.choisie) Couleurs.or else v.fond, RoundedCornerShape(5.dp))
                                .then(if (dansMire) Modifier.background(Couleurs.mireTrait, RoundedCornerShape(5.dp)) else Modifier)
                                .border(
                                    if (sousLeDoigt) 3.dp else if (v.contour != null) 2.dp else 1.dp,
                                    if (sousLeDoigt) Couleurs.or else v.contour ?: if (jouable) Couleurs.caseJouable else Couleurs.merBord,
                                    RoundedCornerShape(5.dp),
                                )
                                .then(
                                    if (avecMire) {
                                        // Le geste est porté par la grille ; les lecteurs d'écran gardent une action par case.
                                        Modifier.semantics { onClick { toucher(n); true } }
                                    } else {
                                        Modifier.clickable(enabled = jouable) { toucher(n) }
                                    },
                                )
                                .semantics {
                                    role = Role.Button
                                    contentDescription = v.description
                                    selected = v.choisie
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (v.texte.isNotEmpty()) {
                                Text(v.texte, color = if (v.choisie) Couleurs.texte else v.couleurTexte, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clearAndSetSemantics { })
                            }
                        }
                    }
                }
            }
        }
        sousDoigt?.let { n -> Loupe(n, case, doigt, largeur) }
    }
}

/**
 * Loupe au-dessus du doigt : la case visée et ses voisines, agrandies, avec le nom de la case.
 * Près du haut de la grille, elle passe à côté du doigt, du côté le plus large.
 */
@Composable
private fun Loupe(n: Int, case: (Int) -> CaseVue, doigt: Offset, largeur: Int) {
    val densite = LocalDensity.current
    val position = with(densite) {
        val l = LARGEUR_LOUPE.toPx()
        val h = HAUTEUR_LOUPE.toPx()
        val audessus = doigt.y - h - 56.dp.toPx()
        if (audessus >= 0f) {
            IntOffset((doigt.x - l / 2).coerceIn(0f, (largeur - l).coerceAtLeast(0f)).roundToInt(), audessus.roundToInt())
        } else {
            val ecartDoigt = 44.dp.toPx()
            val x = if (doigt.x > largeur / 2f) doigt.x - ecartDoigt - l else doigt.x + ecartDoigt
            IntOffset(x.coerceIn(0f, (largeur - l).coerceAtLeast(0f)).roundToInt(), (doigt.y - h / 2).coerceAtLeast(0f).roundToInt())
        }
    }
    val v = case(n)
    val ligne = n / Bataille.TAILLE
    val colonne = n % Bataille.TAILLE
    Column(
        modifier = Modifier
            .offset { position }
            .zIndex(1f)
            .width(LARGEUR_LOUPE)
            .shadow(10.dp, RoundedCornerShape(16.dp))
            .background(Couleurs.plateau, RoundedCornerShape(16.dp))
            .border(2.dp, Couleurs.or, RoundedCornerShape(16.dp))
            .padding(8.dp)
            .clearAndSetSemantics { },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(Bataille.nomCase(n), color = Couleurs.or, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        for (dl in -1..1) {
            Row {
                for (dc in -1..1) {
                    val l = ligne + dl
                    val c = colonne + dc
                    val dedans = l in 0 until Bataille.TAILLE && c in 0 until Bataille.TAILLE
                    val voisine = if (dedans) case(l * Bataille.TAILLE + c) else null
                    val centre = dl == 0 && dc == 0
                    Box(
                        modifier = Modifier
                            .size(CASE_LOUPE)
                            .padding(1.dp)
                            .then(
                                if (voisine != null) {
                                    Modifier
                                        .background(if (voisine.choisie && !centre) Couleurs.or else voisine.fond, RoundedCornerShape(5.dp))
                                        .border(if (centre) 3.dp else 1.dp, if (centre) Couleurs.or else Couleurs.merBord, RoundedCornerShape(5.dp))
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (voisine != null && voisine.texte.isNotEmpty()) {
                            Text(voisine.texte, color = if (voisine.choisie && !centre) Couleurs.texte else voisine.couleurTexte, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
        if (v.texte.isNotEmpty()) Text("Déjà visée", color = Couleurs.enteteGrille, fontSize = 11.sp)
    }
}

@Composable
private fun Entete(texte: String, modifier: Modifier, actif: Boolean = false) {
    Box(modifier.aspectRatio(1f).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Text(
            texte,
            color = if (actif) Couleurs.or else Couleurs.enteteGrille,
            fontSize = if (actif) 15.sp else 12.sp,
            fontWeight = if (actif) FontWeight.ExtraBold else FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

private fun nomNavire(id: String?) = id?.let { Bataille.NAVIRES[it]?.nom?.lowercase() } ?: ""

/** Navires coulés d'après une liste de tirs. */
fun coules(tirs: List<Coup>) = tirs.filter { it.resultat == Resultat.COULE }.mapNotNull { it.navire }.toSet()

/** Case de la grille « mes tirs » : eau, touché, coulé, navire adverse révélé en fin de manche. */
fun caseTir(n: Int, mesTirs: List<Coup>, viseeLocale: Int?, flotteAdverse: List<Navire>?, dernier: Int?, visee: Int?): CaseVue {
    val nom = Bataille.nomCase(n)
    val t = mesTirs.firstOrNull { it.case == n }
    val coulesAdv = coules(mesTirs)
    val revele = flotteAdverse?.let { Bataille.navireEn(it, n) }
    val contour = if (n == dernier) Couleurs.or else null
    return when {
        t?.resultat == Resultat.EAU -> CaseVue(Couleurs.mer, "$nom : à l'eau", "•", Couleurs.enteteGrille, contour = contour)
        t?.resultat != null -> {
            val coule = t.navire in coulesAdv
            CaseVue(if (coule) Couleurs.danger else Couleurs.accent, "$nom : ${if (coule) "coulé" else "touché"}${t.navire?.let { ", " + nomNavire(it) } ?: ""}", "✕", contour = contour)
        }
        t != null || n == viseeLocale -> CaseVue(Couleurs.merBord, "$nom : tir envoyé, réponse en cours", "…")
        revele != null -> CaseVue(Couleurs.acier, "$nom : ${nomNavire(revele.id)} non trouvé", couleurTexte = Couleurs.texte)
        else -> CaseVue(Couleurs.mer, if (n == visee) "$nom, visée : touchez à nouveau pour tirer" else nom, choisie = n == visee)
    }
}

/** Case de la grille « ma flotte » : mes navires et les tirs reçus. */
fun caseFlotte(n: Int, flotte: List<Navire>, recus: List<Coup>, dernier: Int?): CaseVue {
    val nom = Bataille.nomCase(n)
    val navire = Bataille.navireEn(flotte, n)
    val t = recus.firstOrNull { it.case == n }
    val coulesMoi = coules(recus)
    val contour = if (n == dernier) Couleurs.or else null
    return when {
        t != null && navire != null -> {
            val coule = navire.id in coulesMoi
            CaseVue(if (coule) Couleurs.danger else Couleurs.accent, "$nom : ${nomNavire(navire.id)} ${if (coule) "coulé" else "touché"}", "✕", contour = contour)
        }
        t != null -> CaseVue(Couleurs.mer, "$nom : tir à l'eau", "•", Couleurs.enteteGrille, contour = contour)
        navire != null -> CaseVue(Couleurs.acier, "$nom : ${nomNavire(navire.id)}", contour = contour)
        else -> CaseVue(Couleurs.mer, nom)
    }
}

/**
 * Placement de la flotte : choix du navire, sens, hasard, effacer, et la grille. Toucher un navire placé
 * le choisit ; toucher une case y pose la proue du navire choisi.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanneauPlacement(placement: Placement, agir: ((Placement) -> Placement.Etape) -> Unit) {
    Text(
        "Choisissez un navire, puis touchez la case de sa proue (en haut ou à gauche). Touchez un navire placé pour le déplacer.",
        color = Couleurs.doux,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Bataille.FLOTTE.forEach { modele ->
            val place = placement.estPlace(modele.id)
            FilterChip(
                selected = placement.choisi == modele.id,
                onClick = { agir { it.choisir(modele.id) } },
                label = { Text("${modele.nom} · ${modele.taille}${if (place) " ✓" else ""}") },
                modifier = Modifier.semantics {
                    contentDescription = "${modele.nom}, ${modele.taille} cases${if (place) ", placé" else ""}"
                },
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { agir { it.tourner() } }) {
            Text("Sens : ${placement.sens.libelle} ${if (placement.sens.code == "h") "⟷" else "↕"}", fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = { agir { it.auHasard() } }) { Text("Au hasard", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = { agir { it.effacer() } }, enabled = placement.brouillon.isNotEmpty()) {
            Text("Tout effacer", fontWeight = FontWeight.Bold)
        }
    }
    val occupation = placement.occupation
    Plateau(
        case = { n ->
            val navire = occupation[n]
            val nom = Bataille.nomCase(n)
            CaseVue(
                fond = if (navire != null) Couleurs.acier else Couleurs.mer,
                description = navire?.let { "$nom : ${nomNavire(it.id)}" } ?: nom,
                choisie = navire != null && navire.id == placement.choisi,
            )
        },
        jouable = true,
        toucher = { n -> agir { it.toucher(n) } },
    )
}
