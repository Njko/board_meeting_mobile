package io.github.njko.boardmeeting

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import io.github.njko.boardmeeting.reseau.ReseauAndroid
import io.github.njko.boardmeeting.ui.bataille.Sessions
import kotlinx.coroutines.launch
import io.github.njko.boardmeeting.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Thème clair uniquement, comme le site : icônes sombres sur les barres système.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        ReseauAndroid.initialiser(this)
        setContent { App() }
        // Partie ouverte (ou rouverte au lancement) : on garde la liaison en arrière-plan.
        lifecycleScope.launch {
            Sessions.ouverte.collect { code ->
                PartieEnCours.suivre(this@MainActivity, code)
                // Sans cette autorisation le service tourne quand même, mais sa notification reste cachée.
                if (code != null && Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
                }
            }
        }
    }
}
