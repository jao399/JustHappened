package com.example.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.JustHappenedViewModel
import com.example.ui.screens.*

@Composable
fun JustHappenedNavGraph(
    viewModel: JustHappenedViewModel,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    startDestination: String = "splash"
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable("splash") {
            SplashScreen(viewModel = viewModel) { destination ->
                navController.navigate(destination) {
                    popUpTo("splash") { inclusive = true }
                }
            }
        }
        composable("onboarding") {
            OnboardingScreen(viewModel = viewModel) {
                navController.navigate("home") {
                    popUpTo("onboarding") { inclusive = true }
                }
            }
        }
        composable("home") {
            HomeScreen(
                viewModel = viewModel,
                onNavigateToExplanation = { navController.navigate("explanation") },
                onNavigateToTimeline = { navController.navigate("timeline") },
                onNavigateToInsights = { navController.navigate("insights") },
                onNavigateToSettings = { navController.navigate("settings") }
            )
        }
        composable("explanation") {
            ExplanationScreen(viewModel = viewModel) {
                navController.navigateUp()
            }
        }
        composable("timeline") {
            TimelineScreen(viewModel = viewModel) {
                navController.navigateUp()
            }
        }
        composable("insights") {
            InsightsScreen(viewModel = viewModel) {
                navController.navigateUp()
            }
        }
        composable("settings") {
            SettingsScreen(viewModel = viewModel) {
                navController.navigateUp()
            }
        }
    }
}
