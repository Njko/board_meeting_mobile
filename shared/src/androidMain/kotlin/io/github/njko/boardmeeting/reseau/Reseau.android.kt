package io.github.njko.boardmeeting.reseau

import android.content.Context
import android.util.Log
import io.github.njko.boardmeeting.liaison.CryptoJvm
import io.github.njko.boardmeeting.liaison.PlateformeLiaison
import io.github.njko.boardmeeting.liaison.PrisesOkHttp
import io.github.njko.boardmeeting.liaison.RtcAndroid
import io.github.njko.boardmeeting.liaison.TurnMetered

/** À appeler au lancement de l'application (MainActivity) : WebRTC et le stockage des parties ont besoin du contexte. */
object ReseauAndroid {
    internal var contexte: Context? = null

    fun initialiser(contexte: Context) {
        this.contexte = contexte.applicationContext
    }
}

actual fun plateformeLiaison(): PlateformeLiaison? {
    val contexte = ReseauAndroid.contexte ?: return null
    return PlateformeLiaison(CryptoJvm, PrisesOkHttp, RtcAndroid(contexte), TurnMetered::serveurs, journal = { Log.i("Liaison", it) })
}
