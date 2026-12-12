package com.bxc.voidline.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.Base64

/**
 * DomoAI video-to-video (https://docs.domoai.app).
 * POST /v1/video/video2video → task_id; GET /v1/tasks/{id} until SUCCESS; download output_videos[0].url (expires in 8 h).
 */
class DomoAiAdapter(
    private val http: Http = Http(),
    private val pollMs: Long = 5_000,
    private val maxWaitMs: Long = 20 * 60_000,
) : AiProviderAdapter {
    override val info = AiProviders.domo
    override val isMock = false
    private val json = Json { ignoreUnknownKeys = true }

    fun base(endpoint: String) = endpoint.trimEnd('/').removeSuffix("/v1/video/video2video").removeSuffix("/v1")

    private fun auth(secret: String) = mapOf("Authorization" to "Bearer $secret")

    private fun error(r: HttpResponse): String = runCatching {
        val o = json.parseToJsonElement(r.text).jsonObject
        (o["message"] ?: o["msg"] ?: o["detail"])?.let { d -> if (d is JsonObject) d.toString() else runCatching { d.jsonPrimitive.content }.getOrElse { d.toString() } }
    }.getOrNull() ?: r.text.take(200).ifBlank { "HTTP ${r.code}" }

    private fun code(http: Int) = when (http) { 401, 403 -> "AUTH"; 402 -> "CREDITS"; 422 -> "INVALID"; 429 -> "QUOTA"; in 500..599 -> "PROVIDER"; else -> "HTTP_$http" }

    /** Checks the key with a lookup of a non-existent task: 401/403 means the key was rejected. */
    override suspend fun testConnection(config: ProviderConfig, secret: String?): ConnectionResult {
        if (secret.isNullOrBlank()) return ConnectionResult.Error("AUTH", "Falta API key de DomoAI")
        return runInterruptible(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            runCatching { http.get("${base(config.endpoint)}/v1/tasks/00000000-0000-0000-0000-000000000000", auth(secret)) }.fold(
                onSuccess = { r ->
                    if (r.code == 401 || r.code == 403) ConnectionResult.Error("AUTH", error(r))
                    else if (r.code >= 500) ConnectionResult.Error("PROVIDER", error(r))
                    else ConnectionResult.Ok(System.currentTimeMillis() - t0, "REAL · clave aceptada")
                },
                onFailure = { ConnectionResult.Error("NETWORK", it.message ?: "Sin conexión") },
            )
        }
    }

    override fun run(request: AiJobRequest, config: ProviderConfig, secret: String?): Flow<AiJobUpdate> = flow {
        fun fail(m: String) = AiJobUpdate(AiJobState.FAILED, 0f, m)
        if (!config.consentGiven) { emit(fail("Se requiere consentimiento antes de subir el video a DomoAI")); return@flow }
        if (secret.isNullOrBlank()) { emit(fail("AUTH: falta API key. Agrégala en AI HUB.")); return@flow }
        if (request.capability != AiCapability.VIDEO_TO_VIDEO) { emit(fail("DomoAI: solo video a video")); return@flow }
        val video = request.input ?: run { emit(fail("Falta el video de entrada")); return@flow }
        val seconds = (request.params["seconds"]?.toIntOrNull() ?: 5).coerceIn(1, 10)
        val base = base(config.endpoint)

        emit(AiJobUpdate(AiJobState.UPLOADING, 0.05f, "Subiendo clip (${video.size / 1024} KB)…"))
        val body = buildJsonObject {
            put("model", config.model)
            put("seconds", seconds)
            if (request.prompt.isNotBlank()) put("prompt", request.prompt.take(2000))
            request.params["aspect_ratio"]?.let { put("aspect_ratio", it) }
            putJsonObject("video") { put("bytes_base64_encoded", Base64.getEncoder().encodeToString(video)) }
        }
        val created = runCatching { runInterruptible(Dispatchers.IO) { http.postJson("$base/v1/video/video2video", body.toString(), auth(secret)) } }
            .getOrElse { emit(fail("Red: ${it.message}")); return@flow }
        if (!created.ok) { emit(fail("${code(created.code)}: ${error(created)}")); return@flow }
        val createdJson = runCatching { json.parseToJsonElement(created.text).jsonObject }.getOrNull()
        val apiCode = createdJson?.get("code")?.jsonPrimitive?.intOrNull ?: 0
        val taskId = createdJson?.get("data")?.jsonObject?.get("task_id")?.jsonPrimitive?.contentOrNull
        if (apiCode != 0 || taskId == null) { emit(fail("DomoAI rechazó la tarea: ${error(created)}")); return@flow }

        val start = System.currentTimeMillis()
        var progress = 0.15f
        while (true) {
            if (System.currentTimeMillis() - start > maxWaitMs) { emit(fail("Tiempo de espera agotado. Tarea $taskId sigue en DomoAI.")); return@flow }
            val r = runCatching { runInterruptible(Dispatchers.IO) { http.get("$base/v1/tasks/$taskId", auth(secret)) } }.getOrNull()
            if (r != null && r.ok) {
                val task = runCatching { json.parseToJsonElement(r.text).jsonObject["data"]!!.jsonObject }.getOrNull()
                when (val status = task?.get("status")?.jsonPrimitive?.contentOrNull) {
                    "SUCCESS" -> {
                        val url = task["output_videos"]?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                            ?: run { emit(fail("DomoAI no devolvió video")); return@flow }
                        val credits = task["credits"]?.jsonPrimitive?.intOrNull
                        emit(AiJobUpdate(AiJobState.PROCESSING, 0.95f, "Descargando resultado…"))
                        val dl = runCatching { runInterruptible(Dispatchers.IO) { http.get(url) } }.getOrElse { emit(fail("Descarga: ${it.message}")); return@flow }
                        if (!dl.ok) { emit(fail("Descarga: HTTP ${dl.code}")); return@flow }
                        emit(AiJobUpdate(AiJobState.DONE, 1f, "Listo" + (credits?.let { " · $it créditos" } ?: ""), dl.body, "video/mp4"))
                        return@flow
                    }
                    "FAILED", "CANCELED" -> { emit(fail("DomoAI: tarea $status")); return@flow }
                    else -> {
                        progress = (progress + 0.04f).coerceAtMost(0.9f)
                        emit(AiJobUpdate(AiJobState.PROCESSING, progress, "DomoAI: ${status ?: "consultando"}…"))
                    }
                }
            } else if (r != null && (r.code == 401 || r.code == 403)) {
                emit(fail("AUTH: ${error(r)}")); return@flow
            }
            delay(pollMs)
        }
    }
}
