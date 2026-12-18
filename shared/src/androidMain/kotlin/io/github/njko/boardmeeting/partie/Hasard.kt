package io.github.njko.boardmeeting.partie

import java.security.SecureRandom

private val generateur = SecureRandom()

actual fun octetsAleatoires(nombre: Int): ByteArray = ByteArray(nombre).also(generateur::nextBytes)
