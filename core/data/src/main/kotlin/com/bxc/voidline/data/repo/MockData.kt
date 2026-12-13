package com.bxc.voidline.data.repo

import com.bxc.voidline.data.model.*

/** Sample data for the prototype. Everything here is MOCK. */
object MockData {
    const val APP_VERSION = "0.1.6"

    val projects = listOf(
        Project("p-nat", "Naturaleza", "Paisajes y luz natural", "Monocromo alto contraste", "Documental", "Salidas al amanecer", ArtKind.MOUNTAIN, "d-land"),
        Project("p-arq", "Arquitectura", "Geometría urbana", "Líneas limpias", "Urbano", "Buscar simetría", ArtKind.CITY, "d-sym"),
        Project("p-ret", "Retratos", "Personas y carácter", "Luz suave", "Drama", "", ArtKind.PORTRAIT, "d-port", "Cinematic Portrait"),
        Project("p-via", "Viajes", "Bitácora visual", "Natural", "Documental", "", ArtKind.DESERT),
        Project("p-exp", "Experimental", "Pruebas de looks", "Libre", "Sci-fi retro", "", ArtKind.PLANET, null, "Dream Optics"),
        Project("p-cin", "Cine 80's", "Cortos con look de época", "Grano y halation", "Retro", "Probar Cinema Engine", ArtKind.NIGHT),
    )

    private var seq = 0
    private fun asset(project: String?, title: String, type: AssetType, art: ArtKind, date: String, fav: Boolean = false, derived: Int = 0): Asset {
        seq++
        val id = "a-$seq"
        val orig = AssetVersion("$id-v0", "Original", AssetOrigin.CAPTURE, null, createdAt = date)
        val vs = mutableListOf(orig)
        repeat(derived) { i ->
            vs += AssetVersion(
                "$id-v${i + 1}", "v${i + 1} · AI", AssetOrigin.AI_DERIVED, vs.last().id,
                profile = if (i == 0) "Cinematic Portrait" else "Atmosphere",
                provider = if (i == 0) "OpenAI Images" else "Pinokio (local)",
                model = if (i == 0) "gpt-image-1" else "ComfyUI",
                params = mapOf("intensidad" to "70%"), createdAt = date,
            )
        }
        val isVideo = type == AssetType.VIDEO
        return Asset(
            id, project, title, type, art,
            resolution = if (isVideo) "3840×2160 · 30 FPS" else "4000×3000 (12 MP)",
            format = if (isVideo) "MP4 / H.265" else "JPG",
            location = "/DCIM/BXC/", createdAt = date, favorite = fav, versions = vs,
        )
    }

    val assets: List<Asset> = listOf(
        asset("p-nat", "Cordillera al alba", AssetType.PHOTO, ArtKind.MOUNTAIN, "2026-12-10 06:41", fav = true, derived = 2),
        asset("p-nat", "Lago espejo", AssetType.PHOTO, ArtKind.LAKE, "2026-12-10 07:02"),
        asset("p-arq", "Skyline norte", AssetType.PHOTO, ArtKind.CITY, "2026-12-08 19:15", derived = 1),
        asset("p-ret", "Retrato bajo lluvia", AssetType.PHOTO, ArtKind.PORTRAIT, "2026-12-07 17:30", fav = true, derived = 1),
        asset("p-cin", "Explorador", AssetType.VIDEO, ArtKind.FIGURE, "2026-12-06 18:00"),
        asset("p-exp", "Órbita", AssetType.PHOTO, ArtKind.PLANET, "2026-12-05 23:10"),
        asset(null, "Dunas", AssetType.PHOTO, ArtKind.DESERT, "2026-12-04 16:20"),
        asset(null, "Ciudad nocturna", AssetType.VIDEO, ArtKind.NIGHT, "2026-12-03 22:45", fav = true),
    )

    val simpleLenses = listOf(
        LensProfile("l-24", "24 mm", LensClass.SIMPLE, LensCapability.LIVE, "Gran angular. Cámara física ultra wide si existe.", physical = true),
        LensProfile("l-35", "35 mm", LensClass.SIMPLE, LensCapability.LIVE, "Perspectiva natural. Recorte digital del sensor principal."),
        LensProfile("l-50", "50 mm", LensClass.SIMPLE, LensCapability.LIVE, "Normal. Recorte digital."),
        LensProfile("l-85", "85 mm", LensClass.SIMPLE, LensCapability.LIVE, "Retrato. Teleobjetivo físico si existe.", physical = true),
        LensProfile("l-ana", "Anamórfico", LensClass.SIMPLE, LensCapability.LIVE, "Look anamórfico simulado: flares horizontales y bokeh ovalado.", look = LookParams(vignette = 0.6f, letterbox = true)),
        LensProfile("l-vin", "Vintage", LensClass.SIMPLE, LensCapability.LIVE, "Contraste suave, viñeta y aberración.", look = LookParams(vignette = 0.75f, grain = 0.12f)),
        LensProfile("l-film", "Film", LensClass.SIMPLE, LensCapability.LIVE, "Grano y curva de película.", look = LookParams(vignette = 0.5f, grain = 0.15f)),
        LensProfile("l-soft", "Soft", LensClass.SIMPLE, LensCapability.LIVE, "Difusión suave en altas luces.", look = LookParams(vignette = 0.4f, soften = 0.06f)),
    )

