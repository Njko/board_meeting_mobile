package io.github.njko.boardmeeting.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.njko.boardmeeting.ui.bataille.OrganiserEcran
import io.github.njko.boardmeeting.ui.bataille.PlacementEcran
import io.github.njko.boardmeeting.ui.bataille.ReglesBatailleEcran
import io.github.njko.boardmeeting.ui.bataille.RejoindreEcran
import io.github.njko.boardmeeting.ui.bataille.Sessions
import io.github.njko.boardmeeting.ui.bataille.TableEcran
import kotlinx.serialization.Serializable

@Serializable
data object RouteAccueil

@Serializable
data object RouteReglesBataille

@Serializable
data object RoutePlacementBataille

@Serializable
data object RouteOrganiserBataille

@Serializable
data object RouteRejoindreBataille

@Serializable
data class RouteTableBataille(val code: String)

/** Application commune à Android, iOS et ordinateur. */
@Composable
fun App() {
    BoardMeetingTheme {
        val navigation = rememberNavController()
        NavHost(navController = navigation, startDestination = RouteAccueil) {
            composable<RouteAccueil> {
                AccueilEcran(
                    ouvrirRegles = { navigation.navigate(RouteReglesBataille) },
                    entrainementBataille = { navigation.navigate(RoutePlacementBataille) },
                    organiser = { navigation.navigate(RouteOrganiserBataille) },
                    rejoindre = { navigation.navigate(RouteRejoindreBataille) },
                    enCours = Sessions.enCours(),
                    reprendre = { code -> navigation.navigate(RouteTableBataille(code)) },
                )
            }
            composable<RouteReglesBataille> {
                ReglesBatailleEcran(retour = { navigation.popBackStack() })
            }
            composable<RoutePlacementBataille> {
                PlacementEcran(retour = { navigation.popBackStack() })
            }
            composable<RouteOrganiserBataille> {
                OrganiserEcran(
                    retour = { navigation.popBackStack() },
                    ouvrirTable = { code -> navigation.navigate(RouteTableBataille(code)) { popUpTo(RouteAccueil) } },
                )
            }
            composable<RouteRejoindreBataille> {
                RejoindreEcran(
                    retour = { navigation.popBackStack() },
                    ouvrirTable = { code -> navigation.navigate(RouteTableBataille(code)) { popUpTo(RouteAccueil) } },
                )
            }
            composable<RouteTableBataille> { entree ->
                TableEcran(code = entree.toRoute<RouteTableBataille>().code, retour = { navigation.popBackStack() })
            }
        }
    }
}
