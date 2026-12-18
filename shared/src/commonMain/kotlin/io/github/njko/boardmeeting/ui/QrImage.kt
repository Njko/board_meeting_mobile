package io.github.njko.boardmeeting.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.njko.boardmeeting.partie.Qr

/** QR code du [texte], noir sur blanc avec sa marge de 4 modules (lisible par tous les appareils photo). */
@Composable
fun QrImage(texte: String, description: String, modifier: Modifier = Modifier) {
    val matrice = remember(texte) { Qr.encoder(texte) } ?: return
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = description }) {
        val cases = matrice.taille + 8
        val pas = size.minDimension / cases
        drawRect(Color.White)
        for (y in 0 until matrice.taille) for (x in 0 until matrice.taille) {
            if (matrice[x, y]) {
                // Léger débord pour éviter les filets clairs entre modules voisins.
                drawRect(Color.Black, Offset((x + 4) * pas, (y + 4) * pas), Size(pas + 0.5f, pas + 0.5f))
            }
        }
    }
}
