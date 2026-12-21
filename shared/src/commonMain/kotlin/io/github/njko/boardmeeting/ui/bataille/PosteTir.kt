package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.jeux.bataille.Manivelle
import io.github.njko.boardmeeting.jeux.bataille.Manivelle.Axe
import io.github.njko.boardmeeting.son.Bruitage
import io.github.njko.boardmeeting.son.Son
import io.github.njko.boardmeeting.ui.Couleurs
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/*
 * Poste de tir du touché-coulé, repris du site (js/app.js, css/style.css) : un affût en bois avec deux
 * volants de pointage (colonne, ligne) surmontés de compteurs à tambour, et un gros bouton Feu rouge dans
 * son socle à bandes jaunes et noires. Tout est dessiné (Canvas, Skia) pour garder l'aspect du site.
 * Le poste s'adapte à la place qu'on lui donne : il ne fait jamais défiler l'écran.
 */

private val BOIS_CLAIR = Color(0xFF8D5A2B)
private val BOIS_FONCE = Color(0xFF6A401D)
private val CREME_BOIS = Color(0xFFFFF4E2)
private val BRUN_OMBRE = Color(0xFF4A2C12)

/** Hauteur idéale du poste ; il se tasse jusqu'à [HAUTEUR_MIN_POSTE] sur les petits écrans. */
val HAUTEUR_POSTE = 214.dp
val HAUTEUR_MIN_POSTE = 176.dp

/**
 * Le poste complet. [visee] : case pointée ; [viser] : nouvelle case pointée (on peut pointer à tout moment) ;
 * [peutTirer] : c'est à vous ; [libre] : la case pointée n'a pas encore été visée ; [feu] : tirer ;
 * [refus] : message à annoncer quand on appuie sur Feu sans pouvoir tirer.
 */
@Composable
fun PosteTir(
    visee: Int,
    viser: (Int) -> Unit,
    peutTirer: Boolean,
    libre: Boolean,
    feu: () -> Unit,
    refus: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(BOIS_CLAIR, BOIS_FONCE)), RoundedCornerShape(22.dp))
            .drawWithContent {
                // Veines du bois, très discrètes.
                var x = -size.height
                while (x < size.width) {
                    drawLine(Color.White.copy(alpha = 0.04f), Offset(x, size.height), Offset(x + size.height * 0.18f, 0f), strokeWidth = 3f)
                    x += 11.dp.toPx()
                }
                drawContent()
            }
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        // Échelle : 1 pour 370 × 200 dp de place utile, bornée pour rester lisible et touchable.
        val echelle = minOf(maxWidth / 370.dp, maxHeight / 200.dp, 1.25f).coerceAtLeast(0.7f)
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BlocManivelle(Axe.COLONNE, visee, viser, echelle)
            BlocFeu(visee, peutTirer, libre, feu, refus, echelle)
            BlocManivelle(Axe.LIGNE, visee, viser, echelle)
        }
    }
}

private fun Axe.nom() = if (this == Axe.COLONNE) "Colonne" else "Ligne"

@Composable
private fun BlocManivelle(axe: Axe, visee: Int, viser: (Int) -> Unit, echelle: Float) {
    val v = Manivelle.valeur(axe, visee)
    val haptique = LocalHapticFeedback.current
    val changer: (Int) -> Unit = { nv ->
        val n = Manivelle.avecValeur(axe, visee, nv)
        if (n != visee) {
            haptique.performHapticFeedback(HapticFeedbackType.SegmentTick)
            Son.jouer(Bruitage.CLIQUET)
            viser(n)
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp * echelle)) {
        Text(
            axe.nom().uppercase(),
            color = CREME_BOIS,
            fontSize = 10.sp * echelle,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Tambour(axe, v, echelle)
        Volant(axe, visee, v, viser, echelle)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val (moins, plus) = if (axe == Axe.COLONNE) "◀" to "▶" else "▲" to "▼"
            Cran(moins, "${axe.nom()} précédente", v > 0) { changer(v - 1) }
            Cran(plus, "${axe.nom()} suivante", v < Bataille.TAILLE - 1) { changer(v + 1) }
        }
    }
}

