package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.Coup
import io.github.njko.boardmeeting.jeux.bataille.ModeleNavire
import io.github.njko.boardmeeting.jeux.bataille.Navire
import io.github.njko.boardmeeting.ui.Couleurs

/*
 * Tableau des navires : chaque navire en silhouette, une pièce par case. On lit l'état de la partie
 * d'un coup d'œil, sans avoir à regarder (ni faire défiler) les deux plateaux : mes navires avec leurs
 * cases touchées, et ceux de l'adversaire, à flot ou coulés.
 */

enum class EtatPiece { INTACTE, TOUCHEE, INCONNUE }

data class EtatNavire(val modele: ModeleNavire, val pieces: List<EtatPiece>, val coule: Boolean)

/** Ma flotte : pièce touchée si un tir reçu est tombé sur sa case. */
fun etatMaFlotte(flotte: List<Navire>, recus: List<Coup>): List<EtatNavire> {
    val touchees = recus.map { it.case }.toSet()
    return Bataille.FLOTTE.map { modele ->
        val cases = flotte.firstOrNull { it.id == modele.id }?.let { Bataille.casesNavire(it) }
        val pieces = cases?.map { if (it in touchees) EtatPiece.TOUCHEE else EtatPiece.INTACTE } ?: List(modele.taille) { EtatPiece.INTACTE }
        EtatNavire(modele, pieces, cases != null && pieces.all { it == EtatPiece.TOUCHEE })
    }
}

/** Flotte adverse : on ne sait que ce qui est coulé. */
fun etatFlotteAdverse(mesTirs: List<Coup>): List<EtatNavire> {
    val coules = coules(mesTirs)
    return Bataille.FLOTTE.map { modele ->
        val coule = modele.id in coules
        EtatNavire(modele, List(modele.taille) { if (coule) EtatPiece.TOUCHEE else EtatPiece.INCONNUE }, coule)
    }
}

/** Description lue par TalkBack : « Navires de Camille : 3 à flot sur 5. Coulés : croiseur, sous-marin. » */
fun decrireFlotte(titre: String, navires: List<EtatNavire>): String {
    val coules = navires.filter { it.coule }
    val touches = navires.filter { !it.coule && it.pieces.any { p -> p == EtatPiece.TOUCHEE } }
    return buildString {
        append("$titre : ${navires.size - coules.size} à flot sur ${navires.size}.")
        if (coules.isNotEmpty()) append(" Coulés : ${coules.joinToString { it.modele.nom.lowercase() }}.")
        if (touches.isNotEmpty()) append(" Touchés : ${touches.joinToString { it.modele.nom.lowercase() }}.")
    }
}

/** Le tableau : un titre (« Camille · 3/5 ») et les cinq silhouettes en rang. */
@Composable
fun TableauNavires(titre: String, navires: List<EtatNavire>, modifier: Modifier = Modifier, piece: Dp = 8.dp, clair: Boolean = true) {
    val aFlot = navires.count { !it.coule }
    Column(
        modifier.semantics(mergeDescendants = true) { contentDescription = decrireFlotte(titre, navires) },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            "$titre · $aFlot/${navires.size}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (clair) Couleurs.texte else Couleurs.creme,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(piece * 0.6f), verticalAlignment = Alignment.CenterVertically) {
            navires.forEach { Coque(it, piece) }
        }
    }
}

/** Silhouette d'un navire : poupe arrondie, proue en pointe, une pièce par case. */
@Composable
fun Coque(navire: EtatNavire, piece: Dp, modifier: Modifier = Modifier) {
    val n = navire.modele.taille
    Canvas(modifier.size(piece * n + piece * 0.6f, piece * 1.25f).clearAndSetSemantics { }) {
        val h = size.height
        val p = (size.width - h * 0.48f) / n
        val coque = Path().apply {
            moveTo(h * 0.25f, 0f)
            lineTo(n * p, 0f)
            lineTo(size.width, h / 2f)
            lineTo(n * p, h)
            lineTo(h * 0.25f, h)
            quadraticTo(0f, h, 0f, h * 0.7f)
            lineTo(0f, h * 0.3f)
            quadraticTo(0f, 0f, h * 0.25f, 0f)
            close()
        }
        val fond = when {
            navire.coule -> Couleurs.danger
            navire.pieces.all { it == EtatPiece.INCONNUE } -> Couleurs.mer
            else -> Couleurs.acier
        }
        drawPath(coque, fond)
        navire.pieces.forEachIndexed { i, etat ->
            if (etat == EtatPiece.TOUCHEE && !navire.coule) {
                drawRoundRect(Couleurs.accent, Offset(i * p + p * 0.12f, h * 0.15f), Size(p * 0.76f, h * 0.7f), CornerRadius(p * 0.2f))
            }
            if (i > 0) drawLine(Color.Black.copy(alpha = 0.25f), Offset(i * p, h * 0.2f), Offset(i * p, h * 0.8f), 1f)
        }
        drawPath(coque, if (navire.coule) Color(0xFF6E140D) else Couleurs.plateau, style = Stroke(1.2f))
        if (navire.coule) {
            // Barré : le navire est par le fond.
            drawLine(Color.White, Offset(h * 0.3f, h * 0.5f), Offset(size.width - h * 0.3f, h * 0.5f), h * 0.14f)
        }
    }
}
