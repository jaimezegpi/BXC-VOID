package com.bxc.voidline.data.model

/** Placeholder art used by the prototype instead of real media. */
enum class ArtKind { MOUNTAIN, PLANET, CITY, FIGURE, LAKE, NIGHT, PORTRAIT, DESERT }

enum class AssetType { PHOTO, VIDEO }

enum class AssetOrigin { CAPTURE, IMPORT, AI_DERIVED }

data class Project(
    val id: String,
    val name: String,
    val purpose: String,
    val aesthetic: String,
    val genre: String,
    val notes: String,
    val art: ArtKind,
    val directorPresetId: String? = null,
    val aiProfile: String? = null,
)

/** Workspace context: either the free space or a project. */
sealed interface WorkContext {
    val label: String

    data object FreeSpace : WorkContext {
        override val label = "Espacio Libre"
    }

    data class InProject(val project: Project) : WorkContext {
        override val label get() = project.name
    }
}

data class AssetVersion(
    val id: String,
    val label: String,
    val origin: AssetOrigin,
    val parentVersionId: String?,
    val profile: String? = null,
    val provider: String? = null,
    val model: String? = null,
    val params: Map<String, String> = emptyMap(),
    val createdAt: String,
    /** Content URI of the real image for this version, when one exists. */
    val uri: String? = null,
)

data class Asset(
    val id: String,
    val projectId: String?,
    val title: String,
    val type: AssetType,
    val art: ArtKind,
    val resolution: String,
    val format: String,
    val location: String,
    val createdAt: String,
    val favorite: Boolean = false,
    val versions: List<AssetVersion>,
    /** True when the asset is sample data, not a real file. */
    val isMock: Boolean = true,
    /** Content URI of a real capture, when one exists. */
    val uri: String? = null,
) {
    val original: AssetVersion get() = versions.first()
    val derivedCount: Int get() = versions.size - 1
}

enum class LensClass { SIMPLE, COMPOSITE }

/** Capability states required by the spec for Lens Lab profiles. */
enum class LensCapability(val label: String) {
    LIVE("LIVE"),
    LIVE_PREVIEW("LIVE PREVIEW"),
    POST_PROCESS("POST PROCESS"),
}

data class LensProfile(
    val id: String,
    val name: String,
    val lensClass: LensClass,
    val capability: LensCapability,
    val description: String,
    /** True only when it maps to a real physical camera/lens on the device. */
    val physical: Boolean = false,
    val requiresCloud: Boolean = false,
    /** Live digital look applied over the viewfinder. */
    val look: LookParams? = null,
    /** Plugin that contributed this profile, if any. */
    val pluginId: String? = null,
)

/** Declarative look: no code, only parameters. */
data class LookParams(
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val soften: Float = 0f,
    val letterbox: Boolean = false,
    /** ARGB hex like "#20FF8800" or null. */
    val tint: String? = null,
)

enum class CinemaCategory(val label: String) {
    ERA("ERA / FILM LOOK"),
    CAMERA("CAMERA CHARACTER"),
    GENRE("GENRE / MOOD"),
    LIGHT("LIGHT & COLOR"),
    REFERENCE("REFERENCE"),
}

data class CinemaProfile(
    val id: String,
    val category: CinemaCategory,
    val name: String,
    val description: String,
    val art: ArtKind,
)

enum class CinemaJobState { IMPORT_EMPTY, VIDEO_SELECTED, PREVIEW_PROCESSING, PREVIEW_READY, RENDERING, DONE, FAILED, CANCELLED }

data class DirectorPreset(
    val id: String,
    val name: String,
    val sceneType: String,
    val mood: String,
    val framing: String,
    val light: String,
    val fps: Int,
    val exposure: String,
    val whiteBalance: String,
    val movement: String,
)

enum class PluginCategory(val label: String) {
    LENS_PROFILES("Lens Profiles"),
    AI_TOOLS("AI Tools"),
    EFFECTS("Effects"),
    CREATIVE_PACKS("Creative Packs"),
    EXPORT("Export"),
    AUTOMATION("Automation"),
}

enum class PluginTrust { OFFICIAL, COMMUNITY, CUSTOM }

data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val category: PluginCategory,
    val description: String,
    val minAppVersion: String,
    val permissions: List<String>,
    val dependencies: List<String>,
    val sha256: String,
    val repositoryId: String,
    val trust: PluginTrust,
    /** Declarative plugins are data/API only; native ones need review. */
    val declarative: Boolean = true,
    /** Absolute URL of the declarative package (JSON). Null for sample data. */
    val packageUrl: String? = null,
)

data class InstalledPlugin(
    val manifest: PluginManifest,
    val enabled: Boolean,
    val previousVersion: String? = null,
)

data class PluginRepository(
    val id: String,
    val name: String,
    val url: String,
    val type: String,
    val trust: PluginTrust,
    val lastSync: String,
    val signed: Boolean,
    /** Path of the catalog inside the repo. */
    val catalogPath: String = "bxc-plugins.json",
    /** True for sample repositories that are never fetched. */
    val isMock: Boolean = true,
)

enum class ConnectorStatus(val label: String) {
    CONNECTED("CONECTADO"),
    NOT_CONFIGURED("SIN CONFIGURAR"),
    PENDING("PENDIENTE"),
    ERROR("ERROR"),
}

data class CloudConnector(
    val id: String,
    val name: String,
    val auth: String,
    val status: ConnectorStatus,
    val enabled: Boolean,
)

enum class UpdateState(val label: String) {
    CHECKING("CHECKING"),
    UP_TO_DATE("UP TO DATE"),
    UPDATE_AVAILABLE("UPDATE AVAILABLE"),
    DOWNLOADING("DOWNLOADING"),
    VERIFYING("VERIFYING"),
    READY_TO_INSTALL("READY TO INSTALL"),
    INSTALLING("INSTALLING"),
    FAILED("FAILED"),
    ROLLBACK_AVAILABLE("ROLLBACK AVAILABLE"),
}

data class UpdateSource(
    val id: String,
    val repositoryUrl: String,
    val sourceType: String,
    val branchOrTag: String,
    val channel: String,
    val enabled: Boolean,
)

data class UpdateRelease(
    val version: String,
    val tag: String,
    val changelog: List<String>,
    val sizeMb: Double,
    val sha256: String,
    val minimumVersion: String,
    val platform: String,
    val publishedAt: String,
)
