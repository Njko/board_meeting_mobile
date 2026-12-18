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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.Placement
import io.github.njko.boardmeeting.ui.Couleurs
import io.github.njko.boardmeeting.ui.Ecran

/** Flotte validée : son sel reste secret, son empreinte sera envoyée à l'adversaire. */
private data class FlotteEngagee(val empreinte: String)

/**
 * Placement de la flotte, comme sur le site : choisir un navire, le sens, toucher la case de proue ;
 * toucher un navire placé pour le déplacer ; au hasard ; tout effacer ; valider.
 * Pour l'instant en entraînement : la partie à deux viendra avec la liaison entre appareils.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacementEcran(retour: () -> Unit) {
    var placement by remember { mutableStateOf(Placement()) }
    var message by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf(false) }
    var engagee by remember { mutableStateOf<FlotteEngagee?>(null) }

    fun appliquer(etape: Placement.Etape) {
        placement = etape.placement
        message = etape.message
        erreur = etape.erreur
    }

    Ecran(
        titre = "Ma flotte",
        retour = retour,
        basDePage = {
            Box(Modifier.fillMaxWidth().background(Couleurs.fond).navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) {
                if (engagee == null) {
                    Button(
                        onClick = {
                            val flotte = placement.flotte() ?: return@Button
                            val sel = Bataille.nouveauSel()
                            engagee = FlotteEngagee(Bataille.engagement(flotte, sel))
                            message = "Flotte validée."
                            erreur = false
                        },
                        enabled = placement.complet,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        val r = placement.restants
                        Text(
                            if (placement.complet) "Valider ma flotte" else "Encore $r navire${if (r > 1) "s" else ""} à placer",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            engagee = null
                            appliquer(placement.effacer())
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) { Text("Recommencer", fontWeight = FontWeight.Bold) }
                }
            }
        },
    ) {
        val verrouille = engagee != null
        if (!verrouille) {
            Text(
                "Choisissez un navire, puis touchez la case de sa proue (en haut ou à gauche). Touchez un navire placé pour le déplacer.",
                color = Couleurs.doux,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Bataille.FLOTTE.forEach { modele ->
                    val place = placement.estPlace(modele.id)
                    FilterChip(
                        selected = placement.choisi == modele.id,
                        onClick = { appliquer(placement.choisir(modele.id)) },
                        label = { Text("${modele.nom} · ${modele.taille}${if (place) " ✓" else ""}") },
                        modifier = Modifier.semantics {
                            contentDescription = "${modele.nom}, ${modele.taille} cases${if (place) ", placé" else ""}"
                        },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { appliquer(placement.tourner()) }) {
                    Text("Sens : ${placement.sens.libelle} ${if (placement.sens.code == "h") "⟷" else "↕"}", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { appliquer(placement.auHasard()) }) { Text("Au hasard", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = { appliquer(placement.effacer()) }, enabled = placement.brouillon.isNotEmpty()) {
                    Text("Tout effacer", fontWeight = FontWeight.Bold)
                }
            }
        }

        Grille(placement = placement, jouable = !verrouille, toucher = { appliquer(placement.toucher(it)) })

        Text(
            message,
            color = if (erreur) Couleurs.danger else Couleurs.doux,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        )

        engagee?.let { FlotteValidee(it) }
    }
}

@Composable
private fun FlotteValidee(engagee: FlotteEngagee) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Couleurs.fondClair),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("✓ Flotte prête", color = Couleurs.succes, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Empreinte qui serait envoyée à votre adversaire avant le premier tir :")
            Text(
                engagee.empreinte.chunked(16).joinToString("\n"),
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = Couleurs.doux,
                fontSize = 13.sp,
            )
            Text("Les parties à deux arrivent bientôt.", color = Couleurs.doux)
        }
    }
}

/** Plateau bleu nuit 10 × 10, en-têtes A–J et 1–10. Chaque case est un bouton nommé (« B5 : porte-avions »). */
@Composable
private fun Grille(placement: Placement, jouable: Boolean, toucher: (Int) -> Unit) {
    val occupation = placement.occupation
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Couleurs.plateau, RoundedCornerShape(18.dp))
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
                    val case = ligne * Bataille.TAILLE + colonne
                    val navire = occupation[case]
                    val choisi = navire != null && navire.id == placement.choisi
                    val nom = Bataille.nomCase(case)
                    val etat = navire?.let { Bataille.NAVIRES.getValue(it.id).nom.lowercase() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .background(
                                when {
                                    choisi -> Couleurs.or
                                    navire != null -> Couleurs.acier
                                    else -> Couleurs.mer
                                },
                                RoundedCornerShape(5.dp),
                            )
                            .border(1.dp, if (jouable) Couleurs.caseJouable else Couleurs.merBord, RoundedCornerShape(5.dp))
                            .clickable(enabled = jouable) { toucher(case) }
                            .semantics {
                                role = Role.Button
                                contentDescription = if (etat != null) "$nom : $etat" else nom
                                selected = choisi
                            },
                    )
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

