package io.github.njko.boardmeeting.jeux

/** Un jeu de la collection, tel qu'il apparaît sur l'accueil. */
data class Jeu(
    val id: String,
    val nom: String,
    val description: String,
    val joueurs: String,
    val disponible: Boolean,
)

/**
 * Jeux proposés, dans l'ordre de l'accueil. On suit le catalogue du site board_meeting : chaque jeu
 * y est réimplémenté pour l'application (voir docs/suivi-board-meeting.md).
 */
object Catalogue {
    val BATAILLE = Jeu(
        id = "bataille",
        nom = "Touché-coulé",
        description = "La bataille navale : placez votre flotte en secret, puis tirez chacun votre tour.",
        joueurs = "2 joueurs",
        disponible = true,
    )

    val JEUX: List<Jeu> = listOf(BATAILLE)
}