    val compositeLenses = listOf(
        LensProfile("c-port", "Cinematic Portrait", LensClass.COMPOSITE, LensCapability.LIVE_PREVIEW, "Retrato con fondo desenfocado y luz suave. Local en el equipo; con IA si hay proveedor y consentimiento.", requiresCloud = true),
        LensProfile("c-ana", "Virtual Anamorphic", LensClass.COMPOSITE, LensCapability.LIVE_PREVIEW, "Formato 2.39:1, flares horizontales y desenfoque leve. Local en el equipo."),
        LensProfile("c-dream", "Dream Optics", LensClass.COMPOSITE, LensCapability.POST_PROCESS, "Brillo en altas luces, halation y bruma suave. Local; con IA si está disponible.", requiresCloud = true),
        LensProfile("c-bokeh", "AI Bokeh", LensClass.COMPOSITE, LensCapability.LIVE_PREVIEW, "Desenfoque fuera de un área central de foco. Local en el equipo (sin mapa de profundidad real)."),
        LensProfile("c-relight", "Cinematic Relight", LensClass.COMPOSITE, LensCapability.POST_PROCESS, "Luz cálida y contraste de cine. Local; reiluminación real con IA si está disponible.", requiresCloud = true),
        LensProfile("c-atmo", "Atmosphere", LensClass.COMPOSITE, LensCapability.POST_PROCESS, "Bruma atmosférica desde abajo, contraste suave. Local en el equipo."),
        LensProfile("c-custom", "Custom Lens", LensClass.COMPOSITE, LensCapability.POST_PROCESS, "Receta base: desenfoque, grano y halation. Local en el equipo."),
    )

    val cinemaProfiles = listOf(
        CinemaProfile("k-80s", CinemaCategory.ERA, "Años 80's", "Cine de los 80: grano, halation y color cálido.", ArtKind.FIGURE),
        CinemaProfile("k-90s", CinemaCategory.ERA, "Años 90's", "Contraste medio y color saturado de los 90.", ArtKind.CITY),
        CinemaProfile("k-16", CinemaCategory.ERA, "Analog 16mm", "Grano marcado y bordes suaves.", ArtKind.DESERT),
        CinemaProfile("k-ana", CinemaCategory.CAMERA, "Anamorphic look", "Flares horizontales y bokeh ovalado.", ArtKind.NIGHT),
        CinemaProfile("k-noir", CinemaCategory.GENRE, "Cine Noir", "Alto contraste, sombras duras.", ArtKind.PORTRAIT),
        CinemaProfile("k-scifi", CinemaCategory.GENRE, "Retro Sci-Fi", "Ciencia ficción retro.", ArtKind.PLANET),
        CinemaProfile("k-doc", CinemaCategory.GENRE, "Documental", "Natural y sobrio.", ArtKind.MOUNTAIN),
        CinemaProfile("k-tung", CinemaCategory.LIGHT, "Tungsteno 80s", "Luz cálida de tungsteno.", ArtKind.NIGHT),
        CinemaProfile("k-bleach", CinemaCategory.LIGHT, "Bleach bypass", "Inspirado en bleach bypass: desaturado y contrastado.", ArtKind.LAKE),
        CinemaProfile("k-ref", CinemaCategory.REFERENCE, "Desde referencia", "Imagen o texto de referencia del usuario. Inspiración general, no copia.", ArtKind.MOUNTAIN),
    )

    val directorPresets = listOf(
        DirectorPreset("d-land", "Paisaje épico", "Paisaje", "Contemplativo", "Regla de tercios, horizonte bajo", "Hora dorada lateral", 24, "-0.3 EV", "5200K", "Paneo lento"),
        DirectorPreset("d-sym", "Simetría urbana", "Arquitectura", "Ordenado", "Simetría central", "Luz difusa", 30, "0.0 EV", "Auto", "Estático"),
        DirectorPreset("d-port", "Retrato íntimo", "Retrato", "Drama", "Plano medio corto, ojos en tercio superior", "Luz de ventana 45°", 24, "+0.3 EV", "4800K", "Dolly in sutil"),
        DirectorPreset("d-noir", "Noche noir", "Urbano nocturno", "Tensión", "Diagonales fuertes", "Contraluz duro", 24, "-0.7 EV", "3200K", "Cámara en mano"),
    )

