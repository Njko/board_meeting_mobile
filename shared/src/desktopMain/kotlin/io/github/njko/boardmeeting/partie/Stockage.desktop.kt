package io.github.njko.boardmeeting.partie

import java.io.File

actual fun stockageLocal(): Stockage? = StockageFichiers(File(System.getProperty("user.home"), ".board_meeting"))
