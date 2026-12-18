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
 * Plateau bleu nuit 10 × 10, en-têtes A–J et 1–10. Chaque case est un bouton nommé (« B5 : touché »).
 * [cerclee] : plateau cerclé d'or (c'est à vous de jouer).
 */
@Composable
fun Plateau(case: (Int) -> CaseVue, jouable: Boolean, toucher: (Int) -> Unit, cerclee: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Couleurs.plateau, RoundedCornerShape(18.dp))
            .border(3.dp, if (cerclee) Couleurs.or else Couleurs.plateau, RoundedCornerShape(18.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Spacer(Modifier.weight(1f))
            Bataille.LETTRES.forEach { lettre -> Entete("$lettre", Modifier.weight(1f)) }
        }
        for (ligne in 0 until Bataille.TAILLE) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Entete("${ligne + 1}", Modifier.weight(1f))
                for (colonne in 0 until Bataille.TAILLE) {
                    val n = ligne * Bataille.TAILLE + colonne
                    val v = case(n)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .background(if (v.choisie) Couleurs.or else v.fond, RoundedCornerShape(5.dp))
                            .border(
                                if (v.contour != null) 2.dp else 1.dp,
                                v.contour ?: if (jouable) Couleurs.caseJouable else Couleurs.merBord,
                                RoundedCornerShape(5.dp),
                            )
                            .clickable(enabled = jouable) { toucher(n) }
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
}

@Composable
private fun Entete(texte: String, modifier: Modifier) {
    Box(modifier.aspectRatio(1f).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Text(texte, color = Couleurs.enteteGrille, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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
        else -> CaseVue(Couleurs.mer, if (n == visee) "$nom, visée" else nom, choisie = n == visee)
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
