package com.bxc.voidline.nav

import androidx.compose.foundation.layout.safeDrawingPadding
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

/** Keeps a screen clear of system bars and display cutouts. */
@Composable
private fun Safe(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.safeDrawingPadding()) { content() }
}

@Composable
fun BxcNavHost(nav: NavHostController = rememberNavController(), app: AppState = remember { AppState() }) {
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }

    NavHost(nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { Safe { HomeScreen(app, go) } }
        composable(Routes.PROJECTS) { Safe { ProjectsScreen(app, go, back) } }
        composable(Routes.CAMERA, arguments = listOf(navArgument("overlay") { type = NavType.StringType; defaultValue = "none" })) {
            CameraScreen(app, it.arguments?.getString("overlay") ?: "none", go, back)
        }
        composable(Routes.GALLERY) { Safe { GalleryScreen(app, go, back) } }
        composable(Routes.RESULT) { Safe { CaptureResultScreen(app, it.arguments?.getString("id").orEmpty(), go, back) } }
        composable(Routes.AI_STUDIO, arguments = listOf(navArgument("asset") { type = NavType.StringType; defaultValue = "" })) {
            Safe { AiStudioScreen(app, it.arguments?.getString("asset").orEmpty(), go, back) }
        }
        composable(Routes.AI_HUB) { Safe { AiHubScreen(app, back) } }
        composable(Routes.CINEMA) { Safe { CinemaScreen(app, go, back) } }
        composable(Routes.DIRECTOR) { Safe { DirectorScreen(app, go, back) } }
        composable(Routes.LIBRARY) { Safe { LibraryScreen(app, go, back) } }
        composable(Routes.ASSET) { Safe { AssetDetailScreen(app, it.arguments?.getString("id").orEmpty(), go, back) } }
        composable(Routes.MODULES) { Safe { ModulesScreen(app, go, back) } }
        composable(Routes.PLUGIN) { Safe { PluginDetailScreen(app, it.arguments?.getString("id").orEmpty(), go, back) } }
        composable(Routes.REPO) { Safe { RepoDetailScreen(app, it.arguments?.getString("id").orEmpty(), go, back) } }
        composable(Routes.CLOUD) { Safe { CloudScreen(app, go, back) } }
        composable(Routes.CLOUD_SETUP) { Safe { CloudSetupScreen(app, it.arguments?.getString("id").orEmpty(), back) } }
        composable(Routes.SETTINGS) { Safe { SettingsScreen(app, go, back) } }
        composable(Routes.UPDATES) { Safe { UpdateCenterScreen(app, back) } }
        composable(Routes.INDEX) { Safe { ScreenIndexScreen(go, back) } }
    }
}
