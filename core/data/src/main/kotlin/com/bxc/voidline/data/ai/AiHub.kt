package com.bxc.voidline.data.ai

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

enum class AiCapability(val label: String) {
    STYLE("Estilos"),
    ENHANCE("Mejorar"),
    REMOVE("Eliminar"),
    EXPAND("Expandir"),
    GENERATE("Generar"),
    UPSCALE("Upscale"),
    RELIGHT("Relight"),
    IMAGE_TO_VIDEO("Imagen a video"),
    VIDEO_TO_VIDEO("Video a video"),
}

enum class ProviderKind { CLOUD, LOCAL }

/**
 * Static description of a provider. Endpoints come from the provider's public docs;
 * the prototype does not call them (see [MockAiAdapter]).
 */
data class ProviderInfo(
    val id: String,
    val name: String,
    val kind: ProviderKind,
    val capabilities: Set<AiCapability>,
    val defaultEndpoint: String,
    val defaultModel: String,
    val requiresKey: Boolean,
    val costNote: String,
    val docsUrl: String,
    val notes: String,
)

data class ProviderConfig(
    val providerId: String,
    val endpoint: String,
    val model: String,
    /** Reference to a secret in the system keystore. Never the key itself. */
    val apiKeyRef: String? = null,
    val consentGiven: Boolean = false,
)

sealed interface ConnectionResult {
    data class Ok(val latencyMs: Long, val detail: String) : ConnectionResult
    data class Error(val code: String, val message: String, val recoverable: Boolean = true) : ConnectionResult
}

enum class AiJobState { QUEUED, UPLOADING, PROCESSING, DONE, FAILED, CANCELLED }

data class AiJobUpdate(
    val state: AiJobState,
    val progress: Float,
    val message: String,
    /** Result image bytes on DONE (real adapters only). */
    val output: ByteArray? = null,
    val outputMime: String? = null,
)

data class AiJobRequest(
    val providerId: String,
    val capability: AiCapability,
    val assetId: String,
    val params: Map<String, String> = emptyMap(),
    /** User text: what to generate, remove, restyle or relight. */
    val prompt: String = "",
    /** Source image (JPEG). Null for text-to-image. */
    val input: ByteArray? = null,
    /** 0..1 */
    val intensity: Float = 0.7f,
    /** True when [prompt] is the complete, user-reviewed prompt and must be sent as is. */
    val rawPrompt: Boolean = false,
)

interface AiProviderAdapter {
    val info: ProviderInfo
    /** True when this adapter returns simulated results. */
    val isMock: Boolean
    /** [secret] is the decrypted API key, passed only for the duration of the call. */
    suspend fun testConnection(config: ProviderConfig, secret: String? = null): ConnectionResult
    fun run(request: AiJobRequest, config: ProviderConfig, secret: String? = null): Flow<AiJobUpdate>
}

/** Simulated adapter: same contract as a real one, no network. */
class MockAiAdapter(
    override val info: ProviderInfo,
    private val stepDelayMs: Long = 350,
) : AiProviderAdapter {
    override val isMock = true

    override suspend fun testConnection(config: ProviderConfig, secret: String?): ConnectionResult {
        delay(stepDelayMs)
        if (config.endpoint.isBlank()) return ConnectionResult.Error("ENDPOINT", "Endpoint vacío")
        if (info.requiresKey && config.apiKeyRef.isNullOrBlank() && secret.isNullOrBlank()) {
            return ConnectionResult.Error("AUTH", "Falta API key de ${info.name}")
        }
        if (info.kind == ProviderKind.LOCAL && !isPrivateHost(config.endpoint)) {
            return ConnectionResult.Error("NETWORK", "Pinokio debe estar en tu red local (LAN), no expuesto a Internet", recoverable = true)
        }
        return ConnectionResult.Ok(latencyMs = if (info.kind == ProviderKind.LOCAL) 38 else 412, detail = "MOCK · ${info.defaultModel}")
    }

    override fun run(request: AiJobRequest, config: ProviderConfig, secret: String?): Flow<AiJobUpdate> = flow {
        if (info.kind == ProviderKind.CLOUD && !config.consentGiven) {
            emit(AiJobUpdate(AiJobState.FAILED, 0f, "Se requiere consentimiento antes de enviar contenido a ${info.name}"))
            return@flow
        }
        if (request.capability !in info.capabilities) {
            emit(AiJobUpdate(AiJobState.FAILED, 0f, "${info.name} no soporta ${request.capability.label}"))
            return@flow
        }
        emit(AiJobUpdate(AiJobState.QUEUED, 0f, "En cola"))
        delay(stepDelayMs)
        emit(AiJobUpdate(AiJobState.UPLOADING, 0.15f, "Subiendo"))
        for (p in listOf(0.35f, 0.55f, 0.75f, 0.95f)) {
            delay(stepDelayMs)
            emit(AiJobUpdate(AiJobState.PROCESSING, p, "Procesando ${(p * 100).toInt()}%"))
        }
        delay(stepDelayMs)
        emit(AiJobUpdate(AiJobState.DONE, 1f, "Listo · nueva versión creada"))
    }
}

