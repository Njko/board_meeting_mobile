package io.github.njko.boardmeeting.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Jetons du design system « classique-moderne » du site (docs/design-system.md de board_meeting) :
 * table claire couleur papier, une seule couleur d'action (vermillon), objets de jeu en couleurs franches.
 */
object Couleurs {
    val fond = Color(0xFFE9E3D8)
    val fondClair = Color(0xFFF1ECE3)
    val creux = Color(0xFFE1DACE)
    val bord = Color(0xFFD3CAB9)
    val bordChamp = Color(0xFF7D7162)
    val texte = Color(0xFF2A2520)
    val doux = Color(0xFF5C5348)
    val accent = Color(0xFFC23B22)
    val accentFort = Color(0xFFA8301B)
    val bleu = Color(0xFF1D5FA8)
    val feutre = Color(0xFF1F5E3C)
    val creme = Color(0xFFF5EFE2)
    val bois = Color(0xFF9A6634)
    val boisClair = Color(0xFFC58B52)
    val or = Color(0xFFE8B23A)
    val orTexte = Color(0xFF8A5A00)
    val succes = Color(0xFF256B45)
    val danger = Color(0xFFA8261C)

    // Plateau du touché-coulé
    val plateau = Color(0xFF0F2D50)
    val mer = Color(0xFF1A4673)
    val merBord = Color(0xFF3F6FA3)
    val caseJouable = Color(0xFF8FB4E6)
    val acier = Color(0xFFB8C2CC)
    val enteteGrille = Color(0xFFDCE7F5)
    /** Voile clair sur la ligne et la colonne visées (mire). */
    val mireTrait = Color(0x2EFFFFFF)
}

private val schema = lightColorScheme(
    primary = Couleurs.accent,
    onPrimary = Color.White,
    secondary = Couleurs.feutre,
    onSecondary = Couleurs.creme,
    tertiary = Couleurs.or,
    onTertiary = Couleurs.texte,
    background = Couleurs.fond,
    onBackground = Couleurs.texte,
    surface = Couleurs.fondClair,
    onSurface = Couleurs.texte,
    surfaceVariant = Couleurs.creux,
    onSurfaceVariant = Couleurs.doux,
    surfaceContainer = Couleurs.fondClair,
    surfaceContainerLow = Couleurs.fondClair,
    surfaceContainerHigh = Couleurs.creux,
    outline = Couleurs.bordChamp,
    outlineVariant = Couleurs.bord,
    error = Couleurs.danger,
    onError = Color.White,
)

private val formes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun BoardMeetingTheme(contenu: @Composable () -> Unit) {
    MaterialTheme(colorScheme = schema, shapes = formes, content = contenu)
}
