package com.bxc.voidline.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.*
import java.net.URLEncoder
import java.util.Base64
import kotlin.random.Random

/** Image apps that Pinokio can launch and that expose an HTTP API. */
enum class LocalImageApp(val label: String) {
    A1111("SD WebUI / Forge / A1111"),
    COMFY("ComfyUI"),
}

/**
 * Real adapter for image apps running under Pinokio on the user's LAN.
 * - SD WebUI / Forge / A1111: `/sdapi/v1/txt2img`, `/sdapi/v1/img2img` (app started with `--api`).
 * - ComfyUI: uploads the image, queues a small workflow on `/prompt`, polls `/history`, downloads from `/view`.
 * Only private network addresses are accepted.
 */
class PinokioAdapter(
    private val http: Http = Http(),
    private val probe: Http = Http(connectTimeoutMs = 1_500, readTimeoutMs = 4_000),
    private val pollMs: Long = 1_000,
    private val maxWaitMs: Long = 10 * 60_000,
) : AiProviderAdapter {
    override val info = AiProviders.pinokio
    override val isMock = false
    private val json = Json { ignoreUnknownKeys = true }

    fun detect(base: String): LocalImageApp? {
        val b = base.trimEnd('/')
        runCatching { probe.get("$b/sdapi/v1/sd-models") }.getOrNull()?.let { r -> if (r.ok && r.text.trimStart().startsWith("[")) return LocalImageApp.A1111 }
        runCatching { probe.get("$b/system_stats") }.getOrNull()?.let { r -> if (r.ok && r.text.contains("\"system\"")) return LocalImageApp.COMFY }
        return null
    }

    /** Given an IP/host (or a full URL), tries the usual ports and returns what answers. */
    fun scan(hostOrUrl: String): List<Pair<String, LocalImageApp>> {
        val t = hostOrUrl.trim().removeSuffix("/")
        val withScheme = if (t.startsWith("http")) t else "http://$t"
        val hostPart = withScheme.substringAfter("://").substringBefore('/')
        val candidates = if (hostPart.contains(':')) listOf(withScheme)
        else PORTS.map { "http://$hostPart:$it" }
        return candidates.mapNotNull { u -> if (!isPrivateHost(u)) null else detect(u)?.let { u to it } }
    }

    override suspend fun testConnection(config: ProviderConfig, secret: String?): ConnectionResult = runInterruptible(Dispatchers.IO) {
        if (!isPrivateHost(config.endpoint)) return@runInterruptible ConnectionResult.Error("NETWORK", "Solo direcciones de tu red local (192.168.x.x, 10.x.x.x…)")
        val t0 = System.currentTimeMillis()
        when (detect(config.endpoint)) {
            LocalImageApp.A1111 -> {
                val models = runCatching { json.parseToJsonElement(http.get(config.endpoint.trimEnd('/') + "/sdapi/v1/sd-models").text).jsonArray.size }.getOrDefault(0)
                ConnectionResult.Ok(System.currentTimeMillis() - t0, "${LocalImageApp.A1111.label} · $models modelos")
            }
            LocalImageApp.COMFY -> {
                val ck = comfyCheckpoints(config.endpoint.trimEnd('/'))
                if (ck.isEmpty()) ConnectionResult.Error("MODEL", "ComfyUI responde pero no tiene checkpoints instalados")
                else ConnectionResult.Ok(System.currentTimeMillis() - t0, "${LocalImageApp.COMFY.label} · ${ck.size} checkpoints")
            }
            null -> ConnectionResult.Error("NOT_FOUND", "No responde SD WebUI (¿iniciado con --api?) ni ComfyUI en ${config.endpoint}")
        }
    }

    override fun run(request: AiJobRequest, config: ProviderConfig, secret: String?): Flow<AiJobUpdate> = flow {
        val base = config.endpoint.trimEnd('/')
        if (!isPrivateHost(base)) { emit(fail("Pinokio solo se usa en tu red local")); return@flow }
        if (request.capability !in info.capabilities) { emit(fail("${info.name} no soporta ${request.capability.label}")); return@flow }
        val prompt = AiPrompts.resolve(request) ?: run { emit(fail("Escribe un prompt")); return@flow }
        val generate = request.capability == AiCapability.GENERATE
        if (!generate && request.input == null) { emit(fail("Falta la imagen de entrada")); return@flow }
        emit(AiJobUpdate(AiJobState.QUEUED, 0.05f, "Conectando con Pinokio…"))
        val app = runInterruptible(Dispatchers.IO) { detect(base) } ?: run { emit(fail("No se encontró SD WebUI ni ComfyUI en $base")); return@flow }
        val seed = request.params["seed"]?.toLongOrNull() ?: -1L
        val denoise = request.params["denoise"]?.toFloatOrNull() ?: denoiseFor(request.capability, request.intensity)
        val size = request.input?.let { jpegSize(it) }?.let { fit(it.first, it.second) } ?: (1024 to 768)
        val model = config.model.takeIf { it.isNotBlank() && it != "auto" }
        emit(AiJobUpdate(AiJobState.PROCESSING, 0.15f, "${app.label}: procesando…"))
        val result = runCatching {
            when (app) {
                LocalImageApp.A1111 -> runInterruptible(Dispatchers.IO) { a1111(base, prompt, request.input, size, seed, denoise, model) }
                LocalImageApp.COMFY -> comfy(base, prompt, request.input, size, seed, denoise, model) { p -> emit(AiJobUpdate(AiJobState.PROCESSING, 0.15f + 0.8f * p, "ComfyUI: generando…")) }
            }
        }
        result.onSuccess { (bytes, mime) -> emit(AiJobUpdate(AiJobState.DONE, 1f, "Listo · ${app.label}", bytes, mime)) }
            .onFailure { emit(fail("${app.label}: ${it.message}")) }
    }

    private fun fail(m: String) = AiJobUpdate(AiJobState.FAILED, 0f, m)

    private fun a1111(base: String, prompt: String, input: ByteArray?, size: Pair<Int, Int>, seed: Long, denoise: Float, model: String?): Pair<ByteArray, String> {
        val body = buildJsonObject {
            put("prompt", prompt); put("negative_prompt", NEGATIVE); put("steps", 25); put("cfg_scale", 7)
            put("width", size.first); put("height", size.second); put("seed", seed); put("sampler_name", "Euler a")
            if (input != null) { putJsonArray("init_images") { add(Base64.getEncoder().encodeToString(input)) }; put("denoising_strength", denoise) }
            if (model != null) putJsonObject("override_settings") { put("sd_model_checkpoint", model) }
        }
        val r = http.postJson("$base/sdapi/v1/" + if (input != null) "img2img" else "txt2img", body.toString())
        if (!r.ok) error(if (r.code == 404) "API desactivada: inicia la app con --api" else "HTTP ${r.code}: ${r.text.take(160)}")
        val img = json.parseToJsonElement(r.text).jsonObject["images"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.content ?: error("Sin imagen en la respuesta")
        return Base64.getDecoder().decode(img.substringAfter("base64,")) to "image/png"
    }

    private fun comfyCheckpoints(base: String): List<String> = runCatching {
        json.parseToJsonElement(http.get("$base/object_info/CheckpointLoaderSimple").text).jsonObject["CheckpointLoaderSimple"]!!
            .jsonObject["input"]!!.jsonObject["required"]!!.jsonObject["ckpt_name"]!!.jsonArray[0].jsonArray.map { it.jsonPrimitive.content }
    }.getOrDefault(emptyList())

    private suspend fun comfy(base: String, prompt: String, input: ByteArray?, size: Pair<Int, Int>, seed: Long, denoise: Float, model: String?, progress: suspend (Float) -> Unit): Pair<ByteArray, String> {
        val ckpt = model ?: runInterruptible(Dispatchers.IO) { comfyCheckpoints(base) }.firstOrNull() ?: error("No hay checkpoints instalados")
        val uploaded = input?.let { bytes ->
            val r = runInterruptible(Dispatchers.IO) { http.postMultipart("$base/upload/image", listOf(Part.File("image", "bxc_input.jpg", "image/jpeg", bytes), Part.Field("overwrite", "true"))) }
            if (!r.ok) error("Subida falló (HTTP ${r.code})")
            json.parseToJsonElement(r.text).jsonObject["name"]!!.jsonPrimitive.content
        }
        val graph = comfyGraph(ckpt, prompt, uploaded, size, if (seed < 0) Random.nextLong(0, 1L shl 48) else seed, if (uploaded != null) denoise else 1f)
        val q = runInterruptible(Dispatchers.IO) { http.postJson("$base/prompt", buildJsonObject { put("prompt", graph); put("client_id", "bxc-voidline") }.toString()) }
        if (!q.ok) error("Workflow rechazado (HTTP ${q.code}): ${q.text.take(200)}")
        val id = json.parseToJsonElement(q.text).jsonObject["prompt_id"]!!.jsonPrimitive.content
        val t0 = System.currentTimeMillis()
        while (true) {
            if (System.currentTimeMillis() - t0 > maxWaitMs) error("Tiempo de espera agotado")
            delay(pollMs)
            val h = runInterruptible(Dispatchers.IO) { http.get("$base/history/$id") }
            val entry = if (h.ok) json.parseToJsonElement(h.text).jsonObject[id]?.jsonObject else null
            if (entry == null) { progress(((System.currentTimeMillis() - t0) / 60_000f).coerceAtMost(0.9f)); continue }
            if (entry["status"]?.jsonObject?.get("status_str")?.jsonPrimitive?.contentOrNull == "error") error("ComfyUI reportó un error en el workflow")
            val img = entry["outputs"]?.jsonObject?.values?.firstNotNullOfOrNull { it.jsonObject["images"]?.jsonArray?.firstOrNull()?.jsonObject } ?: continue
            fun s(k: String) = URLEncoder.encode(img[k]?.jsonPrimitive?.content.orEmpty(), "UTF-8")
            val v = runInterruptible(Dispatchers.IO) { http.get("$base/view?filename=${s("filename")}&subfolder=${s("subfolder")}&type=${s("type")}") }
            if (!v.ok) error("No se pudo descargar el resultado")
            return v.body to (v.contentType ?: "image/png")
        }
    }

    companion object {
        val PORTS = listOf(7860, 7861, 7862, 8188, 8189, 8000)
        private const val NEGATIVE = "blurry, low quality, deformed, watermark, text"

        fun denoiseFor(cap: AiCapability, intensity: Float) = when (cap) {
            AiCapability.ENHANCE -> 0.15f + 0.25f * intensity
            AiCapability.RELIGHT -> 0.3f + 0.3f * intensity
            else -> 0.3f + 0.45f * intensity
        }

        /** Keeps aspect, max side 1024, multiples of 8 (what SD models expect). */
        fun fit(w: Int, h: Int): Pair<Int, Int> {
            val s = minOf(1f, 1024f / maxOf(w, h))
            return ((w * s).toInt() / 8 * 8).coerceAtLeast(64) to ((h * s).toInt() / 8 * 8).coerceAtLeast(64)
        }

        /** Width and height from a JPEG's SOF marker (no Android or ImageIO needed). */
        fun jpegSize(b: ByteArray): Pair<Int, Int>? {
            if (b.size < 4 || b[0] != 0xFF.toByte() || b[1] != 0xD8.toByte()) return null
            var i = 2
            while (i + 9 < b.size) {
                if (b[i] != 0xFF.toByte()) { i++; continue }
                val marker = b[i + 1].toInt() and 0xFF
                val len = ((b[i + 2].toInt() and 0xFF) shl 8) or (b[i + 3].toInt() and 0xFF)
                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    val h = ((b[i + 5].toInt() and 0xFF) shl 8) or (b[i + 6].toInt() and 0xFF)
                    val w = ((b[i + 7].toInt() and 0xFF) shl 8) or (b[i + 8].toInt() and 0xFF)
                    return w to h
                }
                i += 2 + len
            }
            return null
        }

        fun comfyGraph(ckpt: String, prompt: String, image: String?, size: Pair<Int, Int>, seed: Long, denoise: Float): JsonObject = buildJsonObject {
            fun node(id: String, type: String, inputs: JsonObjectBuilder.() -> Unit) = putJsonObject(id) { put("class_type", type); putJsonObject("inputs", inputs) }
            fun JsonObjectBuilder.link(k: String, node: String, out: Int) = putJsonArray(k) { add(node); add(out) }
            node("1", "CheckpointLoaderSimple") { put("ckpt_name", ckpt) }
            node("2", "CLIPTextEncode") { put("text", prompt); link("clip", "1", 1) }
            node("3", "CLIPTextEncode") { put("text", NEGATIVE); link("clip", "1", 1) }
            if (image != null) {
                node("4", "LoadImage") { put("image", image) }
                node("5", "VAEEncode") { link("pixels", "4", 0); link("vae", "1", 2) }
            } else node("5", "EmptyLatentImage") { put("width", size.first); put("height", size.second); put("batch_size", 1) }
            node("6", "KSampler") {
                put("seed", seed); put("steps", 20); put("cfg", 7); put("sampler_name", "euler"); put("scheduler", "normal"); put("denoise", denoise)
                link("model", "1", 0); link("positive", "2", 0); link("negative", "3", 0); link("latent_image", "5", 0)
            }
            node("7", "VAEDecode") { link("samples", "6", 0); link("vae", "1", 2) }
            node("8", "SaveImage") { put("filename_prefix", "BXC"); link("images", "7", 0) }
        }
    }
}
