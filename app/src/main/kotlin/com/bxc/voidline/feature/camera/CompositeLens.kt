package com.bxc.voidline.feature.camera

import android.content.Context
import android.graphics.*
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.AiJobRequest
import com.bxc.voidline.data.ai.AiJobState
import com.bxc.voidline.data.ai.AiProviders
import com.bxc.voidline.data.ai.ProviderKind
import com.bxc.voidline.data.lens.CompositeRecipes
import com.bxc.voidline.data.lens.LocalRecipe
import com.bxc.voidline.data.model.LensProfile
import com.bxc.voidline.feature.MediaIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class LensJobState { RUNNING, DONE, FAILED }

data class LensJob(val assetId: String, val lensName: String, val state: LensJobState, val progress: Float, val message: String, val mode: String)

/** On-device composite lens rendering with plain Android graphics. No network. */
object CompositeProcessor {
    private fun blur(b: Bitmap, factor: Int, fx: Int = factor, fy: Int = factor): Bitmap {
        val small = Bitmap.createScaledBitmap(b, max(1, b.width / fx), max(1, b.height / fy), true)
        val smaller = Bitmap.createScaledBitmap(small, max(1, small.width / 2), max(1, small.height / 2), true)
        return Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(smaller, small.width, small.height, true), b.width, b.height, true)
    }

    /** Keeps only highlights (for glow and streaks). */
    private val highlights = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
        2.2f, 0f, 0f, 0f, -1.2f * 255, 0f, 2.2f, 0f, 0f, -1.2f * 255, 0f, 0f, 2.2f, 0f, -1.2f * 255, 0f, 0f, 0f, 1f, 0f,
    )))

    fun apply(input: Bitmap, r: LocalRecipe, progress: (Float) -> Unit = {}): Bitmap {
        var src = input
        if (r.cinemaScope) {
            val h = (src.width / 2.39f).toInt()
            if (h < src.height) src = Bitmap.createBitmap(src, 0, (src.height - h) / 2, src.width, h)
        }
        val w = src.width; val h = src.height; val short = min(w, h).toFloat()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        // 1. Color: saturation, contrast, warmth.
        val cm = ColorMatrix().apply { setSaturation(r.saturation) }
        val k = r.contrast; val t = 128f * (1 - k)
        cm.postConcat(ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        cm.postConcat(ColorMatrix(floatArrayOf(1 + 0.12f * r.warmth, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1 - 0.12f * r.warmth, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        c.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
        progress(0.2f)
        // 2. Background blur outside an elliptical focus area.
        if (r.backgroundBlur > 0f) {
            val blurred = blur(out, (8 + 16 * r.backgroundBlur).toInt())
            val radius = short * r.focusSize.coerceIn(0.2f, 0.9f) * 1.25f
            val grad = RadialGradient(w / 2f, h / 2f, radius, intArrayOf(0, 0, Color.argb((255 * r.backgroundBlur).toInt().coerceIn(0, 255), 0, 0, 0)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            grad.setLocalMatrix(Matrix().apply { setScale(w / h.toFloat() * 0.85f, 1f, w / 2f, h / 2f) })
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = ComposeShader(BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP), grad, PorterDuff.Mode.DST_IN) }
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        }
        progress(0.45f)
        // 3. Halation and anamorphic streaks (screen blend of blurred highlights).
        if (r.halation > 0f) {
            val glow = blur(out, 20)
            c.drawBitmap(glow, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = highlights; alpha = (200 * r.halation).toInt(); xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) })
        }
        if (r.streaks > 0f) {
            val streak = blur(out, 4, fx = 60, fy = 3)
            c.drawBitmap(streak, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = highlights; alpha = (230 * r.streaks).toInt(); xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            })
            c.drawColor(Color.argb((18 * r.streaks).toInt(), 40, 90, 160), PorterDuff.Mode.SCREEN)
        }
        progress(0.65f)
        // 4. Haze from the bottom.
        if (r.haze > 0f) c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, h.toFloat(), 0f, h * 0.25f, Color.argb((170 * r.haze).toInt(), 225, 232, 238), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        })
        // 5. Vignette.
        if (r.vignette > 0f) c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = RadialGradient(w / 2f, h / 2f, max(w, h) * 0.72f, intArrayOf(0, 0, Color.argb((230 * r.vignette).toInt(), 0, 0, 0)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        })
        progress(0.8f)
        // 6. Grain.
        if (r.grain > 0f) {
            val rnd = Random(w * 31 + h)
            val n = (w * h / 30 * r.grain).toInt()
            val pts = FloatArray(n * 2) { i -> if (i % 2 == 0) rnd.nextFloat() * w else rnd.nextFloat() * h }
            c.drawPoints(pts, Paint().apply { color = Color.WHITE; alpha = 40; strokeWidth = max(1f, short / 900f) })
            val pts2 = FloatArray(n * 2) { i -> if (i % 2 == 0) rnd.nextFloat() * w else rnd.nextFloat() * h }
            c.drawPoints(pts2, Paint().apply { color = Color.BLACK; alpha = 50; strokeWidth = max(1f, short / 900f) })
        }
        progress(1f)
        return out
    }
}

