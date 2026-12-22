package io.github.njko.boardmeeting.ui.bataille

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.njko.boardmeeting.jeux.bataille.Bataille
import io.github.njko.boardmeeting.ui.QrImage
import io.github.njko.boardmeeting.jeux.bataille.EtatSession
import io.github.njko.boardmeeting.jeux.bataille.Liaison
import io.github.njko.boardmeeting.jeux.bataille.Phase
import io.github.njko.boardmeeting.jeux.bataille.Regles
import io.github.njko.boardmeeting.jeux.bataille.Resultat
import io.github.njko.boardmeeting.jeux.bataille.SauvegardeBataille
import io.github.njko.boardmeeting.jeux.bataille.Sauvegardes
import io.github.njko.boardmeeting.partie.stockageLocal
import io.github.njko.boardmeeting.jeux.bataille.Role
import io.github.njko.boardmeeting.jeux.bataille.SessionBataille
import io.github.njko.boardmeeting.jeux.bataille.SessionHote
import io.github.njko.boardmeeting.jeux.bataille.SessionInvite
import io.github.njko.boardmeeting.jeux.bataille.Table
import io.github.njko.boardmeeting.partie.Partie
import io.github.njko.boardmeeting.reseau.salleBataille
import io.github.njko.boardmeeting.ui.Couleurs
import io.github.njko.boardmeeting.ui.Ecran
import io.github.njko.boardmeeting.ui.Surtitre
import io.github.njko.boardmeeting.ui.Titre

/**
 * Partie en cours sur cet appareil. Elle survit aux changements d'écran ; après l'arrêt de l'application,
 * [reprendre] la rouvre depuis sa sauvegarde.
 */
object Sessions {
    private val parCode = mutableMapOf<String, SessionBataille>()
    private val _ouverte = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Code de la partie ouverte : Android garde la liaison en arrière-plan tant qu'il y en a une. */
    val ouverte: kotlinx.coroutines.flow.StateFlow<String?> = _ouverte

    var prenom: String = ""
        get() = field.ifEmpty { enCours()?.prenom ?: "" }

    operator fun get(code: String) = parCode[code]

    /** Partie sauvegardée sur l'appareil (la dernière ouverte), ou null. */
    fun enCours(): SauvegardeBataille? = Sauvegardes.lire(stockageLocal())

    /** Rouvre la partie sauvegardée [code] si elle n'est pas déjà ouverte ; null si elle n'existe plus. */
    fun reprendre(code: String): SessionBataille? {
        parCode[code]?.let { return it }
        val s = enCours()?.takeIf { it.code == code } ?: return null
        return ouvrir(code) {
            salleBataille(code)?.let { salle ->
                when (s.role) {
                    Role.HOTE -> SessionHote(salle, code, s.prenom, s.partie!!.regles, reprise = s)
                    Role.INVITE -> SessionInvite(salle, code, s.prenom, s.jeton!!, s.camp)
                }
            }
        }
    }

    fun ouvrir(code: String, creer: () -> SessionBataille?): SessionBataille? {
        parCode[code]?.let { return it }
        // Une seule partie à la fois, comme sur le site.
        parCode.values.forEach { it.fermer() }
        parCode.clear()
        return creer().also { s ->
            if (s != null) parCode[code] = s
            _ouverte.value = s?.let { code }
        }
    }
}

/** Adresse de la partie sur le site : l'adversaire peut la rejoindre depuis un navigateur. */
fun lienPartie(code: String) = "https://njko.github.io/board_meeting/#/rejoindre/$code"

/** Code tapé, ou lien de la partie collé tel quel. */
fun codeSaisi(saisie: String): String? =
    Partie.lireCode(Regex("#/rejoindre/([A-Za-z0-9]+)").find(saisie)?.groupValues?.get(1) ?: saisie)

private const val INDISPONIBLE = "Les parties en ligne ne sont pas encore disponibles sur cet appareil."

