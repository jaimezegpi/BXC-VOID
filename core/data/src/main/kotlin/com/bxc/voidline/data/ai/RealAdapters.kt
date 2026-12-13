package com.bxc.voidline.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.util.Base64
import kotlin.random.Random

/** Builds provider prompts from the capability and the user's text. */
object AiPrompts {
    fun strength(i: Float) = when { i < 0.34f -> "subtle"; i < 0.67f -> "moderate"; else -> "strong" }

    /** Final prompt for a request: the reviewed text as is, or the template filled with the user's text. */
    fun resolve(r: AiJobRequest): String? =
        if (r.rawPrompt) r.prompt.trim().takeIf { it.isNotEmpty() && !it.contains(PromptLibrary.PLACEHOLDER) } else build(r.capability, r.prompt, r.intensity)

    /** Returns null when the capability needs user text and none was given. */
    fun build(cap: AiCapability, userText: String, intensity: Float): String? {
        val t = userText.trim()
        val s = strength(intensity)
        return when (cap) {
            AiCapability.GENERATE -> t.ifEmpty { null }
            AiCapability.ENHANCE -> "Enhance this photo: improve sharpness, detail, noise and dynamic range with a $s effect. Keep the composition, subjects and colors faithful to the original." + if (t.isNotEmpty()) " $t" else ""
            AiCapability.STYLE -> "Restyle this photo as: ${t.ifEmpty { "cinematic monochrome film look with fine grain" }}. Apply a $s effect. Keep the composition and subjects."
            AiCapability.REMOVE -> if (t.isEmpty()) null else "Remove $t from this photo and fill the area naturally. Change nothing else."
            AiCapability.RELIGHT -> "Relight this scene with ${t.ifEmpty { "soft golden hour side light" }}, $s effect. Keep everything else unchanged."
            else -> null
        }
    }
}

private val json = Json { ignoreUnknownKeys = true }

private fun errorMessage(r: HttpResponse): String = runCatching {
    json.parseToJsonElement(r.text).jsonObject["error"]?.let { e ->
        (e as? JsonObject)?.get("message")?.jsonPrimitive?.content ?: e.jsonPrimitive.content
    }
}.getOrNull() ?: r.text.take(200).ifBlank { "HTTP ${r.code}" }

private fun codeFor(http: Int) = when (http) {
    401, 403 -> "AUTH"; 404 -> "NOT_FOUND"; 429 -> "QUOTA"; in 500..599 -> "PROVIDER"; else -> "HTTP_$http"
}

private fun failed(msg: String) = AiJobUpdate(AiJobState.FAILED, 0f, msg)

/** Pollinations.ai text-to-image. Free, anonymous. Returns JPEG bytes. */
class PollinationsAdapter(private val http: Http = Http()) : AiProviderAdapter {
    override val info = AiProviders.pollinations
    override val isMock = false

    fun url(base: String, prompt: String, seed: Int, width: Int = 768, height: Int = 512): String {
        val b = if (base.endsWith("/")) base else "$base/"
        val p = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20")
        return "$b$p?width=$width&height=$height&seed=$seed&nologo=true"
    }

    override suspend fun testConnection(config: ProviderConfig, secret: String?): ConnectionResult = runInterruptible(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        runCatching { http.get(url(config.endpoint, "test", 1, 64, 64)) }.fold(
            onSuccess = { r ->
                if (r.ok && r.contentType?.startsWith("image") == true) ConnectionResult.Ok(System.currentTimeMillis() - t0, "REAL · ${r.body.size} bytes")
                else ConnectionResult.Error(codeFor(r.code), errorMessage(r))
            },
            onFailure = { ConnectionResult.Error("NETWORK", it.message ?: "Sin conexión") },
        )
    }

    override fun run(request: AiJobRequest, config: ProviderConfig, secret: String?): Flow<AiJobUpdate> = flow {
        if (!config.consentGiven) { emit(failed("Se requiere consentimiento antes de enviar contenido a ${info.name}")); return@flow }
        if (request.capability != AiCapability.GENERATE) { emit(failed("${info.name} solo genera imágenes desde texto")); return@flow }
        val prompt = AiPrompts.resolve(request) ?: run { emit(failed("Escribe qué quieres generar")); return@flow }
        emit(AiJobUpdate(AiJobState.PROCESSING, 0.3f, "Generando en Pollinations…"))
        val r = runCatching { runInterruptible(Dispatchers.IO) { http.get(url(config.endpoint, prompt, Random.nextInt(1, 1_000_000))) } }
            .getOrElse { emit(failed("Red: ${it.message}")); return@flow }
        if (!r.ok || r.contentType?.startsWith("image") != true) { emit(failed("${codeFor(r.code)}: ${errorMessage(r)}")); return@flow }
        emit(AiJobUpdate(AiJobState.DONE, 1f, "Listo · imagen generada", r.body, r.contentType?.substringBefore(';') ?: "image/jpeg"))
    }
}

