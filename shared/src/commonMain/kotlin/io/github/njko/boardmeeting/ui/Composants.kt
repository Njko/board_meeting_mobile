package io.github.njko.boardmeeting.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Écran standard : barre du haut (avec retour si [retour] est donné) et contenu centré qui défile. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Ecran(
    titre: String,
    retour: (() -> Unit)? = null,
    basDePage: @Composable () -> Unit = {},
    contenu: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(titre, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (retour != null) TextButton(onClick = retour) { Text("‹ Retour") }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = basDePage,
    ) { marges: PaddingValues ->
        Column(
            modifier = Modifier.fillMaxSize().padding(marges).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = contenu,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Petite ligne en capitales vermillon au-dessus d'un titre, comme l'étiquette d'une boîte de jeu. */
@Composable
fun Surtitre(texte: String) {
    Text(
        texte.uppercase(),
        color = Couleurs.accentFort,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        letterSpacing = 1.5.sp,
    )
}

@Composable
fun Titre(texte: String) {
    Text(
        texte,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.semantics { heading() },
    )
}
