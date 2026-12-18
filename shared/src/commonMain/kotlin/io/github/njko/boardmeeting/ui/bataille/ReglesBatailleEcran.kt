package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.ui.Couleurs
import io.github.njko.boardmeeting.ui.Ecran
import io.github.njko.boardmeeting.ui.Surtitre
import io.github.njko.boardmeeting.ui.Titre

@Composable
fun ReglesBatailleEcran(retour: () -> Unit) {
    val flotte = Bataille.FLOTTE.joinToString(", ") { "${it.nom.lowercase()} (${it.taille})" }
    Ecran(titre = "Règles", retour = retour) {
        Surtitre("Comment on joue")
        Titre("Règles du touché-coulé")
        Etape(1, "Un joueur organise la partie", "Il choisit les variantes et envoie le lien (ou le QR code) à son adversaire.")
        Etape(2, "Chacun place sa flotte en secret", "$flotte, à l'horizontale ou à la verticale, sur une grille de 10 × 10.")
        Etape(3, "Chacun son tour, on tire", "Sur une case de la grille adverse (de A1 à J10). Réponse : « à l'eau », « touché », ou « coulé » quand toutes les cases d'un navire sont touchées.")
        Etape(4, "Le premier qui coule toute la flotte adverse gagne", "Le premier tireur est tiré au sort. Revanche à volonté.")
        SousTitre("Variantes")
        Text("• Navires espacés : les navires ne peuvent pas se toucher, même en diagonale.")
        Text("• Rejouer après un tir réussi : touché ou coulé, on tire encore.")
        SousTitre("Pas de triche possible")
        Text(
            "Votre flotte reste sur votre appareil : c'est lui qui répond aux tirs adverses. Avant le premier tir, chaque appareil envoie une empreinte de sa flotte (une signature chiffrée qui ne la révèle pas). À la fin de la manche, les flottes sont dévoilées et chaque appareil vérifie que celle de l'adversaire correspond à son empreinte et que toutes ses réponses étaient justes.",
        )
    }
}

@Composable
private fun SousTitre(texte: String) {
    Text(texte, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
}

/** Étape numérotée : le numéro est un pion vermillon. */
@Composable
private fun Etape(numero: Int, titre: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(32.dp).background(Couleurs.accent, CircleShape), contentAlignment = Alignment.Center) {
            Text("$numero", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(top = 4.dp)) {
            Text(titre, fontWeight = FontWeight.Bold)
            Text(detail, color = Couleurs.doux)
        }
    }
}