    val repositories = listOf(
        PluginRepository("r-off", "BXC Official", "https://github.com/jaimezegpi/BXC-VOID", "GitHub", PluginTrust.OFFICIAL, "Nunca", signed = true, catalogPath = "plugins/bxc-plugins.json", isMock = false),
        PluginRepository("r-com", "Comunidad VOIDLINE", "https://gitlab.com/voidline-community/catalog", "GitLab", PluginTrust.COMMUNITY, "Ayer 18:40", signed = true),
        PluginRepository("r-own", "Mi repo privado", "https://git.example.lan/me/bxc-plugins", "Git privado", PluginTrust.CUSTOM, "Nunca", signed = false),
    )

    private const val H1 = "9f2c1a7e4b3d8c6f0a1e5d2b7c9f3a4e6b8d0c2f1a3e5b7d9c0e2f4a6b8d1c3e"
    private const val H2 = "1b3d5f7a9c0e2a4c6e8b0d2f4a6c8e0b1d3f5a7c9e1b3d5f7a9c0e2a4c6e8b0d"

    val catalog = listOf(
        PluginManifest("bxc.lens.classic", "BXC Lens Profiles", "1.2.0", "BXC", PluginCategory.LENS_PROFILES, "Perfiles de lentes clásicos y cinematográficos.", "0.1.0", listOf("Ninguno"), emptyList(), H1, "r-com", PluginTrust.COMMUNITY),
        PluginManifest("bxc.ai.tools", "BXC AI Tools", "1.0.0", "BXC", PluginCategory.AI_TOOLS, "Herramientas de IA para AI Studio.", "0.1.0", listOf("Red (proveedores AI)"), listOf("bxc.lens.classic"), H2, "r-com", PluginTrust.COMMUNITY),
        PluginManifest("community.cine.looks", "Cinematic Looks", "2.1.0", "voidline-community", PluginCategory.EFFECTS, "Estilos de cine.", "0.1.0", listOf("Ninguno"), emptyList(), H1, "r-com", PluginTrust.COMMUNITY),
        PluginManifest("community.color.pro", "Color Grading Pro", "1.5.0", "voidline-community", PluginCategory.CREATIVE_PACKS, "Corrección de color avanzada (LUTs).", "0.1.0", listOf("Almacenamiento (LUTs)"), emptyList(), H2, "r-com", PluginTrust.COMMUNITY),
        PluginManifest("bxc.export.social", "Export Social", "0.9.0", "BXC", PluginCategory.EXPORT, "Presets de exportación por red social.", "0.1.0", listOf("Compartir"), emptyList(), H1, "r-com", PluginTrust.COMMUNITY),
        PluginManifest("community.auto.batch", "Batch Rename", "0.3.0", "anon", PluginCategory.AUTOMATION, "Extensión nativa de renombrado en lote.", "0.2.0", listOf("Almacenamiento"), emptyList(), "sin-hash", "r-com", PluginTrust.COMMUNITY, declarative = false),
    )

    val connectors = listOf(
        CloudConnector("gdrive", "Google Drive", "OAuth", ConnectorStatus.PENDING, false),
        CloudConnector("onedrive", "OneDrive", "OAuth", ConnectorStatus.PENDING, false),
        CloudConnector("dropbox", "Dropbox", "OAuth", ConnectorStatus.PENDING, false),
        CloudConnector("nextcloud", "Nextcloud", "WebDAV + app password", ConnectorStatus.NOT_CONFIGURED, false),
        CloudConnector("webdav", "WebDAV", "Usuario + contraseña", ConnectorStatus.NOT_CONFIGURED, false),
        CloudConnector("s3", "S3 compatible", "Access key", ConnectorStatus.PENDING, false),
        CloudConnector("local", "Backup local (ZIP)", "Ninguna", ConnectorStatus.PENDING, false),
    )

    val updateSource = UpdateSource("u-main", "https://github.com/jaimezegpi/BXC-VOID", "GitHub Releases", "tag: latest", "stable", true)

    val availableRelease = UpdateRelease(
        version = "0.2.0", tag = "v0.2.0",
        changelog = listOf("Mejoras en AI Studio", "Nuevo motor de render en Cinema Engine", "Correcciones de cámara"),
        sizeMb = 38.4, sha256 = H1, minimumVersion = "0.1.0", platform = "Android 8.0+", publishedAt = "2026-12-12",
    )
}
