package io.github.njko.boardmeeting.partie

/**
 * Code de partie, prénoms et jetons : même format que `js/partie.js` du projet web, pour qu'une
 * partie puisse un jour réunir un joueur sur le site et un autre sur l'application.
 */
object Partie {
    /** Sans 0/O, 1/I/L : un code se dicte et se tape sans ambiguïté. */
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LONGUEUR_CODE = 6
    const val PRENOM_MAX = 20

    private val JETON = Regex("^[0-9a-f]{24}$")

    /** Nouveau code de partie, tiré au hasard. */
    fun nouveauCode(aleatoire: (Int) -> ByteArray = ::octetsAleatoires): String =
        aleatoire(LONGUEUR_CODE).joinToString("") { ALPHABET[(it.toInt() and 0xff) % ALPHABET.length].toString() }

    /** Code tapé par un joueur, remis en forme ; null s'il n'est pas valide. */
    fun lireCode(saisie: String?): String? {
        val code = (saisie ?: "").uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        if (code.length != LONGUEUR_CODE) return null
        return code.takeIf { c -> c.all { it in ALPHABET } }
    }

    /** Prénom nettoyé (espaces, caractères de balisage, longueur) ; chaîne vide s'il n'en reste rien. */
    fun nettoyerPrenom(saisie: String?): String =
        (saisie ?: "")
            .replace(Regex("[<>\\n\\r\\t|]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(PRENOM_MAX)

    /** Jeton aléatoire d'un appareil : il retrouve sa place après une coupure. */
    fun nouveauJeton(aleatoire: (Int) -> ByteArray = ::octetsAleatoires): String = aleatoire(12).enHexa()

    fun jetonValide(jeton: String?): Boolean = jeton != null && JETON.matches(jeton)
}
