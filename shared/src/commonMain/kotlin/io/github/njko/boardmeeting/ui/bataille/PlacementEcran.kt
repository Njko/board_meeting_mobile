package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.Placement
import io.github.njko.boardmeeting.ui.Couleurs
import io.github.njko.boardmeeting.ui.EcranJeu

/** Flotte validée : son sel reste secret, son empreinte serait envoyée à l'adversaire. */
private data class FlotteEngagee(val empreinte: String)

/**
 * Entraînement au placement de la flotte, comme sur le site : choisir un navire, le sens, toucher la case
 * de proue ; toucher un navire placé pour le reprendre ; au hasard ; tout effacer ; valider.
 * Écran de jeu : tout tient à l'écran, sans défilement.
 */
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

    EcranJeu(titre = "Entraînement", retour = retour) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val e = engagee
            if (e == null) {
                PanneauPlacement(placement, { action -> appliquer(action(placement)) }, Modifier.fillMaxWidth().weight(1f))
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = Couleurs.fondClair), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("✓ Flotte prête", color = Couleurs.succes, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Empreinte qui serait envoyée à votre adversaire avant le premier tir :", fontSize = 13.sp)
                        Text(e.empreinte.chunked(32).joinToString("\n"), fontFamily = FontFamily.Monospace, color = Couleurs.doux, fontSize = 11.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    PlateauPlacement(placement, jouable = false)
                }
            }
            Text(
                message,
                color = if (erreur) Couleurs.danger else Couleurs.doux,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (e == null) {
                Button(
                    onClick = {
                        val flotte = placement.flotte() ?: return@Button
                        engagee = FlotteEngagee(Bataille.engagement(flotte, Bataille.nouveauSel()))
                        message = "Flotte validée."
                        erreur = false
                    },
                    enabled = placement.complet,
                    modifier = Modifier.fillMaxWidth().height(52.dp).padding(bottom = 4.dp),
                ) {
                    val r = placement.restants
                    Text(if (placement.complet) "Valider ma flotte" else "Encore $r navire${if (r > 1) "s" else ""} à placer", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            } else {
                OutlinedButton(
                    onClick = {
                        engagee = null
                        appliquer(placement.effacer())
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).padding(bottom = 4.dp),
                ) { Text("Recommencer", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
