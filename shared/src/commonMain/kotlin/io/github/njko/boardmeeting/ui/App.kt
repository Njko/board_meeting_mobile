package io.github.njko.boardmeeting.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.njko.boardmeeting.ui.bataille.PlacementEcran
import io.github.njko.boardmeeting.ui.bataille.ReglesBatailleEcran
import kotlinx.serialization.Serializable

@Serializable
data object RouteAccueil

@Serializable
data object RouteReglesBataille

@Serializable
data object RoutePlacementBataille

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
                )
            }
            composable<RouteReglesBataille> {
                ReglesBatailleEcran(retour = { navigation.popBackStack() })
            }
            composable<RoutePlacementBataille> {
                PlacementEcran(retour = { navigation.popBackStack() })
            }
        }
    }
}
