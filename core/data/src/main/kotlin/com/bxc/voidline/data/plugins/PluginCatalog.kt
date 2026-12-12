package com.bxc.voidline.data.plugins

import com.bxc.voidline.data.ai.Http
import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.updates.sha256Hex
import kotlinx.serialization.json.*
import java.net.URI

/** Declarative content a plugin can add. No executable code. */
data class PluginContent(
    val lensProfiles: List<LensProfile> = emptyList(),
    val directorPresets: List<DirectorPreset> = emptyList(),
) {
    operator fun plus(o: PluginContent) = PluginContent(lensProfiles + o.lensProfiles, directorPresets + o.directorPresets)
}

sealed interface FetchResult<out T> {
    data class Ok<T>(val value: T) : FetchResult<T>
    data class Error(val code: String, val message: String) : FetchResult<Nothing>
}

/** Reads catalogs and packages from Git hosts. Validates everything before use. */
class PluginCatalog(private val http: Http = Http()) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Raw URL of the catalog file for GitHub/GitLab repos, or the URL itself if it already points to a .json. */
    fun catalogUrl(repoUrl: String, path: String): String? {
        val u = repoUrl.trim().removeSuffix("/").removeSuffix(".git")
        if (u.endsWith(".json")) return u
        Regex("^https://github\\.com/([^/]+)/([^/]+)$").find(u)?.let { return "https://raw.githubusercontent.com/${it.groupValues[1]}/${it.groupValues[2]}/HEAD/$path" }
        Regex("^https://gitlab\\.com/(.+)$").find(u)?.let { return "https://gitlab.com/${it.groupValues[1]}/-/raw/HEAD/$path" }
        return if (u.startsWith("https://")) "$u/$path" else null
    }

    fun fetchCatalog(repo: PluginRepository): FetchResult<List<PluginManifest>> {
        val url = catalogUrl(repo.url, repo.catalogPath) ?: return FetchResult.Error("URL", "Solo se aceptan URLs https")
        val r = runCatching { http.get(url) }.getOrElse { return FetchResult.Error("NETWORK", it.message ?: "Sin conexión") }
        if (r.code == 404) return FetchResult.Error("NOT_FOUND", "No hay catálogo en ${repo.catalogPath}")
        if (!r.ok) return FetchResult.Error("HTTP_${r.code}", "Error al leer el catálogo")
        return runCatching { FetchResult.Ok(parseCatalog(r.text, url, repo)) }.getOrElse { FetchResult.Error("PARSE", "Catálogo inválido: ${it.message}") }
    }

    fun parseCatalog(text: String, catalogUrl: String, repo: PluginRepository): List<PluginManifest> =
        json.parseToJsonElement(text).jsonObject["plugins"]!!.jsonArray.map { e ->
            val o = e.jsonObject
            val pkg = o.str("package")
            // The repository decides trust and origin, never the catalog itself.
            decodeManifest(o, repo.id, repo.trust).copy(repositoryId = repo.id, trust = repo.trust, packageUrl = pkg?.let { URI(catalogUrl).resolve(it).toString() })
        }

    /** Downloads the package and checks its SHA-256 against the manifest. */
    fun downloadPackage(m: PluginManifest): FetchResult<String> {
        val url = m.packageUrl ?: return FetchResult.Error("NO_PACKAGE", "El plugin no tiene paquete")
        if (!url.startsWith("https://") && !url.startsWith("http://127.0.0.1")) return FetchResult.Error("URL", "Paquete sin https")
        val r = runCatching { http.get(url) }.getOrElse { return FetchResult.Error("NETWORK", it.message ?: "Sin conexión") }
        if (!r.ok) return FetchResult.Error("HTTP_${r.code}", "No se pudo descargar el paquete")
        val hash = sha256Hex(r.body)
        if (hash != m.sha256.lowercase()) return FetchResult.Error("HASH", "SHA-256 no coincide: el paquete fue modificado o está corrupto")
        return runCatching { parseContent(r.text, m.id); FetchResult.Ok(r.text) }.getOrElse { FetchResult.Error("PARSE", "Paquete inválido: ${it.message}") }
    }

    fun parseContent(text: String, pluginId: String): PluginContent {
        val o = json.parseToJsonElement(text).jsonObject
        val lenses = o["lensProfiles"]?.jsonArray?.map { e ->
            val l = e.jsonObject
            val look = l["look"]?.jsonObject
            LensProfile(
                id = "$pluginId/${l.str("id")!!}", name = l.str("name")!!, lensClass = LensClass.SIMPLE,
                capability = LensCapability.LIVE, description = l.str("description").orEmpty(),
                look = look?.let {
                    LookParams(
                        vignette = it.num("vignette").coerceIn(0f, 1f), grain = it.num("grain").coerceIn(0f, 0.5f),
                        soften = it.num("soften").coerceIn(0f, 0.3f), letterbox = it["letterbox"]?.jsonPrimitive?.booleanOrNull ?: false,
                        tint = it.str("tint")?.takeIf { t -> Regex("^#[0-9A-Fa-f]{8}$").matches(t) },
                    )
                },
                pluginId = pluginId,
            )
        }.orEmpty()
        val presets = o["directorPresets"]?.jsonArray?.map { e ->
            val d = e.jsonObject
            DirectorPreset(
                "$pluginId/${d.str("id")!!}", d.str("name")!!, d.str("sceneType").orEmpty(), d.str("mood").orEmpty(), d.str("framing").orEmpty(),
                d.str("light").orEmpty(), d["fps"]?.jsonPrimitive?.intOrNull ?: 24, d.str("exposure") ?: "0.0 EV", d.str("whiteBalance") ?: "Auto", d.str("movement").orEmpty(),
            )
        }.orEmpty()
        return PluginContent(lenses, presets)
    }
}

private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull
private fun JsonObject.num(k: String) = this[k]?.jsonPrimitive?.floatOrNull ?: 0f

fun decodeManifest(o: JsonObject, repositoryId: String, trust: PluginTrust): PluginManifest = PluginManifest(
    id = o.str("id")!!,
    name = o.str("name")!!,
    version = o.str("version")!!,
    author = o.str("author").orEmpty(),
    category = runCatching { PluginCategory.valueOf(o.str("category")!!) }.getOrDefault(PluginCategory.CREATIVE_PACKS),
    description = o.str("description").orEmpty(),
    minAppVersion = o.str("minAppVersion") ?: "0.0.0",
    permissions = o["permissions"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
    dependencies = o["dependencies"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
    sha256 = o.str("sha256").orEmpty(),
    repositoryId = o.str("repositoryId") ?: repositoryId,
    trust = o.str("trust")?.let { runCatching { PluginTrust.valueOf(it) }.getOrNull() } ?: trust,
    declarative = o["declarative"]?.jsonPrimitive?.booleanOrNull ?: true,
    packageUrl = o.str("packageUrl"),
)

fun encodeManifest(m: PluginManifest): JsonObject = buildJsonObject {
    put("id", m.id); put("name", m.name); put("version", m.version); put("author", m.author)
    put("category", m.category.name); put("description", m.description); put("minAppVersion", m.minAppVersion)
    putJsonArray("permissions") { m.permissions.forEach { add(it) } }
    putJsonArray("dependencies") { m.dependencies.forEach { add(it) } }
    put("sha256", m.sha256); put("repositoryId", m.repositoryId); put("trust", m.trust.name)
    put("declarative", m.declarative); m.packageUrl?.let { put("packageUrl", it) }
}
