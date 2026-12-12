package com.bxc.voidline.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bxc.voidline.AppState
import com.bxc.voidline.feature.ai.AiHubScreen
import com.bxc.voidline.feature.ai.AiStudioScreen
import com.bxc.voidline.feature.camera.CameraScreen
import com.bxc.voidline.feature.camera.GalleryScreen
import com.bxc.voidline.feature.capture.CaptureResultScreen
import com.bxc.voidline.feature.cinema.CinemaScreen
import com.bxc.voidline.feature.cloud.CloudScreen
import com.bxc.voidline.feature.cloud.CloudSetupScreen
import com.bxc.voidline.feature.director.DirectorScreen
import com.bxc.voidline.feature.home.HomeScreen
import com.bxc.voidline.feature.index.ScreenIndexScreen
import com.bxc.voidline.feature.library.AssetDetailScreen
import com.bxc.voidline.feature.library.LibraryScreen
import com.bxc.voidline.feature.modules.ModulesScreen
import com.bxc.voidline.feature.modules.PluginDetailScreen
import com.bxc.voidline.feature.modules.RepoDetailScreen
import com.bxc.voidline.feature.projects.ProjectsScreen
import com.bxc.voidline.feature.settings.SettingsScreen
import com.bxc.voidline.feature.settings.UpdateCenterScreen

@Composable
fun BxcNavHost(nav: NavHostController = rememberNavController(), app: AppState = remember { AppState() }) {
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }

    NavHost(nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(app, go) }
        composable(Routes.PROJECTS) { ProjectsScreen(app, go, back) }
        composable(Routes.CAMERA, arguments = listOf(navArgument("overlay") { type = NavType.StringType; defaultValue = "none" })) {
            CameraScreen(app, it.arguments?.getString("overlay") ?: "none", go, back)
        }
        composable(Routes.GALLERY) { GalleryScreen(app, go, back) }
        composable(Routes.RESULT) { CaptureResultScreen(app, it.arguments?.getString("id").orEmpty(), go, back) }
        composable(Routes.AI_STUDIO, arguments = listOf(navArgument("asset") { type = NavType.StringType; defaultValue = "" })) {
            AiStudioScreen(app, it.arguments?.getString("asset").orEmpty(), go, back)
        }
        composable(Routes.AI_HUB) { AiHubScreen(app, back) }
        composable(Routes.CINEMA) { CinemaScreen(app, go, back) }
        composable(Routes.DIRECTOR) { DirectorScreen(app, go, back) }
        composable(Routes.LIBRARY) { LibraryScreen(app, go, back) }
        composable(Routes.ASSET) { AssetDetailScreen(app, it.arguments?.getString("id").orEmpty(), go, back) }
        composable(Routes.MODULES) { ModulesScreen(app, go, back) }
        composable(Routes.PLUGIN) { PluginDetailScreen(app, it.arguments?.getString("id").orEmpty(), go, back) }
        composable(Routes.REPO) { RepoDetailScreen(app, it.arguments?.getString("id").orEmpty(), go, back) }
        composable(Routes.CLOUD) { CloudScreen(app, go, back) }
        composable(Routes.CLOUD_SETUP) { CloudSetupScreen(app, it.arguments?.getString("id").orEmpty(), back) }
        composable(Routes.SETTINGS) { SettingsScreen(app, go, back) }
        composable(Routes.UPDATES) { UpdateCenterScreen(app, back) }
        composable(Routes.INDEX) { ScreenIndexScreen(go, back) }
    }
}
