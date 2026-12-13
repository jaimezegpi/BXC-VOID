package com.bxc.voidline.data.lens

import com.bxc.voidline.data.ai.AiCapability
import com.bxc.voidline.data.model.LookParams

/**
 * What a composite lens does. [local] runs on the device (no network); [cloud] is optional and
 * only used with consent and a real AI provider. [live] is the viewfinder approximation.
 */
data class CompositeRecipe(
    val lensId: String,
    val live: LookParams,
    val local: LocalRecipe,
    val cloud: CloudStep? = null,
)

/** On-device post-process. All values 0..1 unless noted. */
data class LocalRecipe(
    /** Blur outside a central focus ellipse (bokeh-like). */
    val backgroundBlur: Float = 0f,
    /** Size of the sharp area, 0.2..0.9 of the short side. */
    val focusSize: Float = 0.5f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    /** Soft glow around highlights. */
    val halation: Float = 0f,
    /** Horizontal light streaks (anamorphic flare). */
    val streaks: Float = 0f,
    /** Atmospheric haze rising from the bottom. */
    val haze: Float = 0f,
    /** -1 cool .. +1 warm. */
    val warmth: Float = 0f,
    /** 0 = mono, 1 = unchanged, >1 more saturated. */
    val saturation: Float = 1f,
    /** 1 = unchanged. */
    val contrast: Float = 1f,
    /** Crop to 2.39:1. */
    val cinemaScope: Boolean = false,
)

data class CloudStep(val capability: AiCapability, val prompt: String)

object CompositeRecipes {
    private val all = listOf(
        CompositeRecipe(
            "c-port", LookParams(vignette = 0.55f, soften = 0.04f),
            LocalRecipe(backgroundBlur = 0.8f, focusSize = 0.45f, vignette = 0.45f, halation = 0.25f, warmth = 0.15f, contrast = 1.08f),
            CloudStep(AiCapability.STYLE, "Turn this into a cinematic portrait: strong shallow depth of field with creamy bokeh behind the subject, soft key light, subtle film grain. Keep the person's identity, pose and framing unchanged."),
        ),
        CompositeRecipe(
            "c-ana", LookParams(vignette = 0.5f, letterbox = true, tint = "#10304860"),
            LocalRecipe(backgroundBlur = 0.35f, focusSize = 0.6f, vignette = 0.4f, streaks = 0.7f, warmth = -0.15f, contrast = 1.1f, cinemaScope = true),
        ),
        CompositeRecipe(
            "c-dream", LookParams(vignette = 0.4f, soften = 0.12f, tint = "#18FFD0E0"),
            LocalRecipe(backgroundBlur = 0.5f, focusSize = 0.55f, vignette = 0.35f, halation = 0.7f, haze = 0.2f, warmth = 0.2f, saturation = 0.85f, contrast = 0.92f),
            CloudStep(AiCapability.STYLE, "Restyle this photo with dreamy optics: glowing highlights, soft halation, gentle pastel tones and a hazy, ethereal atmosphere. Keep the composition and subjects."),
        ),
        CompositeRecipe(
            "c-bokeh", LookParams(vignette = 0.3f),
            LocalRecipe(backgroundBlur = 1f, focusSize = 0.4f, vignette = 0.2f),
        ),
        CompositeRecipe(
            "c-relight", LookParams(vignette = 0.35f, tint = "#18FF9A40"),
            LocalRecipe(vignette = 0.5f, warmth = 0.45f, contrast = 1.15f, halation = 0.2f),
            CloudStep(AiCapability.RELIGHT, "Relight this scene with cinematic lighting: warm key light from the side, deeper shadows, soft rim light on the subject. Keep everything else unchanged."),
        ),
        CompositeRecipe(
            "c-atmo", LookParams(soften = 0.1f, vignette = 0.25f),
            LocalRecipe(haze = 0.6f, contrast = 0.9f, saturation = 0.85f, vignette = 0.25f, warmth = -0.1f),
        ),
        CompositeRecipe(
            "c-custom", LookParams(vignette = 0.5f, grain = 0.12f),
            LocalRecipe(backgroundBlur = 0.4f, vignette = 0.5f, grain = 0.5f, halation = 0.3f, warmth = 0.1f, contrast = 1.1f),
        ),
    )

    fun forLens(id: String?): CompositeRecipe? = all.firstOrNull { it.lensId == id }
    val ids: List<String> get() = all.map { it.lensId }
}
