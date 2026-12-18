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
        return creer()?.also { parCode[code] = it }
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

/** La table de jeu, pour l'organisateur comme pour l'invité. */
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
    var visee by remember { mutableStateOf<Int?>(null) }
    val vue = e.vue
    val adv = e.role.adversaire
    val nomAdv = vue?.prenom(adv)
    val aMoi = vue != null && vue.phase == Phase.COMBAT && Table.aQui(vue) == e.role && e.camp.tir == null
    val dejaVisee: (Int) -> Boolean = { c -> vue == null || e.camp.tir?.case == c || Table.tirsDe(vue.tirs, e.role).any { it.case == c } }
    val viseeValide = visee?.takeIf { !dejaVisee(it) }
    val haptique = LocalHapticFeedback.current
    val feu: (Int) -> Unit = { c ->
        haptique.performHapticFeedback(HapticFeedbackType.Confirm)
        session.tirer(c)
        visee = null
    }
    // Toucher une case la vise ; toucher à nouveau la case visée tire. Une case déjà visée est refusée.
    val toucherCase: (Int) -> Unit = { n ->
        when {
            !aMoi -> {}
            dejaVisee(n) -> haptique.performHapticFeedback(HapticFeedbackType.Reject)
            n == viseeValide -> feu(n)
            else -> {
                visee = n
                haptique.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }
    }
    // Lâcher après avoir glissé vise la case, sans jamais tirer.
    val glisserVers: (Int) -> Unit = { n ->
        if (dejaVisee(n)) haptique.performHapticFeedback(HapticFeedbackType.Reject) else visee = n
    }

    Ecran(
        titre = "Touché-coulé",
        retour = retour,
        basDePage = {
            val bouton: (@Composable () -> Unit)? = when {
                vue == null -> null
                vue.phase == Phase.PLACEMENT && e.camp.flotte == null -> {
                    {
                        val r = e.placement.restants
                        Button(onClick = session::valider, enabled = e.placement.complet, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Text(if (e.placement.complet) "Valider ma flotte" else "Encore $r navire${if (r > 1) "s" else ""} à placer", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                    }
                }
                vue.phase == Phase.COMBAT -> {
                    {
                        Button(
                            onClick = { viseeValide?.let(feu) },
                            enabled = aMoi && viseeValide != null,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        ) {
                            Text(
                                when {
                                    !aMoi -> if (e.camp.tir != null || Table.tirEnAttente(vue.tirs)?.par == e.role) "Tir envoyé…" else "${nomAdv ?: "L'adversaire"} vise…"
                                    viseeValide == null -> "À vous : visez une case"
                                    else -> "Feu sur ${Bataille.nomCase(viseeValide)} !"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                            )
                        }
                    }
                }
                vue.phase == Phase.FIN && e.role == Role.HOTE -> {
                    { Button(onClick = session::revanche, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Revanche", fontWeight = FontWeight.Bold, fontSize = 17.sp) } }
                }
                else -> null
            }
            if (bouton != null) {
                Box(Modifier.fillMaxWidth().background(Couleurs.fond).navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) { bouton() }
            }
        },
    ) {
        Surtitre("Partie $code${vue?.let { " · manche ${it.manche}" } ?: ""}")
        Pastille(e, nomAdv)
        when {
            e.liaison == Liaison.PLEIN && vue == null -> {
                Titre("Partie complète")
                Text("Cette partie de touché-coulé a déjà ses deux joueurs.", color = Couleurs.doux)
            }
            vue == null -> {
                Titre("Connexion à la partie…")
                Text("L'organisateur doit garder la partie ouverte sur son appareil.", color = Couleurs.doux)
            }
            vue.phase == Phase.ATTENTE -> Invitation(code)
            vue.phase == Phase.PLACEMENT && e.camp.flotte == null -> {
                Titre("Placez votre flotte")
                PanneauPlacement(e.placement) { session.placer(it) }
                RappelRegles(vue.regles)
            }
            vue.phase == Phase.PLACEMENT -> {
                val pret = vue.empreintes.containsKey(adv)
                Titre("Flotte prête")
                Text(if (pret) "${nomAdv ?: "Votre adversaire"} est prêt·e." else "${nomAdv ?: "Votre adversaire"} place sa flotte…", fontWeight = FontWeight.Bold)
                Text(
                    if (vue.empreintes.containsKey(e.role)) "Votre flotte est enregistrée : la bataille commence dès que les deux flottes sont prêtes." else "Envoi de votre flotte…",
                    color = Couleurs.doux,
                )
                Plateau({ caseFlotte(it, e.camp.flotte!!, emptyList(), null) }, jouable = false, toucher = {})
            }
            else -> Combat(e, nomAdv ?: "Adversaire", visee = viseeValide, aMoi = aMoi, toucher = toucherCase, glisser = glisserVers)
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

@Composable
private fun RappelRegles(r: Regles) {
    val lignes = buildList {
        add("Grille 10 × 10, cinq navires.")
        add(if (r.ecart) "Navires espacés : ils ne se touchent pas, même en diagonale." else "Les navires peuvent se toucher.")
        add(if (r.rejouer) "Un tir réussi donne un nouveau tir." else "Un tir par tour.")
    }
    Text(lignes.joinToString(" "), color = Couleurs.doux, fontSize = 14.sp)
}

@Composable
private fun Combat(e: EtatSession, nomAdv: String, visee: Int?, aMoi: Boolean, toucher: (Int) -> Unit, glisser: (Int) -> Unit) {
    val vue = e.vue!!
    val role = e.role
    val mesTirs = Table.tirsDe(vue.tirs, role)
    val recus = Table.tirsDe(vue.tirs, role.adversaire)
    val dernier = vue.tirs.lastOrNull { it.resultat != null }
    val flotteAdv = if (vue.phase == Phase.FIN) {
        if (role == Role.INVITE) vue.devoileHote?.flotte else e.flotteInvite
    } else {
        null
    }

    if (vue.phase == Phase.FIN) {
        val gagne = vue.gagnant == role
        Titre(if (gagne) "Victoire !" else "Défaite")
        Card(colors = CardDefaults.cardColors(containerColor = Couleurs.fondClair), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (gagne) "🏆 Vous avez coulé toute la flotte !" else "⚓ $nomAdv a coulé votre flotte.", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Score(e, nomAdv)
                if (vue.anomalie) Text("Manche arrêtée : des réponses impossibles ont été données.", color = Couleurs.danger)
                val v = e.camp.verifAdv
                when {
                    v == null -> Text("En attente de la flotte de $nomAdv pour vérifier ses réponses…", color = Couleurs.doux)
                    v.ok -> Text("✓ Flotte de $nomAdv vérifiée : toutes ses réponses étaient justes.", color = Couleurs.succes)
                    else -> Text("✕ Tricherie détectée chez $nomAdv : ${v.raison ?: "flotte non conforme"}", color = Couleurs.danger)
                }
                if (role == Role.INVITE) Text("$nomAdv peut lancer une revanche.", color = Couleurs.doux)
            }
        }
    } else {
        val texteDernier = dernier?.let {
            val qui = if (it.par == role) "Vous tirez" else "$nomAdv tire"
            val res = it.resultat!!.libelle + if (it.resultat == Resultat.COULE) " (${Bataille.NAVIRES[it.navire]?.nom?.lowercase() ?: ""})" else ""
            "$qui en ${Bataille.nomCase(it.case)} : $res${if (it.resultat == Resultat.EAU) "." else " !"}"
        } ?: "Premier tir : ${vue.premier?.let { if (it == role) "vous" else nomAdv } ?: "?"}."
        Text(texteDernier, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }

    Text("Mes tirs sur $nomAdv", fontWeight = FontWeight.Bold)
    if (aMoi) {
        Text(
            if (visee == null) "Glissez le doigt sur la grille pour viser." else "Touchez encore ${Bataille.nomCase(visee)} pour tirer, ou glissez pour changer de cible.",
            color = Couleurs.doux,
            fontSize = 14.sp,
        )
    }
    Plateau(
        case = { caseTir(it, mesTirs, e.camp.tir?.case, flotteAdv, dernier?.takeIf { d -> d.par == role }?.case, visee) },
        jouable = aMoi,
        toucher = toucher,
        cerclee = aMoi,
        mire = Mire(visee, glisser),
    )
    ListeNavires(coules(mesTirs), "Navires de $nomAdv")
    Text("Ma flotte", fontWeight = FontWeight.Bold)
    Plateau({ caseFlotte(it, e.camp.flotte.orEmpty(), recus, dernier?.takeIf { d -> d.par != role }?.case) }, jouable = false, toucher = {})
    ListeNavires(coules(recus), "Mes navires")
    if (vue.phase != Phase.FIN) Score(e, nomAdv)
}

@Composable
private fun Score(e: EtatSession, nomAdv: String) {
    val vue = e.vue ?: return
    val moi = vue.prenom(e.role) ?: "Vous"
    Text("$moi ${vue.scores[e.role] ?: 0} – ${vue.scores[e.role.adversaire] ?: 0} $nomAdv", fontWeight = FontWeight.Bold)
}

@Composable
private fun ListeNavires(coules: Set<String>, titre: String) {
    Text(
        "$titre : " + Bataille.FLOTTE.joinToString(" · ") { if (it.id in coules) "${it.nom} (coulé)" else it.nom },
        color = Couleurs.doux,
        fontSize = 13.sp,
        modifier = Modifier.background(Couleurs.creux, RoundedCornerShape(8.dp)).padding(8.dp),
    )
}
