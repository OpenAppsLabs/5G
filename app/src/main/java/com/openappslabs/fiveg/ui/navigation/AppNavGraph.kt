package com.openappslabs.fiveg.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.openappslabs.fiveg.ui.screens.aboutscreen.AboutScreen
import com.openappslabs.fiveg.ui.screens.homescreen.HomeScreen
import com.openappslabs.fiveg.ui.screens.settingsscreen.SettingsScreen
import com.openappslabs.fiveg.ui.screens.shizukuscreen.ShizukuScreen

@Composable
fun AppNavGraph(
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Home,
        enterTransition = Navimation.enterTransition,
        exitTransition = Navimation.exitTransition,
        popEnterTransition = Navimation.popEnterTransition,
        popExitTransition = Navimation.popExitTransition,
    ) {
        composable<Screen.Home> { backStackEntry ->
            HomeScreen(
                onSettingsClick = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(Screen.Settings)
                    }
                },
                onSetupShizukuClick = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(Screen.Shizuku)
                    }
                },
            )
        }

        composable<Screen.Settings> { backStackEntry ->
            SettingsScreen(
                onBackClick = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.popBackStack()
                    }
                },
                onSetupShizukuClick = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(Screen.Shizuku)
                    }
                },
                onAboutClick = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(Screen.About)
                    }
                },
            )
        }

        composable<Screen.Shizuku> { backStackEntry ->
            ShizukuScreen(
                onBackClick = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.popBackStack()
                    }
                },
            )
        }

        composable<Screen.About> { backStackEntry ->
            AboutScreen(
                onBackClick = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.popBackStack()
                    }
                },
            )
        }
    }
}
