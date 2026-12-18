package io.github.njko.boardmeeting.partie

/** Octets tirés au hasard par le générateur cryptographique de la plateforme. */
expect fun octetsAleatoires(nombre: Int): ByteArray

/** Octets en hexadécimal minuscule, comme `toString(16).padStart(2, "0")` côté web. */
fun ByteArray.enHexa(): String = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
