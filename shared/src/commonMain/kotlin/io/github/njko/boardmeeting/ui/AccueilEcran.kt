package io.github.njko.boardmeeting.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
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
import io.github.njko.boardmeeting.jeux.bataille.Role
import io.github.njko.boardmeeting.jeux.bataille.SauvegardeBataille

@Composable
fun AccueilEcran(
    ouvrirRegles: () -> Unit,
    entrainementBataille: () -> Unit,
    organiser: () -> Unit,
    rejoindre: () -> Unit,
    enCours: SauvegardeBataille? = null,
    reprendre: (String) -> Unit = {},
) {
    Ecran(titre = "Board Meeting") {
        Accroche()
        enCours?.let { PartieEnCours(it) { reprendre(it.code) } }
        Surtitre("Les jeux")
        Catalogue.JEUX.forEach { jeu ->
            CarteJeu(
                jeu = jeu,
                ouvrirRegles = ouvrirRegles,
                entrainement = entrainementBataille,
                organiser = organiser,
                rejoindre = rejoindre,
            )
        }
    }
}

/** La dernière partie en ligne, gardée sur l'appareil : on peut y revenir après avoir fermé l'application. */
@Composable
private fun PartieEnCours(s: SauvegardeBataille, reprendre: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Couleurs.fondClair), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Partie en cours", fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
            Text(
                "Touché-coulé, code ${s.code} : " + if (s.role == Role.HOTE) "vous l'organisez." else "vous êtes invité.",
                color = Couleurs.doux,
            )
            Button(onClick = reprendre, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Reprendre la partie", fontWeight = FontWeight.Bold) }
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
                "Des classiques à jouer chacun sur son appareil, sans compte. Votre adversaire peut jouer depuis l'application ou depuis le site.",
                color = Couleurs.creme,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteJeu(jeu: Jeu, ouvrirRegles: () -> Unit, entrainement: () -> Unit, organiser: () -> Unit, rejoindre: () -> Unit) {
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
            Button(onClick = organiser, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Organiser une partie", fontWeight = FontWeight.Bold) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = rejoindre) { Text("Rejoindre", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = entrainement) { Text("S'entraîner", fontWeight = FontWeight.Bold) }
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
