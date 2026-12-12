package com.bxc.voidline.data.updates

import com.bxc.voidline.data.ai.Http
import com.bxc.voidline.data.model.compareVersions
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.MessageDigest

data class ReleaseInfo(
    val version: String,
    val tag: String,
    val name: String,
    val changelog: String,
    val prerelease: Boolean,
    val publishedAt: String,
    val apkName: String?,
    val apkUrl: String?,
    val apkSize: Long?,
    /** Hex SHA-256 from GitHub's asset digest, when available. */
    val sha256: String?,
)

sealed interface UpdateCheck {
    data class UpToDate(val latest: ReleaseInfo?) : UpdateCheck
    data class Available(val release: ReleaseInfo) : UpdateCheck
    data class Error(val code: String, val message: String) : UpdateCheck
}

/** Reads app releases from the GitHub Releases API. Only tagged releases, never branches. */
class GitHubReleases(private val http: Http = Http(), private val apiBase: String = "https://api.github.com") {
    private val json = Json { ignoreUnknownKeys = true }

    /** "https://github.com/owner/repo(.git)" → owner/repo, else null. */
    fun parseRepo(url: String): Pair<String, String>? {
        val m = Regex("github\\.com[/:]([^/]+)/([^/#?]+?)(\\.git)?/?$").find(url.trim()) ?: return null
        return m.groupValues[1] to m.groupValues[2]
    }

    fun check(repoUrl: String, currentVersion: String, includePrerelease: Boolean, token: String? = null): UpdateCheck {
        val (owner, repo) = parseRepo(repoUrl) ?: return UpdateCheck.Error("REPO", "URL de GitHub no válida")
        val headers = buildMap {
            put("Accept", "application/vnd.github+json")
            put("X-GitHub-Api-Version", "2022-11-28")
            token?.takeIf { it.isNotBlank() }?.let { put("Authorization", "Bearer $it") }
        }
        val r = runCatching { http.get("$apiBase/repos/$owner/$repo/releases?per_page=20", headers) }
            .getOrElse { return UpdateCheck.Error("NETWORK", it.message ?: "Sin conexión") }
        if (r.code == 404) return UpdateCheck.Error("NOT_FOUND", "Repositorio no encontrado o privado (requiere token)")
        if (r.code == 401 || r.code == 403) return UpdateCheck.Error("AUTH", "Acceso denegado o límite de GitHub alcanzado")
        if (!r.ok) return UpdateCheck.Error("HTTP_${r.code}", r.text.take(200))
        val releases = runCatching { json.parseToJsonElement(r.text).jsonArray.map { parse(it.jsonObject) } }
            .getOrElse { return UpdateCheck.Error("PARSE", "Respuesta inesperada de GitHub") }
            .filter { !it.isDraft && (includePrerelease || !it.info.prerelease) }
            .map { it.info }
        val latest = releases.maxWithOrNull { a, b -> compareVersions(a.version, b.version) } ?: return UpdateCheck.UpToDate(null)
        return if (compareVersions(latest.version, currentVersion) > 0) UpdateCheck.Available(latest) else UpdateCheck.UpToDate(latest)
    }

    private class Parsed(val info: ReleaseInfo, val isDraft: Boolean)

    private fun parse(o: JsonObject): Parsed {
        fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull
        val tag = s("tag_name").orEmpty()
        val apk = o["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull { (it["name"]?.jsonPrimitive?.contentOrNull ?: "").endsWith(".apk") }
        val digest = apk?.get("digest")?.jsonPrimitive?.contentOrNull
        return Parsed(
            ReleaseInfo(
                version = tag.removePrefix("v").removePrefix("V").substringBefore('-').ifBlank { "0" },
                tag = tag,
                name = s("name") ?: tag,
                changelog = s("body").orEmpty(),
                prerelease = o["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false,
                publishedAt = s("published_at").orEmpty().take(10),
                apkName = apk?.get("name")?.jsonPrimitive?.contentOrNull,
                apkUrl = apk?.get("browser_download_url")?.jsonPrimitive?.contentOrNull,
                apkSize = apk?.get("size")?.jsonPrimitive?.longOrNull,
                sha256 = digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
            ),
            isDraft = o["draft"]?.jsonPrimitive?.booleanOrNull ?: false,
        )
    }
}

fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
