package io.github.njko.boardmeeting

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.njko.boardmeeting.ui.App

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Board Meeting",
        state = rememberWindowState(width = 480.dp, height = 860.dp),
    ) {
        App()
    }
}
