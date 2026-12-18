package io.github.njko.boardmeeting.partie

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault

@OptIn(ExperimentalForeignApi::class)
actual fun octetsAleatoires(nombre: Int): ByteArray {
    val octets = ByteArray(nombre)
    if (nombre == 0) return octets
    val statut = octets.usePinned { SecRandomCopyBytes(kSecRandomDefault, nombre.convert(), it.addressOf(0)) }
    check(statut == errSecSuccess) { "SecRandomCopyBytes a échoué ($statut)" }
    return octets
}