internal fun isPrivateHost(endpoint: String): Boolean {
    val host = endpoint.substringAfter("://").substringBefore('/').substringBefore(':')
    return host == "localhost" || host.startsWith("127.") || host.startsWith("10.") ||
        host.startsWith("192.168.") || Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(host) ||
        host.endsWith(".local")
}

object AiProviders {
    val domo = ProviderInfo(
        id = "domoai",
        name = "DomoAI",
        kind = ProviderKind.CLOUD,
        capabilities = setOf(AiCapability.VIDEO_TO_VIDEO),
        defaultEndpoint = "https://api.domoai.com",
        defaultModel = "illustration-v20",
        requiresKey = true,
        costNote = "De pago por créditos. Procesa de 1 a 10 s por tarea.",
        docsUrl = "https://docs.domoai.app/api-reference/introduction",
        notes = "Video a video (estilos anime e ilustración). Tarea asíncrona: se consulta su estado cada pocos segundos. Adaptador REAL.",
    )
    val pinokio = ProviderInfo(
        id = "pinokio",
        name = "Pinokio (local)",
        kind = ProviderKind.LOCAL,
        capabilities = setOf(AiCapability.GENERATE, AiCapability.STYLE, AiCapability.ENHANCE, AiCapability.RELIGHT),
        defaultEndpoint = "http://192.168.1.10:7860",
        defaultModel = "auto",
        requiresKey = false,
        costNote = "Gratis. Usa la GPU de tu PC.",
        docsUrl = "https://github.com/pinokiocomputer/pinokio",
        notes = "Apps de imagen lanzadas con Pinokio en tu red local: SD WebUI / Forge / A1111 (iniciada con --api) y ComfyUI. Se detecta sola. Modelo \"auto\" = el cargado (A1111) o el primer checkpoint (ComfyUI). Adaptador REAL.",
    )
    val pollinations = ProviderInfo(
        id = "pollinations",
        name = "Pollinations.ai",
        kind = ProviderKind.CLOUD,
        capabilities = setOf(AiCapability.GENERATE),
        defaultEndpoint = "https://image.pollinations.ai/prompt/",
        defaultModel = "default",
        requiresKey = false,
        costNote = "Gratis, anónimo, con límite por IP (una imagen a la vez).",
        docsUrl = "https://github.com/pollinations/pollinations/blob/master/APIDOCS.md",
        notes = "Generación texto a imagen. Opción gratuita. Adaptador REAL.",
    )
    val openai = ProviderInfo(
        id = "openai",
        name = "OpenAI Images",
        kind = ProviderKind.CLOUD,
        capabilities = setOf(AiCapability.GENERATE, AiCapability.STYLE, AiCapability.ENHANCE, AiCapability.REMOVE, AiCapability.RELIGHT),
        defaultEndpoint = "https://api.openai.com/v1",
        defaultModel = "gpt-image-2",
        requiresKey = true,
        costNote = "De pago por imagen (calidad media). Revisa precios en tu cuenta OpenAI.",
        docsUrl = "https://developers.openai.com/api/reference/resources/images/methods/edit",
        notes = "Edición y generación de imagen. Proveedor más popular. Adaptador REAL.",
    )

    val all: List<ProviderInfo> = listOf(domo, pinokio, pollinations, openai)

    /** Real adapters where implemented; the rest stay MOCK. */
    fun adapterFor(info: ProviderInfo, http: Http = Http()): AiProviderAdapter = when (info.id) {
        pollinations.id -> PollinationsAdapter(http)
        openai.id -> OpenAiImagesAdapter(http)
        domo.id -> DomoAiAdapter(http)
        pinokio.id -> PinokioAdapter(http)
        else -> MockAiAdapter(info)
    }

    fun adapters(): List<AiProviderAdapter> = all.map { adapterFor(it) }

    fun defaultConfig(info: ProviderInfo) = ProviderConfig(info.id, info.defaultEndpoint, info.defaultModel)
}
