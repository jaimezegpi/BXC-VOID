package com.bxc.voidline.data

import com.bxc.voidline.data.ai.*
import org.junit.Assert.*
import org.junit.Test

class PromptLibraryTest {
    @Test fun rawPromptIsSentAsIsAndPlaceholderBlocks() {
        val r = AiJobRequest("openai", AiCapability.STYLE, "a", prompt = "  My exact prompt ", rawPrompt = true)
        assertEquals("My exact prompt", AiPrompts.resolve(r))
        assertNull(AiPrompts.resolve(r.copy(prompt = PromptLibrary.default(AiCapability.REMOVE, 0.5f))))
        assertNull(AiPrompts.resolve(r.copy(prompt = "   ")))
        // Without rawPrompt the template is still used.
        assertTrue(AiPrompts.resolve(r.copy(rawPrompt = false, prompt = "watercolor"))!!.startsWith("Restyle this photo as: watercolor"))
    }

    @Test fun poolCoversEditCapabilitiesAndCustomRoundTrips() {
        listOf(AiCapability.ENHANCE, AiCapability.STYLE, AiCapability.REMOVE, AiCapability.RELIGHT, AiCapability.GENERATE).forEach {
            assertTrue(PromptLibrary.forCapability(it, emptyList()).size >= 4)
        }
        assertEquals(PromptLibrary.builtIn.size, PromptLibrary.builtIn.map { it.id }.toSet().size)
        val mine = PromptLibrary.newCustom(AiCapability.STYLE, "Mío", "Restyle as charcoal sketch")
        val back = PromptLibrary.decode(PromptLibrary.encode(listOf(mine)))
        assertEquals(listOf(mine), back)
        assertEquals(mine, PromptLibrary.forCapability(AiCapability.STYLE, back).first())
        assertTrue(PromptLibrary.decode("not json").isEmpty())
    }
}
