package io.github.njko.boardmeeting

import androidx.compose.ui.window.ComposeUIViewController
import io.github.njko.boardmeeting.ui.App

/** Point d'entrée de l'application iOS (à appeler depuis le projet Xcode `iosApp`). */
fun MainViewController() = ComposeUIViewController { App() }
