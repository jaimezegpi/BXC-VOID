package com.bxc.voidline.data

import com.bxc.voidline.data.lens.CompositeRecipes
import com.bxc.voidline.data.repo.MockData
import org.junit.Assert.*
import org.junit.Test

class CompositeRecipesTest {
    @Test fun everyCompositeLensHasARecipe() {
        MockData.compositeLenses.forEach { l ->
            val r = CompositeRecipes.forLens(l.id)
            assertNotNull("receta para ${l.id}", r)
            // Lenses marked as cloud have an AI step; all of them still work locally.
            assertEquals(l.id, l.requiresCloud, r!!.cloud != null)
            assertTrue(r.local.focusSize in 0.2f..0.9f)
        }
        assertNull(CompositeRecipes.forLens(null))
    }
}
