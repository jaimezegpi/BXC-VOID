package com.bxc.voidline.feature.cinema

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.AiCapability
import com.bxc.voidline.data.ai.AiJobRequest
import com.bxc.voidline.data.ai.AiJobState
import com.bxc.voidline.data.ai.AiProviders
import com.bxc.voidline.data.lens.CompositeRecipes
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.data.video.FramePlan
import com.bxc.voidline.feature.MediaIO
import com.bxc.voidline.feature.camera.CompositeProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Settings of a frame-by-frame job. Saved as job.json so it can be resumed. */
data class FrameJobSpec(
    val id: String,
    val assetId: String,
    val sourceUri: String,
    val durationMs: Long,
    val fps: Int,
    val keyEvery: Int,
    val temporalBlend: Float,
    val lensId: String?,
    val aiProviderId: String?,
    val aiCapability: AiCapability,
    val prompt: String,
    val keepAudio: Boolean,
    val maxSide: Int = 960,
) {
    val plan get() = FramePlan(durationMs, fps, keyEvery, aiProviderId != null, temporalBlend)
    fun toJson(): String = JSONObject().put("id", id).put("assetId", assetId).put("sourceUri", sourceUri).put("durationMs", durationMs)
        .put("fps", fps).put("keyEvery", keyEvery).put("blend", temporalBlend.toDouble()).put("lens", lensId ?: "").put("ai", aiProviderId ?: "")
        .put("cap", aiCapability.name).put("prompt", prompt).put("audio", keepAudio).put("maxSide", maxSide).toString()

    companion object {
        fun fromJson(s: String): FrameJobSpec = JSONObject(s).let { o ->
            FrameJobSpec(o.getString("id"), o.getString("assetId"), o.getString("sourceUri"), o.getLong("durationMs"), o.getInt("fps"), o.getInt("keyEvery"),
                o.getDouble("blend").toFloat(), o.optString("lens").ifEmpty { null }, o.optString("ai").ifEmpty { null },
                AiCapability.valueOf(o.getString("cap")), o.getString("prompt"), o.getBoolean("audio"), o.optInt("maxSide", 960))
        }
    }
}

enum class FramePhase(val label: String) { EXTRACT("Extrayendo frames"), AI("IA en keyframes"), COMPOSE("Aplicando efectos"), ENCODE("Armando video"), DONE("Listo"), FAILED("Error"), PAUSED("Pausado") }

data class FrameJobStatus(val spec: FrameJobSpec, val phase: FramePhase, val done: Int, val total: Int, val message: String, val resultUri: String? = null) {
    val progress: Float get() = if (total == 0) 0f else done / total.toFloat()
}

/** Extract → AI on keyframes → crossfade + local lens + deflicker → H.264 with the original audio. */
object FrameEngine {
    private var running: Job? = null

    private fun root(ctx: Context) = File(ctx.filesDir, "frames").apply { mkdirs() }
    private fun dir(ctx: Context, id: String) = File(root(ctx), id).apply { mkdirs() }
    private fun f(d: File, kind: String, i: Int) = File(d, "%s_%05d.jpg".format(kind, i))

    /** Unfinished job left on disk (app closed or job stopped), if any. */
    fun pending(ctx: Context): FrameJobSpec? = root(ctx).listFiles()?.mapNotNull { d ->
        val j = File(d, "job.json"); if (!j.exists() || File(d, "done").exists()) null else runCatching { FrameJobSpec.fromJson(j.readText()) }.getOrNull()
    }?.firstOrNull()

    fun discard(ctx: Context, id: String) { File(root(ctx), id).deleteRecursively() }

    fun stop(app: AppState) { running?.cancel(); app.frameJob = app.frameJob?.copy(phase = FramePhase.PAUSED, message = "Pausado. Puedes reanudar; lo ya procesado se conserva.") }