/** OpenAI Images API: /images/generations and /images/edits. Requires the user's API key. */
class OpenAiImagesAdapter(private val http: Http = Http()) : AiProviderAdapter {
    override val info = AiProviders.openai
    override val isMock = false

    /** Accepts a base URL or a legacy full endpoint and returns the API base (…/v1). */
    fun base(endpoint: String) = endpoint.trimEnd('/').removeSuffix("/images/edits").removeSuffix("/images/generations")

    override suspend fun testConnection(config: ProviderConfig, secret: String?): ConnectionResult {
        if (secret.isNullOrBlank()) return ConnectionResult.Error("AUTH", "Falta API key de OpenAI")
        return runInterruptible(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            runCatching { http.get("${base(config.endpoint)}/models/${config.model}", mapOf("Authorization" to "Bearer $secret")) }.fold(
                onSuccess = { r -> if (r.ok) ConnectionResult.Ok(System.currentTimeMillis() - t0, "REAL · ${config.model}") else ConnectionResult.Error(codeFor(r.code), errorMessage(r)) },
                onFailure = { ConnectionResult.Error("NETWORK", it.message ?: "Sin conexión") },
            )
        }
    }

    override fun run(request: AiJobRequest, config: ProviderConfig, secret: String?): Flow<AiJobUpdate> = flow {
        if (!config.consentGiven) { emit(failed("Se requiere consentimiento antes de enviar contenido a ${info.name}")); return@flow }
        if (secret.isNullOrBlank()) { emit(failed("AUTH: falta API key. Agrégala en AI HUB.")); return@flow }
        if (request.capability !in info.capabilities) { emit(failed("${info.name} no soporta ${request.capability.label}")); return@flow }
        val prompt = AiPrompts.resolve(request)
            ?: run { emit(failed(if (request.capability == AiCapability.REMOVE) "Indica qué eliminar" else "Escribe una descripción")); return@flow }
        val auth = mapOf("Authorization" to "Bearer $secret")
        val generate = request.capability == AiCapability.GENERATE
        if (!generate && request.input == null) { emit(failed("Falta la imagen de entrada")); return@flow }

        emit(AiJobUpdate(AiJobState.UPLOADING, 0.2f, if (generate) "Enviando prompt…" else "Subiendo imagen…"))
        val r = runCatching {
            runInterruptible(Dispatchers.IO) {
                if (generate) {
                    val body = buildJsonObject {
                        put("model", config.model); put("prompt", prompt); put("n", 1)
                        put("size", "1536x1024"); put("quality", "medium"); put("output_format", "jpeg")
                    }
                    http.postJson("${base(config.endpoint)}/images/generations", body.toString(), auth)
                } else {
                    http.postMultipart(
                        "${base(config.endpoint)}/images/edits",
                        listOf(
                            Part.Field("model", config.model), Part.Field("prompt", prompt),
                            Part.Field("size", "auto"), Part.Field("quality", "medium"), Part.Field("output_format", "jpeg"),
                            Part.File("image", "input.jpg", "image/jpeg", request.input!!),
                        ),
                        auth,
                    )
                }
            }
        }.getOrElse { emit(failed("Red: ${it.message}")); return@flow }

        emit(AiJobUpdate(AiJobState.PROCESSING, 0.9f, "Procesando respuesta…"))
        if (!r.ok) { emit(failed("${codeFor(r.code)}: ${errorMessage(r)}")); return@flow }
        val b64 = runCatching { json.parseToJsonElement(r.text).jsonObject["data"]!!.jsonArray[0].jsonObject["b64_json"]!!.jsonPrimitive.content }.getOrNull()
            ?: run { emit(failed("Respuesta sin imagen")); return@flow }
        emit(AiJobUpdate(AiJobState.DONE, 1f, "Listo · nueva versión creada", Base64.getDecoder().decode(b64), "image/jpeg"))
    }
}
