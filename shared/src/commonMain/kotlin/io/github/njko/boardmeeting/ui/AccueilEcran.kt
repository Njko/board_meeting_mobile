package io.github.njko.boardmeeting.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.Catalogue
import io.github.njko.boardmeeting.jeux.Jeu

@Composable
fun AccueilEcran(ouvrirRegles: () -> Unit, entrainementBataille: () -> Unit) {
    Ecran(titre = "Board Meeting") {
        Accroche()
        Surtitre("Les jeux")
        Catalogue.JEUX.forEach { jeu ->
            CarteJeu(
                jeu = jeu,
                ouvrirRegles = ouvrirRegles,
                entrainement = entrainementBataille,
            )
        }
    }
}

/** Tapis de feutre vert cerclé de bois, comme sur le site. */
@Composable
private fun Accroche() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Couleurs.bois, RoundedCornerShape(26.dp))
            .padding(8.dp)
            .background(Couleurs.feutre, RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Jeux de société entre amis",
                color = Couleurs.creme,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Des classiques à jouer chacun sur son appareil, sans compte. Les parties à deux arrivent bientôt ; en attendant, entraînez-vous à placer votre flotte.",
                color = Couleurs.creme,
            )
        }
    }
}

@Composable
private fun CarteJeu(jeu: Jeu, ouvrirRegles: () -> Unit, entrainement: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Couleurs.fondClair),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconeBataille()
                Column {
                    Text(jeu.nom, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    Text(jeu.joueurs, color = Couleurs.doux)
                }
            }
            Text(jeu.description)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = entrainement) { Text("Placer ma flotte", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = ouvrirRegles) { Text("Règles", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Tuile 72 × 72 : un bout de plateau bleu nuit, comme icons/jeu-bataille.svg. */
@Composable
private fun IconeBataille() {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clearAndSetSemantics { }
            .background(Couleurs.plateau, RoundedCornerShape(18.dp))
            .padding(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) { l ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) { c ->
                        val couleur = when {
                            l == 1 && c < 2 -> Couleurs.acier
                            l == 0 && c == 2 -> Couleurs.accent
                            else -> Couleurs.mer
                        }
                        Box(
                            Modifier.size(14.dp)
                                .background(couleur, RoundedCornerShape(4.dp))
                                .border(1.dp, Couleurs.merBord, RoundedCornerShape(4.dp)),
                        )
                    }
                }
            }
        }
    }
}
