package io.github.njko.boardmeeting.partie

import platform.Foundation.NSUserDefaults

private object StockageIos : Stockage {
    private val defauts get() = NSUserDefaults.standardUserDefaults

    override fun lire(cle: String): String? = defauts.stringForKey("board:$cle")

    override fun ecrire(cle: String, valeur: String?) {
        if (valeur == null) defauts.removeObjectForKey("board:$cle") else defauts.setObject(valeur, "board:$cle")
    }
}

actual fun stockageLocal(): Stockage? = StockageIos
