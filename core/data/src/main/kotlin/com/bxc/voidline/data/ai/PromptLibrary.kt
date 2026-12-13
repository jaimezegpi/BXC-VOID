package com.bxc.voidline.data.ai

import kotlinx.serialization.json.*

/** A reusable prompt. [text] is the complete prompt sent to the provider. */
data class PromptPreset(
    val id: String,
    val capability: AiCapability,
    val title: String,
    val text: String,
    val custom: Boolean = false,
)

/** Common prompts per capability plus the user's own. Text in English: image models follow it best. */
object PromptLibrary {
    /** Marks the part the user must fill in (e.g. what to remove). The request is blocked while it remains. */
    const val PLACEHOLDER = "[…]"

    /** Default prompt shown (and editable) for a capability. */
    fun default(cap: AiCapability, intensity: Float): String {
        val s = AiPrompts.strength(intensity)
        return when (cap) {
            AiCapability.ENHANCE -> "Enhance this photo: improve sharpness, detail, noise and dynamic range with a $s effect. Keep the composition, subjects and colors faithful to the original."
            AiCapability.STYLE -> "Restyle this photo as a cinematic monochrome film look with fine grain. Apply a $s effect. Keep the composition and subjects."
            AiCapability.REMOVE -> "Remove $PLACEHOLDER from this photo and fill the area naturally. Change nothing else."
            AiCapability.RELIGHT -> "Relight this scene with soft golden hour side light, $s effect. Keep everything else unchanged."
            AiCapability.GENERATE -> ""
            else -> ""
        }
    }

    val builtIn: List<PromptPreset> = listOf(
        // Enhance
        p(AiCapability.ENHANCE, "Nitidez y detalle", "Enhance this photo: improve sharpness, fine detail and micro-contrast. Reduce noise. Keep composition, subjects and colors faithful to the original."),
        p(AiCapability.ENHANCE, "Rango dinámico (HDR natural)", "Enhance this photo with natural HDR: recover shadows and highlights, balanced exposure, no halos. Keep it realistic and faithful to the original."),
        p(AiCapability.ENHANCE, "Foto nocturna limpia", "Clean up this low-light photo: remove noise and color blotches, recover detail in dark areas, keep light sources natural. Do not change the scene."),
        p(AiCapability.ENHANCE, "Retrato: piel natural", "Enhance this portrait: even skin tone with natural texture, sharper eyes, subtle contrast. No plastic look. Keep the person's identity and features unchanged."),
        p(AiCapability.ENHANCE, "Restaurar foto antigua", "Restore this old photo: remove scratches, dust and stains, recover detail and contrast. Keep the original era look and the people's features."),
        // Style
        p(AiCapability.STYLE, "Blanco y negro cine", "Restyle this photo as high-contrast black and white film, deep blacks, fine grain, 1950s cinema look. Keep composition and subjects."),
        p(AiCapability.STYLE, "Película 35 mm cálida", "Restyle this photo as warm 35mm film: soft highlights, slight halation, Kodak-like colors, visible grain. Keep composition and subjects."),
        p(AiCapability.STYLE, "Teal & orange", "Restyle this photo with a cinematic teal and orange grade, rich contrast, anamorphic feel. Keep composition and subjects."),
        p(AiCapability.STYLE, "Acuarela", "Restyle this photo as a delicate watercolor painting on textured paper, soft edges, muted palette. Keep composition and subjects recognizable."),
        p(AiCapability.STYLE, "Ilustración tinta", "Restyle this photo as a clean ink line illustration with flat gray tones. Keep composition and subjects recognizable."),
        p(AiCapability.STYLE, "Sci-fi retro", "Restyle this photo as a retro 1980s sci-fi film still: haze, practical lights, slight VHS softness. Keep composition and subjects."),
        // Remove
        p(AiCapability.REMOVE, "Personas del fondo", "Remove the people in the background from this photo and fill the area naturally. Keep the main subject and everything else unchanged."),
        p(AiCapability.REMOVE, "Cables y postes", "Remove power lines, cables and poles from this photo and fill the sky and background naturally. Change nothing else."),
        p(AiCapability.REMOVE, "Texto y marcas de agua", "Remove all text, logos and watermarks from this photo and reconstruct the underlying image. Change nothing else."),
        p(AiCapability.REMOVE, "Objeto específico", "Remove $PLACEHOLDER from this photo and fill the area naturally. Change nothing else."),
        // Relight
        p(AiCapability.RELIGHT, "Hora dorada", "Relight this scene with warm golden hour side light, long soft shadows. Keep everything else unchanged."),
        p(AiCapability.RELIGHT, "Hora azul", "Relight this scene as blue hour: cool ambient light, soft contrast, warm practical lights if present. Keep everything else unchanged."),
        p(AiCapability.RELIGHT, "Luz de estudio Rembrandt", "Relight the subject with a classic Rembrandt key light, dark background, soft fill. Keep the subject and pose unchanged."),
        p(AiCapability.RELIGHT, "Noche con neón", "Relight this scene at night with colored neon reflections and wet surfaces. Keep the composition and subjects unchanged."),
        p(AiCapability.RELIGHT, "Nublado suave", "Relight this scene with soft overcast daylight, even exposure, gentle shadows. Keep everything else unchanged."),
        // Generate
        p(AiCapability.GENERATE, "Paisaje épico", "Epic mountain landscape at sunrise, low horizon, mist in the valleys, cinematic wide shot, high detail."),
        p(AiCapability.GENERATE, "Retrato cinematográfico", "Cinematic portrait of a person in the rain at night, shallow depth of field, neon reflections, 85mm lens look."),
        p(AiCapability.GENERATE, "Arquitectura minimal", "Minimal concrete architecture, strong symmetry, hard shadows, black and white photography."),
        p(AiCapability.GENERATE, "Ciencia ficción retro", "Retro-futuristic city at dusk, 1980s sci-fi film still, haze and practical lights, anamorphic flares."),
        p(AiCapability.GENERATE, "Producto en estudio", "Product photo on a seamless dark background, soft top light, subtle reflection, high detail."),
    )

    fun forCapability(cap: AiCapability, custom: List<PromptPreset>): List<PromptPreset> =
        custom.filter { it.capability == cap } + builtIn.filter { it.capability == cap }

    fun newCustom(cap: AiCapability, title: String, text: String) =
        PromptPreset("u-" + java.util.UUID.randomUUID().toString().take(8), cap, title.trim().ifEmpty { text.take(32) }, text.trim(), custom = true)

    fun encode(list: List<PromptPreset>): String = buildJsonArray {
        list.forEach { addJsonObject { put("id", it.id); put("cap", it.capability.name); put("title", it.title); put("text", it.text) } }
    }.toString()

    fun decode(text: String?): List<PromptPreset> = runCatching {
        Json.parseToJsonElement(text ?: return emptyList()).jsonArray.mapNotNull { e ->
            val o = e.jsonObject
            val cap = runCatching { AiCapability.valueOf(o["cap"]!!.jsonPrimitive.content) }.getOrNull() ?: return@mapNotNull null
            PromptPreset(o["id"]!!.jsonPrimitive.content, cap, o["title"]!!.jsonPrimitive.content, o["text"]!!.jsonPrimitive.content, custom = true)
        }
    }.getOrDefault(emptyList())

    private var n = 0
    private fun p(cap: AiCapability, title: String, text: String) = PromptPreset("b-${cap.name.lowercase()}-${n++}", cap, title, text)
}