/** Runs composite lenses on captured photos in the background and records the result as a new version. */
object LensJobs {
    fun start(context: Context, app: AppState, assetId: String, uri: String, lens: LensProfile) {
        val recipe = CompositeRecipes.forLens(lens.id) ?: return
        val ctx = context.applicationContext
        fun set(state: LensJobState, p: Float, msg: String, mode: String) { app.lensJobs[assetId] = LensJob(assetId, lens.name, state, p, msg, mode) }
        set(LensJobState.RUNNING, 0f, "En cola", "local")
        app.jobScope.launch {
            // Cloud step first when allowed and possible; otherwise (or on failure) the local recipe.
            val cloud = recipe.cloud
            val info = AiProviders.all.firstOrNull { it.id == app.activeProviderId }
            val adapter = info?.let { AiProviders.adapterFor(it) }
            val secret = if (info?.requiresKey == true) app.secrets?.get(info.id) else null
            val canCloud = cloud != null && info != null && adapter != null && !adapter.isMock && (info.kind == ProviderKind.LOCAL || app.cloudConsent) &&
                cloud.capability in info.capabilities && (!info.requiresKey || !secret.isNullOrBlank())
            var cloudNote = ""
            if (canCloud) {
                set(LensJobState.RUNNING, 0.1f, "Subiendo a ${info!!.name}…", "IA")
                val input = withContext(Dispatchers.IO) { MediaIO.readForUpload(ctx, uri) }
                var saved: String? = null; var err: String? = null
                if (input != null) {
                    val cfg = app.providerConfigs.getValue(info.id).copy(consentGiven = true)
                    adapter!!.run(AiJobRequest(info.id, cloud!!.capability, assetId, prompt = cloud.prompt, input = input, rawPrompt = true), cfg, secret).collect { u ->
                        when (u.state) {
                            AiJobState.DONE -> u.output?.let { out -> saved = withContext(Dispatchers.IO) { MediaIO.saveImage(ctx, out, "BXC_LENS", u.outputMime ?: "image/jpeg") } }
                            AiJobState.FAILED -> err = u.message
                            else -> set(LensJobState.RUNNING, 0.1f + 0.8f * u.progress, u.message, "IA")
                        }
                    }
                } else err = "No se pudo leer la foto"
                if (saved != null) {
                    app.store.addDerivedVersion(assetId, "Lente · ${lens.name}", info.name, app.providerConfigs.getValue(info.id).model,
                        mapOf("lente" to lens.name, "proceso" to "IA (${info.name})", "prompt" to cloud!!.prompt), app.now(), saved)
                    set(LensJobState.DONE, 1f, "Aplicado con ${info.name}", "IA"); return@launch
                }
                cloudNote = " · IA falló (${err ?: "error"}), se usó proceso local"
            } else if (cloud != null) cloudNote = " · sin IA: falta proveedor real, API key o consentimiento"

            set(LensJobState.RUNNING, 0.05f, "Procesando en el equipo…", "local")
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = MediaIO.readForUpload(ctx, uri, maxSide = 2560) ?: error("No se pudo leer la foto")
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Imagen inválida")
                    val out = CompositeProcessor.apply(bmp, recipe.local) { p -> app.jobScope.launch { set(LensJobState.RUNNING, 0.05f + 0.85f * p, "Procesando en el equipo…", "local") } }
                    val bos = ByteArrayOutputStream(); out.compress(Bitmap.CompressFormat.JPEG, 92, bos)
                    MediaIO.saveImage(ctx, bos.toByteArray(), "BXC_LENS") ?: error("No se pudo guardar el resultado")
                }
            }
            result.onSuccess { saved ->
                app.store.addDerivedVersion(assetId, "Lente · ${lens.name}", "BXC local", "receta v1",
                    mapOf("lente" to lens.name, "proceso" to "local en el equipo$cloudNote"), app.now(), saved)
                set(LensJobState.DONE, 1f, "Aplicado en el equipo$cloudNote", "local")
            }.onFailure { set(LensJobState.FAILED, 0f, it.message ?: "Error", "local") }
        }
    }
}
