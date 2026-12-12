package com.bxc.voidline.data.cloud

import com.bxc.voidline.data.ai.Http
import com.bxc.voidline.data.ai.HttpResponse
import com.bxc.voidline.data.model.*
import kotlinx.serialization.json.*
import java.net.URLDecoder
import java.util.Base64

/** Minimal WebDAV client (Nextcloud, ownCloud, generic). Basic auth with an app password. */
class WebDavClient(private val http: Http, baseUrl: String, user: String, password: String) {
    val base = baseUrl.trimEnd('/')
    private val auth = mapOf("Authorization" to "Basic " + Base64.getEncoder().encodeToString("$user:$password".toByteArray()))

    private fun url(path: String) = base + "/" + path.trimStart('/')

    fun propfind(path: String, depth: Int = 1): HttpResponse =
        http.request("PROPFIND", url(path), auth + mapOf("Depth" to depth.toString()), """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/></d:prop></d:propfind>""".toByteArray(), "application/xml")

    /** Child names (files and folders) of a collection; null if it does not exist. */
    fun list(path: String): List<String>? {
        val r = propfind(path)
        if (r.code == 404) return null
        if (r.code !in setOf(200, 207)) throw WebDavException(r.code)
        val self = url(path).trimEnd('/')
        return Regex("<(?:\\w+:)?href>([^<]+)</(?:\\w+:)?href>").findAll(r.text)
            .map { URLDecoder.decode(it.groupValues[1], "UTF-8").trimEnd('/') }
            .filter { !self.endsWith(it) }
            .map { it.substringAfterLast('/') }
            .filter { it.isNotEmpty() }
            .toList()
    }

    fun ensureDir(path: String) {
        val r = http.request("MKCOL", url(path), auth)
        if (r.code !in setOf(201, 405, 301)) throw WebDavException(r.code) // 405 = already exists
    }

    fun put(path: String, bytes: ByteArray, mime: String) {
        val r = http.request("PUT", url(path), auth, bytes, mime)
        if (r.code !in 200..299) throw WebDavException(r.code)
    }

    fun get(path: String): ByteArray {
        val r = http.request("GET", url(path), auth)
        if (!r.ok) throw WebDavException(r.code)
        return r.body
    }
}

class WebDavException(val code: Int) : Exception(
    when (code) { 401 -> "Usuario o contraseña de app incorrectos"; 403 -> "Sin permiso en la carpeta"; 404 -> "Ruta no encontrada"; 507 -> "Sin espacio en el servidor"; else -> "WebDAV HTTP $code" }
)

data class BackupReport(val uploaded: Int, val skipped: Int, val bytes: Long, val missing: Int)

data class RestoreResult(val projects: List<Project>, val assets: List<Asset>, val failedMedia: Int)

/**
 * Backup layout: /BXC-Backup/{installId}/manifest.json + /media/{versionId}.{jpg|mp4}.
 * Incremental: media already on the server is not uploaded again. It is a copy, not two-way sync.
 */
class WebDavBackup(private val dav: WebDavClient) {
    private val root = "BXC-Backup"

    fun mediaName(a: Asset, v: AssetVersion) = v.id + if (a.type == AssetType.VIDEO && v.origin != AssetOrigin.AI_DERIVED || v.uri?.contains("video") == true) ".mp4" else ".jpg"

    fun backup(
        installId: String,
        projects: List<Project>,
        assets: List<Asset>,
        readMedia: (String) -> ByteArray?,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): BackupReport {
        dav.ensureDir(root); dav.ensureDir("$root/$installId"); dav.ensureDir("$root/$installId/media")
        val existing = dav.list("$root/$installId/media").orEmpty().toSet()
        val items = assets.filter { !it.isMock }.flatMap { a -> a.versions.filter { it.uri != null }.map { a to it } }
        var up = 0; var skip = 0; var bytes = 0L; var missing = 0
        items.forEachIndexed { i, (a, v) ->
            val name = mediaName(a, v)
            if (name in existing) skip++ else {
                val data = readMedia(v.uri!!)
                if (data == null) missing++ else {
                    dav.put("$root/$installId/media/$name", data, if (name.endsWith(".mp4")) "video/mp4" else "image/jpeg")
                    up++; bytes += data.size
                }
            }
            onProgress(i + 1, items.size)
        }
        dav.put("$root/$installId/manifest.json", BackupCodec.encode(installId, projects, assets.filter { !it.isMock }).toByteArray(), "application/json")
        return BackupReport(up, skip, bytes, missing)
    }

    /** Install ids that have a backup on the server. */
    fun listBackups(): List<String> = dav.list(root).orEmpty().filter { it.startsWith("BXC-") }