/** Compteur à tambour : la bande de toutes les valeurs défile derrière une fenêtre de trois cases. */
@Composable
private fun Tambour(axe: Axe, v: Int, echelle: Float) {
    val l = 28.dp * echelle
    val position by animateFloatAsState(v.toFloat(), spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow))
    Box(
        Modifier
            .size(l * 3, 36.dp * echelle)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFD9D1C3), Color(0xFFF4EFE6), Color(0xFFF4EFE6), Color(0xFFD9D1C3))))
            .drawWithContent {
                drawContent()
                // Bords assombris, comme un cylindre, et ombre intérieure en haut.
                drawRect(Brush.horizontalGradient(0f to Color(0x47786446), 0.28f to Color.Transparent, 0.72f to Color.Transparent, 1f to Color(0x47786446)))
                drawRect(Brush.verticalGradient(0f to Color(0x55000000), 0.2f to Color.Transparent))
            }
            .clearAndSetSemantics { },
    ) {
        Row(
            Modifier
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .fillMaxHeight()
                .offset { IntOffset(((1 - position) * l.toPx()).roundToInt(), 0) },
        ) {
            for (i in 0 until Bataille.TAILLE) {
                val proximite = (1f - abs(position - i)).coerceIn(0f, 1f)
                Box(Modifier.width(l).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(
                        Manivelle.libelle(axe, i),
                        fontSize = 22.sp * echelle,
                        fontWeight = FontWeight.Black,
                        color = lerp(Color(0xFF8A7F70), Couleurs.texte, proximite),
                        modifier = Modifier.scale(0.55f + 0.45f * proximite),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        letterSpacing = (-1).sp,
                    )
                }
            }
        }
    }
}

/**
 * Volant de pointage : jante, rayons, moyeu et poignée. On le tourne au doigt (l'angle du doigt autour de
 * l'axe, cumulé ; un cran tous les 30°) ; il bute aux deux bouts. Pour TalkBack, c'est un curseur.
 */