@Composable
private fun ChampPrenom(prenom: String, changer: (String) -> Unit, erreur: String?) {
    OutlinedTextField(
        value = prenom,
        onValueChange = { changer(it.take(Partie.PRENOM_MAX)) },
        label = { Text("Votre prénom") },
        singleLine = true,
        isError = erreur != null,
        supportingText = erreur?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun OrganiserEcran(retour: () -> Unit, ouvrirTable: (String) -> Unit) {
    var prenom by remember { mutableStateOf(Sessions.prenom) }
    var ecart by remember { mutableStateOf(false) }
    var rejouer by remember { mutableStateOf(false) }
    var erreur by remember { mutableStateOf<String?>(null) }
    Ecran(titre = "Nouvelle partie", retour = retour) {
        Surtitre("Touché-coulé · 2 joueurs")
        Titre("Organiser une partie")
        Text("Votre adversaire la rejoindra depuis l'application ou depuis le site, avec le code de la partie.", color = Couleurs.doux)
        ChampPrenom(prenom, { prenom = it; erreur = null }, erreur)
        Text("Variantes", fontWeight = FontWeight.Bold)
        Variante("Navires espacés", "Les navires ne peuvent pas se toucher, même en diagonale.", ecart) { ecart = it }
        Variante("Rejouer après un tir réussi", "Touché ou coulé : on tire encore.", rejouer) { rejouer = it }
        Button(
            onClick = {
                val nom = Partie.nettoyerPrenom(prenom)
                if (nom.isEmpty()) {
                    erreur = "Indiquez votre prénom."
                    return@Button
                }
                val code = Partie.nouveauCode()
                val session = Sessions.ouvrir(code) { salleBataille(code)?.let { SessionHote(it, code, nom, Regles(ecart, rejouer)) } }
                if (session == null) {
                    erreur = INDISPONIBLE
                    return@Button
                }
                Sessions.prenom = nom
                ouvrirTable(code)
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Créer la partie", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
    }
}

@Composable
private fun Variante(titre: String, detail: String, coche: Boolean, changer: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(checked = coche, onCheckedChange = changer)
        Column(Modifier.weight(1f)) {
            Text(titre, fontWeight = FontWeight.Bold)
            Text(detail, color = Couleurs.doux)
        }
    }
}

@Composable
fun RejoindreEcran(retour: () -> Unit, ouvrirTable: (String) -> Unit) {
    var saisie by remember { mutableStateOf("") }
    var prenom by remember { mutableStateOf(Sessions.prenom) }
    var erreurCode by remember { mutableStateOf<String?>(null) }
    var erreurPrenom by remember { mutableStateOf<String?>(null) }
    Ecran(titre = "Rejoindre", retour = retour) {
        Surtitre("Touché-coulé · 2 joueurs")
        Titre("Rejoindre une partie")
        Text("Tapez le code donné par l'organisateur (sur le site ou dans l'application), ou collez le lien de la partie.", color = Couleurs.doux)
        OutlinedTextField(
            value = saisie,
            onValueChange = { saisie = it.take(200); erreurCode = null },
            label = { Text("Code de la partie") },
            singleLine = true,
            isError = erreurCode != null,
            supportingText = erreurCode?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
        ChampPrenom(prenom, { prenom = it; erreurPrenom = null }, erreurPrenom)
        Button(
            onClick = {
                val code = codeSaisi(saisie)
                val nom = Partie.nettoyerPrenom(prenom)
                if (code == null) erreurCode = "Code invalide : 6 caractères, sans 0, O, 1, I ni L."
                if (nom.isEmpty()) erreurPrenom = "Indiquez votre prénom."
                if (code == null || nom.isEmpty()) return@Button
                val session = Sessions.ouvrir(code) { salleBataille(code)?.let { SessionInvite(it, code, nom) } }
                if (session == null) {
                    erreurCode = INDISPONIBLE
                    return@Button
                }
                Sessions.prenom = nom
                ouvrirTable(code)
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Rejoindre", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
    }
}

/**
 * La table de jeu, pour l'organisateur comme pour l'invité. Connexion et invitation sont des écrans
 * ordinaires ; dès le placement de la flotte, c'est l'écran de jeu sans défilement ([TableJeu]).
 */
@Composable
fun TableEcran(code: String, retour: () -> Unit) {
    val session = remember(code) { Sessions.reprendre(code) }
    if (session == null) {
        Ecran(titre = "Touché-coulé", retour = retour) {
            Titre("Partie introuvable")
            Text("Cette partie n'est plus ouverte sur cet appareil.", color = Couleurs.doux)
        }
        return
    }
    val e by session.etat.collectAsState()
    val vue = e.vue
    if (vue != null && vue.phase != Phase.ATTENTE) {
        TableJeu(session, e, retour)
        return
    }
    Ecran(titre = "Touché-coulé", retour = retour) {
        Surtitre("Partie $code")
        Pastille(e, vue?.prenom(e.role.adversaire))
        when {
            e.liaison == Liaison.PLEIN && vue == null -> {
                Titre("Partie complète")
                Text("Cette partie de touché-coulé a déjà ses deux joueurs.", color = Couleurs.doux)
            }
            vue == null -> {
                Titre("Connexion à la partie…")
                Text("L'organisateur doit garder la partie ouverte sur son appareil.", color = Couleurs.doux)
            }
            else -> Invitation(code)
        }
        Text(
            e.message,
            color = if (e.erreur) Couleurs.danger else Couleurs.doux,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun Pastille(e: EtatSession, nomAdv: String?) {
    val (texte, couleur) = when {
        e.liaison == Liaison.RELIE -> "${nomAdv ?: "Adversaire"} en ligne" to Couleurs.succes
        nomAdv != null -> "${nomAdv} hors ligne : reconnexion…" to Couleurs.orTexte
        else -> "Recherche de l'adversaire…" to Couleurs.doux
    }
    Text("● $texte", color = couleur, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun Invitation(code: String) {
    val presse = LocalClipboardManager.current
    var copie by remember { mutableStateOf(false) }
    Titre("Invitez votre adversaire")
    Text("Il ouvre l'application (« Rejoindre ») ou le site et tape ce code, ou scanne le QR code :", color = Couleurs.doux)
    Card(colors = CardDefaults.cardColors(containerColor = Couleurs.fondClair), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(code, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 6.sp, fontFamily = FontFamily.Monospace)
            Text(lienPartie(code), color = Couleurs.doux, fontSize = 13.sp)
            QrImage(lienPartie(code), "QR code pour rejoindre la partie", Modifier.widthIn(max = 240.dp).fillMaxWidth().padding(top = 8.dp))
            Text("À scanner avec l'appareil photo : il ouvre la partie sur le site.", color = Couleurs.doux, fontSize = 13.sp)
        }
    }
    OutlinedButton(
        onClick = {
            presse.setText(AnnotatedString(lienPartie(code)))
            copie = true
        },
        modifier = Modifier.fillMaxWidth().height(48.dp),
    ) { Text(if (copie) "Lien copié ✓" else "Copier le lien", fontWeight = FontWeight.Bold) }
    Text("Gardez cet écran ouvert : la partie vit sur votre appareil.", color = Couleurs.doux)
}
