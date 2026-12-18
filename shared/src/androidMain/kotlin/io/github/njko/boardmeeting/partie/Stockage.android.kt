package io.github.njko.boardmeeting.partie

import io.github.njko.boardmeeting.reseau.ReseauAndroid
import java.io.File

actual fun stockageLocal(): Stockage? = ReseauAndroid.contexte?.let { StockageFichiers(File(it.filesDir, "parties")) }