@Composable
private fun Volant(axe: Axe, visee: Int, v: Int, viser: (Int) -> Unit, echelle: Float) {
    val haptique = LocalHapticFeedback.current
    val portee = rememberCoroutineScope()
    val angle = remember { Animatable(v * Manivelle.PAS) }
    var tourne by remember { mutableStateOf(false) }
    val viseeActuelle by rememberUpdatedState(visee)
    val viserActuel by rememberUpdatedState(viser)
    LaunchedEffect(v, tourne) {
        if (!tourne) angle.animateTo(v * Manivelle.PAS, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
    }
    val nom = axe.nom().lowercase()
    Canvas(
        Modifier
            .size(84.dp * echelle)
            .semantics {
                contentDescription = "Manivelle des ${nom}s"
                stateDescription = "$nom ${Manivelle.libelle(axe, v)}"
                progressBarRangeInfo = ProgressBarRangeInfo(v.toFloat(), 0f..(Bataille.TAILLE - 1).toFloat(), Bataille.TAILLE - 2)
                setProgress { cible ->
                    viser(Manivelle.avecValeur(axe, visee, cible.roundToInt()))
                    true
                }
            }
            .pointerInput(axe) {
                awaitEachGesture {
                    val appui = awaitFirstDown()
                    appui.consume()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val morte = Manivelle.ZONE_MORTE * size.width / 2f
                    val depart = Manivelle.valeur(axe, viseeActuelle)
                    var cumul = 0f
                    var precedent: Float? = if (hypot(appui.position.x - cx, appui.position.y - cy) > morte) {
                        Manivelle.angleDepuisCentre(cx, cy, appui.position.x, appui.position.y)
                    } else {
                        null
                    }
                    var valeur = depart
                    tourne = true
                    try {
                        while (true) {
                            val evenement = awaitPointerEvent()
                            val ch = evenement.changes.firstOrNull { it.id == appui.id } ?: break
                            if (!ch.pressed) break
                            ch.consume()
                            val p = ch.position
                            if (hypot(p.x - cx, p.y - cy) <= morte) {
                                precedent = null
                                continue
                            }
                            val a = Manivelle.angleDepuisCentre(cx, cy, p.x, p.y)
                            precedent?.let { cumul += Manivelle.ecartAngle(it, a) }
                            precedent = a
                            val r = Manivelle.tourner(depart, cumul, Bataille.TAILLE - 1)
                            portee.launch { angle.snapTo(r.angle) }
                            if (r.valeur != valeur) {
                                valeur = r.valeur
                                haptique.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                Son.jouer(Bruitage.CLIQUET)
                                viserActuel(Manivelle.avecValeur(axe, viseeActuelle, valeur))
                            }
                        }
                    } finally {
                        tourne = false
                    }
                }
            },
    ) {
        val r = size.minDimension / 2f
        val c = center
        // Logement creusé dans le bois.
        drawCircle(Brush.radialGradient(listOf(Color(0xFF5A3517), Color(0xFF3E230D)), c, r), r, c)
        drawCircle(Color(0x66000000), r, c, style = Stroke(r * 0.06f))
        rotate(angle.value, c) {
            val jante = r * 0.8f
            drawCircle(Color(0x55000000), jante, c + Offset(0f, r * 0.05f), style = Stroke(r * 0.17f))
            drawLine(Color(0xFF9AA5BA), Offset(c.x, c.y - jante), Offset(c.x, c.y + jante), r * 0.12f, StrokeCap.Round)
            drawLine(Color(0xFF9AA5BA), Offset(c.x - jante, c.y), Offset(c.x + jante, c.y), r * 0.12f, StrokeCap.Round)
            drawCircle(Color(0xFFC9D1DF), jante, c, style = Stroke(r * 0.16f))
            drawCircle(Color(0x33FFFFFF), jante + r * 0.04f, c, style = Stroke(r * 0.03f))
            drawCircle(Color(0xFFB8862F), r * 0.22f, c)
            drawCircle(Color(0xFFE8C36A), r * 0.22f, c, style = Stroke(r * 0.04f))
            drawCircle(Color(0xFF3E230D), r * 0.08f, c)
            // Poignée, en haut au repos : c'est elle qui montre le cran.
            val poignee = Offset(c.x, c.y - r * 0.78f)
            drawCircle(Color(0x66000000), r * 0.19f, poignee + Offset(0f, r * 0.05f))
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFD66E), Couleurs.or, Color(0xFF9A6A10)), poignee - Offset(r * 0.06f, r * 0.06f), r * 0.24f),
                r * 0.18f,
                poignee,
            )
            drawCircle(Color(0xFF5A3A00), r * 0.18f, poignee, style = Stroke(r * 0.05f))
        }
    }
}

/** Bouton de cran (◀ ▶ ▲ ▼) : 48 dp, s'enfonce au toucher. */
@Composable
private fun Cran(texte: String, description: String, actif: Boolean, action: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val enfonce by source.collectIsPressedAsState()
    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer { alpha = if (actif) 1f else 0.45f }
            .drawWithContent {
                drawRoundRect(BRUN_OMBRE, topLeft = Offset(0f, 3.dp.toPx()), cornerRadius = CornerRadius(10.dp.toPx()))
                drawContent()
            }
            .graphicsLayer { translationY = if (enfonce) 2.dp.toPx() else 0f }
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFF4EFE6), Color(0xFFDCD3C4))))
            .clickable(interactionSource = source, indication = null, enabled = actif, role = Role.Button, onClick = action)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(texte, color = Couleurs.texte, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { })
    }
}

