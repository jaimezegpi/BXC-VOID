package com.bxc.voidline.nav

object Routes {
    const val HOME = "home"
    const val PROJECTS = "projects"
    const val CAMERA = "camera?overlay={overlay}"
    fun camera(overlay: String = "none") = "camera?overlay=$overlay"
    const val GALLERY = "gallery"
    const val RESULT = "result/{id}"
    fun result(id: String) = "result/$id"
    const val AI_STUDIO = "ai_studio?asset={asset}"
    fun aiStudio(asset: String = "") = "ai_studio?asset=$asset"
    const val AI_HUB = "ai_hub"
    const val CINEMA = "cinema"
    const val DIRECTOR = "director"
    const val LIBRARY = "library"
    const val ASSET = "asset/{id}"
    fun asset(id: String) = "asset/$id"
    const val MODULES = "modules"
    const val PLUGIN = "plugin/{id}"
    fun plugin(id: String) = "plugin/$id"
    const val REPO = "repo/{id}"
    fun repo(id: String) = "repo/$id"
    const val CLOUD = "cloud"
    const val CLOUD_SETUP = "cloud_setup/{id}"
    fun cloudSetup(id: String) = "cloud_setup/$id"
    const val SETTINGS = "settings"
    const val UPDATES = "updates"
    const val INDEX = "index"
}

/** Map of VOIDLINE reference IDs to prototype routes. */
data class ScreenRef(val id: String, val name: String, val route: String)

val SCREEN_INDEX = listOf(
    ScreenRef("01", "HOME", Routes.HOME),
    ScreenRef("02", "PROJECTS", Routes.PROJECTS),
    ScreenRef("03", "CAMERA_LIVE", Routes.camera()),
    ScreenRef("04", "CAMERA_LENS_LAB_SIMPLE", Routes.camera("lens_simple")),
    ScreenRef("05", "CAMERA_LENS_LAB_COMPOSITE", Routes.camera("lens_composite")),
    ScreenRef("06", "CAMERA_QUICK_CONTROLS", Routes.camera("quick")),
    ScreenRef("07", "CAMERA_GALLERY", Routes.GALLERY),
    ScreenRef("08", "AI_STUDIO", Routes.aiStudio()),
    ScreenRef("08B", "AI_HUB_PROVIDERS", Routes.AI_HUB),
    ScreenRef("09", "DIRECTOR", Routes.DIRECTOR),
    ScreenRef("10", "LIBRARY", Routes.LIBRARY),
    ScreenRef("11", "MODULES_PLUGIN_HUB", Routes.MODULES),
    ScreenRef("12", "CLOUD_SYNC", Routes.CLOUD),
    ScreenRef("13", "SETTINGS", Routes.SETTINGS),
    ScreenRef("14", "CAPTURE_RESULT", Routes.result("a-1")),
    ScreenRef("15", "CINEMA_ENGINE", Routes.CINEMA),
    ScreenRef("16", "UPDATE_CENTER", Routes.UPDATES),
    ScreenRef("17", "CLOUD_PROVIDER_SETUP_AND_RESTORE", Routes.cloudSetup("gdrive")),
    ScreenRef("18", "PLUGIN_REPOSITORY_DETAIL", Routes.repo("r-com")),
)