    fun start(context: Context, app: AppState, spec: FrameJobSpec) {
        val ctx = context.applicationContext
        if (running?.isActive == true) return
        val d = dir(ctx, spec.id)
        File(d, "job.json").writeText(spec.toJson())
        running = app.jobScope.launch {
            val r = runCatching { run(ctx, app, spec, d) }
            r.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) return@onFailure
                app.frameJob = FrameJobStatus(spec, FramePhase.FAILED, 0, 0, (e.message ?: "Error") + ". Puedes reanudar.")
            }
        }
    }

    private suspend fun run(ctx: Context, app: AppState, spec: FrameJobSpec, d: File) {
        val plan = spec.plan
        val n = plan.frameCount
        fun status(p: FramePhase, done: Int, total: Int, msg: String) { app.frameJob = FrameJobStatus(spec, p, done, total, msg) }

        // 1. Extract frames.
        withContext(Dispatchers.IO) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(ctx, Uri.parse(spec.sourceUri))
                for (i in 0 until n) {
                    coroutineContext.ensureActive()
                    val out = f(d, "in", i)
                    if (!out.exists()) {
                        val frame = mmr.getFrameAtTime(plan.timeUs(i), MediaMetadataRetriever.OPTION_CLOSEST) ?: if (i > 0) BitmapFactory.decodeFile(f(d, "in", i - 1).path) else null
                        frame ?: error("No se pudo leer el frame $i")
                        save(scaleEven(frame, spec.maxSide), out)
                    }
                    status(FramePhase.EXTRACT, i + 1, n, "Frame ${i + 1} de $n")
                }
            } finally { mmr.release() }
        }

        // 2. AI on keyframes, same prompt every time (consistency).
        val provider = spec.aiProviderId?.let { id -> AiProviders.all.firstOrNull { it.id == id } }
        if (provider != null) {
            val adapter = AiProviders.adapterFor(provider)
            val secret = if (provider.requiresKey) app.secrets?.get(provider.id) else null
            val cfg = app.providerConfigs.getValue(provider.id).copy(consentGiven = app.cloudConsent)
            val keys = plan.keyframes
            keys.forEachIndexed { idx, k ->
                coroutineContext.ensureActive()
                val out = f(d, "key", k)
                if (!out.exists()) {
                    var lastErr = ""
                    var ok = false
                    for (attempt in 1..2) {
                        val input = withContext(Dispatchers.IO) { f(d, "in", k).readBytes() }
                        var bytes: ByteArray? = null
                        adapter.run(AiJobRequest(provider.id, spec.aiCapability, spec.assetId, mapOf("seed" to "1234"), prompt = spec.prompt, input = input, intensity = 0.5f, rawPrompt = true), cfg, secret).collect { u ->
                            if (u.state == AiJobState.DONE) bytes = u.output
                            if (u.state == AiJobState.FAILED) lastErr = u.message
                        }
                        val b = bytes
                        if (b != null) {
                            withContext(Dispatchers.IO) {
                                val src = BitmapFactory.decodeFile(f(d, "in", k).path)
                                val res = BitmapFactory.decodeByteArray(b, 0, b.size) ?: error("Respuesta de IA inválida")
                                save(Bitmap.createScaledBitmap(res, src.width, src.height, true), out)
                            }
                            ok = true; break
                        }
                    }
                    if (!ok) error("IA falló en el keyframe $k: $lastErr")
                }
                status(FramePhase.AI, idx + 1, keys.size, "Keyframe ${idx + 1} de ${keys.size} · ${provider.name}")
            }
        }

        // 3. Compose: crossfade between AI keyframes, local lens, deflicker blend.
        val recipe = CompositeRecipes.forLens(spec.lensId)?.local
        withContext(Dispatchers.Default) {
            var prev: Bitmap? = null
            for (i in 0 until n) {
                coroutineContext.ensureActive()
                val out = f(d, "out", i)
                if (out.exists()) { prev = BitmapFactory.decodeFile(out.path); status(FramePhase.COMPOSE, i + 1, n, "Frame ${i + 1} de $n"); continue }
                var bmp: Bitmap = if (provider == null) BitmapFactory.decodeFile(f(d, "in", i).path)
                else if (plan.isKey(i)) BitmapFactory.decodeFile(f(d, "key", i).path)
                else plan.between(i).let { (a, b, w) -> mix(BitmapFactory.decodeFile(f(d, "key", a).path), BitmapFactory.decodeFile(f(d, "key", b).path), w) }
                if (recipe != null) bmp = CompositeProcessor.apply(bmp, recipe.copy(cinemaScope = false))
                val p = prev
                if (p != null && spec.temporalBlend > 0f && p.width == bmp.width && p.height == bmp.height) bmp = mix(bmp, p, spec.temporalBlend)
                save(bmp, out); prev = bmp
                status(FramePhase.COMPOSE, i + 1, n, "Frame ${i + 1} de $n")
            }
        }

        // 4. Encode H.264 + copy original audio.
        status(FramePhase.ENCODE, 0, n, "Codificando H.264…")
        val mp4 = File(d, "result.mp4")
        withContext(Dispatchers.IO) { encode(ctx, spec, d, n) { done -> status(FramePhase.ENCODE, done, n, "Codificando ${done}/$n") } }
        val saved = withContext(Dispatchers.IO) { MediaIO.saveVideo(ctx, mp4.readBytes(), "BXC_FRAMES") } ?: error("No se pudo guardar el video")
        val params = buildMap {
            put("modo", "frame a frame"); put("fps", spec.fps.toString()); put("frames", n.toString())
            put("keyframes IA", if (provider != null) "cada ${spec.keyEvery} (${plan.aiCalls} llamadas)" else "sin IA")
            put("antiparpadeo", "${(spec.temporalBlend * 100).roundToInt()}%")
            spec.lensId?.let { id -> put("lente", MockData.compositeLenses.firstOrNull { it.id == id }?.name ?: id) }
            if (provider != null) put("prompt", spec.prompt)
            put("audio", if (spec.keepAudio) "original" else "sin audio")
        }
        app.store.addDerivedVersion(spec.assetId, "Frame a frame", provider?.name ?: "BXC local", provider?.let { app.providerConfigs.getValue(it.id).model } ?: "receta v1", params, app.now(), saved)
        File(d, "done").writeText("ok")
        // Keep only the result: frames take space.
        d.listFiles()?.filter { it.name.endsWith(".jpg") }?.forEach { it.delete() }
        app.frameJob = FrameJobStatus(spec, FramePhase.DONE, n, n, "Guardado como versión nueva del video", saved)
    }

    private fun scaleEven(b: Bitmap, maxSide: Int): Bitmap {
        val s = minOf(1f, maxSide.toFloat() / max(b.width, b.height))
        val w = ((b.width * s).toInt() / 2) * 2; val h = ((b.height * s).toInt() / 2) * 2
        return Bitmap.createScaledBitmap(b, w, h, true)
    }

    private fun save(b: Bitmap, file: File) { val tmp = File(file.path + ".tmp"); tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }; tmp.renameTo(file) }

    /** a·(1−w) + b·w */
    private fun mix(a: Bitmap, b: Bitmap, w: Float): Bitmap {
        val out = a.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(out).drawBitmap(Bitmap.createScaledBitmap(b, a.width, a.height, true), 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (255 * w).toInt().coerceIn(0, 255) })
        return out
    }

    private fun encode(ctx: Context, spec: FrameJobSpec, d: File, n: Int, progress: (Int) -> Unit) {
        val first = BitmapFactory.decodeFile(f(d, "out", 0).path)
        val w = first.width; val h = first.height
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, max(2_000_000, (w * h * spec.fps * 0.2).toInt()))
            setInteger(MediaFormat.KEY_FRAME_RATE, spec.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()
        val muxer = MediaMuxer(File(d, "result.mp4").path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrack = -1; var audioTrack = -1; var started = false
        val extractor = if (spec.keepAudio) MediaExtractor().apply { runCatching { setDataSource(ctx, Uri.parse(spec.sourceUri), null) } } else null
        val audioIndex = extractor?.let { e -> (0 until e.trackCount).firstOrNull { e.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } }
        val info = MediaCodec.BufferInfo()
        var written = 0
        fun drain(end: Boolean) {
            while (true) {
                val idx = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        videoTrack = muxer.addTrack(codec.outputFormat)
                        if (extractor != null && audioIndex != null) audioTrack = muxer.addTrack(extractor.getTrackFormat(audioIndex))
                        muxer.start(); started = true
                    }
                    idx >= 0 -> {
                        val buf = codec.getOutputBuffer(idx)!!
                        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (!isConfig && info.size > 0 && started) {
                            // Timestamps from frame order, so playback speed matches the source.
                            info.presentationTimeUs = written * 1_000_000L / spec.fps
                            muxer.writeSampleData(videoTrack, buf, info); written++
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }
        try {
            for (i in 0 until n) {
                val bmp = BitmapFactory.decodeFile(f(d, "out", i).path)
                val c = surface.lockHardwareCanvas()
                c.drawBitmap(bmp, null, android.graphics.Rect(0, 0, w, h), null)
                surface.unlockCanvasAndPost(c)
                // Let the encoder keep up so frames are not dropped.
                var waited = 0
                while (written < i && waited < 50) { drain(false); if (written < i) { Thread.sleep(4); waited++ } }
                drain(false)
                progress(i + 1)
            }
            codec.signalEndOfInputStream()
            drain(true)
            if (extractor != null && audioIndex != null && audioTrack >= 0) {
                extractor.selectTrack(audioIndex)
                val buf = ByteBuffer.allocate(1 shl 20)
                val ai = MediaCodec.BufferInfo()
                val limitUs = written * 1_000_000L / spec.fps
                while (true) {
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0 || extractor.sampleTime > limitUs) break
                    ai.set(0, size, extractor.sampleTime, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(audioTrack, buf, ai)
                    extractor.advance()
                }
            }
        } finally {
            runCatching { codec.stop() }; codec.release(); surface.release()
            runCatching { if (started) muxer.stop() }; muxer.release(); extractor?.release()
        }
        if (written == 0) error("El codificador no produjo frames")
    }
}