/** Voyant (vert allumé quand c'est à vous) et bouton Feu dans son socle. */
@Composable
private fun BlocFeu(visee: Int, peutTirer: Boolean, libre: Boolean, feu: () -> Unit, refus: (String) -> Unit, echelle: Float) {
    val arme = peutTirer && libre
    val haptique = LocalHapticFeedback.current
    val pulsation = rememberInfiniteTransition()
    val eclat by pulsation.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse))
    val source = remember { MutableInteractionSource() }
    val enfonce by source.collectIsPressedAsState()
    val couleurVoyant by animateColorAsState(if (peutTirer) Color(0xFF4FD26A) else Color(0xFF2F2219))
    val nom = Bataille.nomCase(visee)
    val tirer = {
        if (arme) {
            haptique.performHapticFeedback(HapticFeedbackType.Confirm)
            Son.jouer(Bruitage.BOUM)
            feu()
        } else {
            haptique.performHapticFeedback(HapticFeedbackType.Reject)
            refus(if (peutTirer) "$nom est déjà visée : tournez les manivelles vers une autre case." else "Attendez votre tour pour tirer.")
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp * echelle)) {
        Canvas(Modifier.size(18.dp * echelle).clearAndSetSemantics { }) {
            val r = size.minDimension / 2f
            if (peutTirer) drawCircle(Color(0xFF5AE678).copy(alpha = 0.25f + 0.35f * eclat), r * 1.9f)
            drawCircle(Color(0xFF3A2A12), r)
            drawCircle(
                Brush.radialGradient(listOf(if (peutTirer) Color(0xFFD9FFD0) else Color(0xFF6B5A4A), couleurVoyant), center - Offset(r * 0.3f, r * 0.3f), r),
                r - 2.dp.toPx(),
            )
        }
        Box(
            Modifier
                .size(112.dp * echelle)
                .clip(CircleShape)
                .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = tirer)
                .semantics {
                    contentDescription = when {
                        !peutTirer -> "Feu sur $nom : attendez votre tour"
                        !libre -> "$nom : déjà visée, changez de case"
                        else -> "Feu sur $nom"
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                // Socle à bandes de danger jaunes et noires (24 secteurs).
                for (i in 0 until 24) drawArc(if (i % 2 == 0) Couleurs.or else Color(0xFF2A2520), i * 15f, 15f, true)
                drawCircle(Color(0x59000000), r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                val bouton = r * 0.76f
                val decalage = if (enfonce && arme) 3.dp.toPx() else 0f
                drawCircle(Color(0xFF1A1410), bouton, center + Offset(0f, 4.dp.toPx()))
                drawCircle(Color(0xFF2A2520), bouton, center + Offset(0f, decalage))
                val tete = bouton * 0.84f
                val haut = center + Offset(0f, decalage)
                val teinte = if (arme) {
                    listOf(Color(0xFFFF8A6E), Color(0xFFE0452A), Couleurs.accent, Color(0xFF8F2412))
                } else {
                    listOf(Color(0xFFD9CFC0), Color(0xFFB3A793), Color(0xFF8D8170))
                }
                drawCircle(Brush.radialGradient(teinte, haut - Offset(tete * 0.3f, tete * 0.44f), tete * 1.5f), tete, haut)
                if (arme) drawCircle(Color.White.copy(alpha = 0.12f * eclat), tete, haut)
            }
            Text(
                "FEU",
                color = if (arme) Color.White else Couleurs.texte,
                fontSize = 22.sp * echelle,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                modifier = Modifier.offset(y = if (enfonce && arme) 3.dp else 0.dp).clearAndSetSemantics { },
            )
        }
        Text(
            if (peutTirer && !libre) "Déjà visée" else " ",
            color = CREME_BOIS,
            fontSize = 12.sp * echelle,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
