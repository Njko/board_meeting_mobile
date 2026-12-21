package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.Placement
import io.github.njko.boardmeeting.ui.Couleurs

/**
 * Placement de la flotte, sans défilement : le chantier (les cinq navires en silhouette, à choisir),
 * le sens, au hasard, effacer, puis le plateau qui prend toute la place qui reste. Toucher une case y pose
 * la proue du navire choisi ; toucher un navire placé le reprend.
 */
@Composable
fun PanneauPlacement(
    placement: Placement,
    agir: ((Placement) -> Placement.Etape) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Choisissez un navire, puis touchez la case de sa proue. Un navire placé se reprend d'un toucher.",
            color = Couleurs.doux,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Chantier(placement, agir)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val h = placement.sens.code == "h"
            OutlinedButton(onClick = { agir { it.tourner() } }, modifier = Modifier.weight(1.2f).heightIn(min = 48.dp), contentPadding = PaddingBouton) {
                Text(if (h) "⟷ Horizontal" else "↕ Vertical", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            }
            OutlinedButton(onClick = { agir { it.auHasard() } }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingBouton) {
                Text("Au hasard", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = { agir { it.effacer() } },
                enabled = placement.brouillon.isNotEmpty(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingBouton,
            ) { Text("Effacer", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            PlateauPlacement(placement, jouable = true) { n -> agir { it.toucher(n) } }
        }
    }
}

private val PaddingBouton = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp)

/** Le plateau du placement, carré, aussi grand que la place le permet. */
@Composable
fun PlateauPlacement(placement: Placement, jouable: Boolean, modifier: Modifier = Modifier, toucher: (Int) -> Unit = {}) {
    val occupation = placement.occupation
    Plateau(
        case = { n ->
            val navire = occupation[n]
            val nom = Bataille.nomCase(n)
            CaseVue(
                fond = if (navire != null) Couleurs.acier else Couleurs.mer,
                description = navire?.let { "$nom : ${Bataille.NAVIRES[it.id]?.nom?.lowercase()}" } ?: nom,
                choisie = jouable && navire != null && navire.id == placement.choisi,
            )
        },
        jouable = jouable,
        toucher = toucher,
        modifier = modifier,
    )
}

/** Les cinq navires à placer, en silhouette : le choisi est cerclé d'or, un navire placé est coché. */
@Composable
private fun Chantier(placement: Placement, agir: ((Placement) -> Placement.Etape) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Bataille.FLOTTE.forEach { modele ->
            val place = placement.estPlace(modele.id)
            val choisi = placement.choisi == modele.id
            val forme = RoundedCornerShape(12.dp)
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .background(if (choisi) Couleurs.plateau else Couleurs.fondClair, forme)
                    .border(if (choisi) 2.dp else 1.dp, if (choisi) Couleurs.or else Couleurs.bord, forme)
                    .selectable(selected = choisi, role = Role.Tab) { agir { it.choisir(modele.id) } }
                    .semantics { contentDescription = "${modele.nom}, ${modele.taille} cases${if (place) ", placé" else ""}" }
                    .padding(vertical = 6.dp, horizontal = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Coque(
                    EtatNavire(modele, List(modele.taille) { EtatPiece.INTACTE }, false),
                    piece = 9.dp,
                )
                Text(
                    (if (place) "✓ " else "") + modele.nom.replace("-", "-\u200B"),
                    fontSize = 9.5.sp,
                    lineHeight = 11.sp,
                    letterSpacing = 0.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = if (choisi) Color.White else if (place) Couleurs.succes else Couleurs.texte,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
        }
    }
}
