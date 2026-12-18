package io.github.njko.boardmeeting.reseau

import io.github.njko.boardmeeting.liaison.CryptoJvm
import io.github.njko.boardmeeting.liaison.PlateformeLiaison
import io.github.njko.boardmeeting.liaison.PrisesOkHttp
import io.github.njko.boardmeeting.liaison.RtcBureau
import io.github.njko.boardmeeting.liaison.TurnMetered

actual fun plateformeLiaison(): PlateformeLiaison? =
    PlateformeLiaison(CryptoJvm, PrisesOkHttp, RtcBureau, TurnMetered::serveurs, journal = { println("[liaison] $it") })