    fun manifestInfo(installId: String): Pair<String, Int>? = runCatching {
        val o = Json.parseToJsonElement(String(dav.get("$root/$installId/manifest.json"))).jsonObject
        (o["createdAt"]?.jsonPrimitive?.contentOrNull ?: "") to (o["assets"]?.jsonArray?.size ?: 0)
    }.getOrNull()

    /** Downloads assets missing locally. [saveMedia] writes a file and returns its new URI. Existing assets are never overwritten. */
    fun restore(installId: String, existingAssetIds: Set<String>, saveMedia: (String, ByteArray, Boolean) -> String?): RestoreResult {
        val (projects, assets) = BackupCodec.decode(String(dav.get("$root/$installId/manifest.json")))
        var failed = 0
        val restored = assets.filter { it.id !in existingAssetIds }.map { a ->
            val versions = a.versions.map { v ->
                if (v.uri == null) v else {
                    val name = mediaName(a, v)
                    val uri = runCatching { saveMedia(name, dav.get("$root/$installId/media/$name"), name.endsWith(".mp4")) }.getOrNull()
                    if (uri == null) failed++
                    v.copy(uri = uri)
                }
            }
            a.copy(versions = versions, uri = versions.first().uri, isMock = false)
        }
        return RestoreResult(projects, restored, failed)
    }
}

object BackupCodec {
    fun encode(installId: String, projects: List<Project>, assets: List<Asset>, createdAt: String = java.time.LocalDateTime.now().withNano(0).toString()): String = buildJsonObject {
        put("format", 1); put("installId", installId); put("createdAt", createdAt)
        putJsonArray("projects") {
            projects.forEach { p -> addJsonObject {
                put("id", p.id); put("name", p.name); put("purpose", p.purpose); put("aesthetic", p.aesthetic)
                put("genre", p.genre); put("notes", p.notes); put("art", p.art.name)
                p.directorPresetId?.let { put("directorPresetId", it) }; p.aiProfile?.let { put("aiProfile", it) }
            } }
        }
        putJsonArray("assets") {
            assets.forEach { a -> addJsonObject {
                put("id", a.id); a.projectId?.let { put("projectId", it) }; put("title", a.title); put("type", a.type.name)
                put("art", a.art.name); put("resolution", a.resolution); put("format", a.format); put("location", a.location)
                put("createdAt", a.createdAt); put("favorite", a.favorite)
                putJsonArray("versions") {
                    a.versions.forEach { v -> addJsonObject {
                        put("id", v.id); put("label", v.label); put("origin", v.origin.name); v.parentVersionId?.let { put("parent", it) }
                        v.profile?.let { put("profile", it) }; v.provider?.let { put("provider", it) }; v.model?.let { put("model", it) }
                        putJsonObject("params") { v.params.forEach { (k, x) -> put(k, x) } }
                        put("createdAt", v.createdAt); put("hasMedia", v.uri != null)
                    } }
                }
            } }
        }
    }.toString()

    fun decode(text: String): Pair<List<Project>, List<Asset>> {
        val o = Json.parseToJsonElement(text).jsonObject
        fun JsonObject.s(k: String) = this[k]?.jsonPrimitive?.contentOrNull
        val projects = o["projects"]!!.jsonArray.map { it.jsonObject }.map { p ->
            Project(p.s("id")!!, p.s("name")!!, p.s("purpose").orEmpty(), p.s("aesthetic").orEmpty(), p.s("genre").orEmpty(), p.s("notes").orEmpty(),
                runCatching { ArtKind.valueOf(p.s("art")!!) }.getOrDefault(ArtKind.LAKE), p.s("directorPresetId"), p.s("aiProfile"))
        }
        val assets = o["assets"]!!.jsonArray.map { it.jsonObject }.map { a ->
            Asset(
                a.s("id")!!, a.s("projectId"), a.s("title").orEmpty(), runCatching { AssetType.valueOf(a.s("type")!!) }.getOrDefault(AssetType.PHOTO),
                runCatching { ArtKind.valueOf(a.s("art")!!) }.getOrDefault(ArtKind.LAKE), a.s("resolution").orEmpty(), a.s("format").orEmpty(),
                a.s("location").orEmpty(), a.s("createdAt").orEmpty(), a["favorite"]?.jsonPrimitive?.booleanOrNull ?: false,
                a["versions"]!!.jsonArray.map { it.jsonObject }.map { v ->
                    AssetVersion(
                        v.s("id")!!, v.s("label").orEmpty(), runCatching { AssetOrigin.valueOf(v.s("origin")!!) }.getOrDefault(AssetOrigin.CAPTURE),
                        v.s("parent"), v.s("profile"), v.s("provider"), v.s("model"),
                        v["params"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty(), v.s("createdAt").orEmpty(),
                        uri = if (v["hasMedia"]?.jsonPrimitive?.booleanOrNull == true) "remote" else null,
                    )
                },
                isMock = false,
            )
        }
        return projects to assets
    }
}
